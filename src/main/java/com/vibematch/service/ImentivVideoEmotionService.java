package com.vibematch.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.vibematch.dto.ContentEmotionOutput;
import com.vibematch.dto.ProviderEmotionResult;
import com.vibematch.dto.imentiv.*;
import com.vibematch.model.enums.ContentSignalType;
import com.vibematch.model.enums.ProfileEmotions;
import com.vibematch.service.exception.EmotionAnalysisException;
import com.vibematch.service.mapper.ImentivAudioEmotionMapper;
import com.vibematch.service.mapper.ImentivPlutchikMapping;
import com.vibematch.service.support.EmotionProfiles;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.net.URI;
import java.net.SocketTimeoutException;
import javax.net.ssl.SSLException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * One paid facial/voice/transcript job used only after Gemini is unavailable.
 * Submission and its uncertain outcome are recorded before another caller can retry.
 * Read retries share one deadline and never create companion audio or text jobs.
 *
 * @author Gabriel Chetty
 */
@Service
public class ImentivVideoEmotionService {
    public static final String CONTRACT_VERSION = "imentiv-video-fallback-v1";
    private final RestClient.Builder builder;
    private final ObjectMapper mapper;
    private final boolean enabled;
    private final int fps;
    private final long pollMillis;
    private final int pollSeconds;
    private final Clock clock;
    private final boolean boundedTransport;
    private static final Set<String> VISUAL_LABELS = Set.of("happy", "joy", "sad", "sadness", "angry", "anger", "fear", "surprise", "disgust");

    @Autowired
    public ImentivVideoEmotionService(RestClient.Builder builder, ObjectMapper mapper,
            @Value("${imentiv.api-key:}") String key, @Value("${imentiv.base-url:https://api.imentiv.ai}") String baseUrl,
            @Value("${imentiv.video-fallback.enabled:true}") boolean enabled,
            @Value("${imentiv.video-fallback.processing-fps:1}") int fps,
            @Value("${imentiv.poll-interval-ms:3000}") long pollMillis,
            @Value("${imentiv.poll-timeout-seconds:300}") int pollSeconds) {
        this(builder, mapper, key, baseUrl, enabled, fps, pollMillis, pollSeconds, Clock.systemUTC(), true);
    }

    /** Tests retain their mock transport and clock; production bounds each request by the remaining time. */
    ImentivVideoEmotionService(RestClient.Builder builder, ObjectMapper mapper, String key, String baseUrl,
            boolean enabled, int fps, long pollMillis, int pollSeconds, Clock clock, boolean boundedTransport) {
        if (fps != 1 || pollMillis < 0 || pollSeconds < 1)
            throw new IllegalArgumentException("Invalid Imentiv video polling configuration.");
        this.builder = builder.clone().baseUrl(baseUrl).defaultHeader("X-API-Key", key == null ? "" : key.trim())
                .defaultHeader("Referer", "https://vibematch.azurewebsites.net/");
        this.mapper = mapper;
        this.enabled = enabled && key != null && !key.isBlank();
        this.fps = fps;
        this.pollMillis = pollMillis;
        this.pollSeconds = Math.min(300, pollSeconds);
        this.clock = clock;
        this.boundedTransport = boundedTransport;
    }

    public boolean isEnabled() { return enabled; }

    public ImentivVideoResult analyse(UUID id, String watchUrl, Instant publishedAt, Instant overallDeadline,
            ImentivVideoJob existing, Consumer<ImentivVideoJob> recordJob,
            BiConsumer<String, ProviderEmotionResult> progress) {
        Objects.requireNonNull(id); Objects.requireNonNull(overallDeadline); Objects.requireNonNull(recordJob);
        validateUrl(watchUrl);
        if (!enabled) throw new EmotionAnalysisException("Full Imentiv fallback is disabled or not configured.");
        checkTime(overallDeadline);
        Instant deadline = earlier(overallDeadline, clock.instant().plusSeconds(pollSeconds));
        ImentivVideoJob job = existing;
        if (job == null || job.videoId() == null || job.videoId().isBlank()) {
            if (job != null && ("SUBMITTING".equals(job.submissionState()) || "SUBMISSION_UNKNOWN".equals(job.submissionState())))
                throw new EmotionAnalysisException("The previous Imentiv submission may still be processing. No duplicate video was submitted; check the provider before starting a new analysis.");
            job = submit(id, watchUrl, deadline, recordJob);
        } else validateId(job.videoId());

        ProviderEmotionResult visual = ProviderEmotionResult.unavailable("PROCESSING");
        ProviderEmotionResult audio = ProviderEmotionResult.unavailable("PROCESSING");
        ProviderEmotionResult text = ProviderEmotionResult.unavailable("PROCESSING");
        List<ImentivVisualFrame> frames = List.of();
        boolean framesFetched = false;
        Map<String, String> emitted = new HashMap<>();
        while (clock.instant().isBefore(deadline)) {
            try {
            checkTime(deadline);
            // The cross-media status API uses singular media types, unlike video CRUD routes.
            JsonNode statuses = read("/v2/video/" + job.videoId() + "/statuses?status=true&speech_status=true", deadline);
            if (statuses == null) { pause(deadline); continue; }
            String state = statuses.path("status").asText("");
            if (failed(state)) throw new EmotionAnalysisException("Imentiv could not process this video. Its saved job has been retained.");
            if (!completed(state)) { pause(deadline); continue; }
            JsonNode analytics = read("/v2/videos/" + job.videoId() + "/multimodal-analytics", deadline);
            if (analytics == null) { pause(deadline); continue; }
            String audioId = identifier(analytics.path("audio_id"), job.audioId());
            String textId = identifier(analytics.path("text_id"), job.textId());
            ImentivVideoJob updated = new ImentivVideoJob(job.videoId(), audioId, textId, "PROCESSING", job.submittedAt(), clock.instant());
            if (!Objects.equals(audioId, job.audioId()) || !Objects.equals(textId, job.textId())) recordJob.accept(updated);
            job = updated;
            JsonNode overall = analytics.path("emotion_analysis").path("overall");
            if (visual.output() == null) visual = visual(id, publishedAt, job.videoId(), overall.path("video"),
                    analytics.has("face_count") && analytics.path("face_count").asInt(-1) == 0 ? "NO_FACES" : "UNAVAILABLE");
            if (!framesFetched && visual.output() != null) {
                frames = frames(job.videoId(), analytics, deadline);
                framesFetched = true;
            }
            if (audio.output() == null && !terminal(audio.status())) {
                if (audioId != null) audio = audio(id, publishedAt, audioId, read("/v1/audios/" + audioId, deadline));
                else audio = measured(id, publishedAt, job.videoId(), overall.path("audio"), false);
                if (audio.output() == null && audioId == null && noSpeech(analytics, statuses))
                    audio = ProviderEmotionResult.unavailable("NO_SPEECH");
            }
            if (text.output() == null && !terminal(text.status())) {
                if (textId != null) text = text(id, publishedAt, textId, read("/v1/texts/" + textId, deadline));
                else text = measured(id, publishedAt, job.videoId(), overall.path("text"), true);
                if (text.output() == null && textId == null && (noSpeech(analytics, statuses)
                        || completed(statuses.path("speech_status").asText()) && analytics.has("has_transcript")
                            && analytics.path("has_transcript").isBoolean() && !analytics.path("has_transcript").booleanValue()))
                    text = ProviderEmotionResult.unavailable("NO_SPEECH");
            }
            event(progress, emitted, "imentiv-visual", visual);
            event(progress, emitted, "imentiv", audio);
            event(progress, emitted, "text", text);
            if (terminal(visual.status()) && terminal(audio.status()) && terminal(text.status())) {
                job = new ImentivVideoJob(job.videoId(), job.audioId(), job.textId(), "COMPLETED", job.submittedAt(), clock.instant());
                recordJob.accept(job);
                return new ImentivVideoResult(visual, audio, text, frames, job);
            }
            pause(deadline);
            } catch (DeadlineExpiredException expired) { break; }
        }
        visual = timedOut(visual); audio = timedOut(audio); text = timedOut(text);
        event(progress, emitted, "imentiv-visual", visual); event(progress, emitted, "imentiv", audio); event(progress, emitted, "text", text);
        job = new ImentivVideoJob(job.videoId(), job.audioId(), job.textId(), "TIMED_OUT", job.submittedAt(), clock.instant());
        recordJob.accept(job);
        return new ImentivVideoResult(visual, audio, text, frames, job);
    }

    private ImentivVideoJob submit(UUID id, String url, Instant deadline, Consumer<ImentivVideoJob> recordJob) {
        Instant submitted = clock.instant();
        recordJob.accept(new ImentivVideoJob(null, null, null, "SUBMITTING", submitted, submitted));
        RestClient submissionClient;
        try {
            // Persisting the fence may wait on a lock; recheck before starting a paid request.
            submissionClient = client(deadline);
        } catch (RuntimeException notSubmitted) {
            recordJob.accept(new ImentivVideoJob(null, null, null, "NOT_SUBMITTED", submitted, clock.instant()));
            throw notSubmitted;
        }
        String videoId;
        try {
            var form = new LinkedMultiValueMap<String, Object>();
            form.add("title", "VibeMatch " + id); form.add("video_url", url); form.add("processing_fps", fps);
            form.add("transcription", true); form.add("text_emotion", true); form.add("diarization", true); form.add("video_type", "generic");
            String body = submissionClient.post().uri("/v2/videos").contentType(MediaType.MULTIPART_FORM_DATA).body(form).retrieve().body(String.class);
            videoId = json(body).path("id").asText();
            validateId(videoId);
        } catch (RestClientResponseException failure) {
            String state = failure.getStatusCode().is4xxClientError() ? "REJECTED" : "SUBMISSION_UNKNOWN";
            recordJob.accept(new ImentivVideoJob(null, null, null, state, submitted, clock.instant()));
            throw new EmotionAnalysisException(state.equals("REJECTED")
                    ? "Imentiv rejected the video submission (HTTP " + failure.getStatusCode().value() + "). Check media access, credentials or credits."
                    : "Imentiv may have accepted this video. No automatic duplicate will be submitted; check the provider before retrying.", failure);
        } catch (RuntimeException failure) {
            recordJob.accept(new ImentivVideoJob(null, null, null, "SUBMISSION_UNKNOWN", submitted, clock.instant()));
            throw new EmotionAnalysisException("The Imentiv submission outcome is unknown. No automatic duplicate will be submitted; check the provider before retrying.", failure);
        }
        var job = new ImentivVideoJob(videoId, null, null, "SUBMITTED", submitted, clock.instant());
        recordJob.accept(job);
        return job;
    }

    private ProviderEmotionResult visual(UUID id, Instant posted, String jobId, JsonNode raw, String emptyStatus) {
        Map<String, Double> nativeScores = scores(raw);
        nativeScores.keySet().retainAll(VISUAL_LABELS);
        return result(id, posted, jobId, nativeScores, ImentivPlutchikMapping.audio(nativeScores), ContentSignalType.VISUAL_ANALYSIS, emptyStatus, List.of());
    }

    private ProviderEmotionResult measured(UUID id, Instant posted, String jobId, JsonNode raw, boolean text) {
        Map<String, Double> nativeScores = scores(raw);
        Map<ProfileEmotions, Double> mapped = text ? ImentivPlutchikMapping.text(nativeScores) : ImentivPlutchikMapping.audio(nativeScores);
        return result(id, posted, jobId, nativeScores, mapped, text ? ContentSignalType.TRANSCRIPT_TEXT : ContentSignalType.AUDIO_ANALYSIS, "PROCESSING", List.of());
    }

    private ProviderEmotionResult audio(UUID id, Instant posted, String jobId, JsonNode node) {
        if (node == null || !completed(node.path("status").asText()))
            return ProviderEmotionResult.unavailable(node != null && failed(node.path("status").asText()) ? "FAILED" : "PROCESSING");
        try {
            var response = mapper.treeToValue(node, ImentivAudioResponse.class);
            if (response.averageAudioEmotions() == null) return ProviderEmotionResult.unavailable(node.path("no_speech").asBoolean(false) ? "NO_SPEECH" : "UNAVAILABLE");
            var raw = ImentivPlutchikMapping.nativeScores(response.averageAudioEmotions());
            return result(id, posted, jobId, raw, ImentivAudioEmotionMapper.toPlutchikScores(response.averageAudioEmotions()),
                    ContentSignalType.AUDIO_ANALYSIS, "UNAVAILABLE", response.segmentAudioEmotions() == null ? List.of() : response.segmentAudioEmotions());
        } catch (IOException | IllegalArgumentException invalid) { return ProviderEmotionResult.unavailable("INVALID_RESPONSE"); }
    }

    private ProviderEmotionResult text(UUID id, Instant posted, String jobId, JsonNode node) {
        if (node == null || !completed(node.path("status").asText()))
            return ProviderEmotionResult.unavailable(node != null && failed(node.path("status").asText()) ? "FAILED" : "PROCESSING");
        try {
            var response = mapper.treeToValue(node, ImentivTextResponse.class);
            List<Map<String, Double>> observations = response.sentenceEmotions().stream().filter(s -> s != null && s.emotions() != null)
                    .map(s -> ImentivPlutchikMapping.nativeScores(s.emotions())).toList();
            if (observations.isEmpty()) {
                var overall = measured(id, posted, jobId, node.path("emotions"), true);
                return overall.output() != null ? overall : ProviderEmotionResult.unavailable(node.has("word_count")
                        && node.path("word_count").asInt(-1) == 0 ? "NO_SPEECH" : "UNAVAILABLE");
            }
            Map<ProfileEmotions, Double> totals = new EnumMap<>(ProfileEmotions.class);
            Map<ProfileEmotions, Integer> counts = new EnumMap<>(ProfileEmotions.class);
            for (var observation : observations) ImentivPlutchikMapping.text(observation).forEach((key, value) -> {
                totals.merge(key, value, Double::sum); counts.merge(key, 1, Integer::sum);
            });
            totals.replaceAll((key, value) -> value / counts.get(key));
            if (totals.isEmpty()) return ProviderEmotionResult.unavailable("UNAVAILABLE");
            return new ProviderEmotionResult(new ContentEmotionOutput(id.toString(), ContentSignalType.TRANSCRIPT_TEXT, posted, totals, 1), jobId, observations, List.of());
        } catch (IOException | IllegalArgumentException invalid) { return ProviderEmotionResult.unavailable("INVALID_RESPONSE"); }
    }

    private ProviderEmotionResult result(UUID id, Instant posted, String providerId, Map<String, Double> raw,
            Map<ProfileEmotions, Double> mapped, ContentSignalType kind, String emptyStatus, List<ImentivAudioSegment> segments) {
        return mapped.isEmpty() ? ProviderEmotionResult.unavailable(emptyStatus)
                : new ProviderEmotionResult(new ContentEmotionOutput(id.toString(), kind, posted, mapped, 1), providerId, List.of(raw), segments);
    }

    private List<ImentivVisualFrame> frames(String videoId, JsonNode analytics, Instant deadline) {
        var result = new ArrayList<ImentivVisualFrame>();
        int start = 0;
        double duration = analytics.path("duration").asDouble(Double.NaN);
        if (!Double.isFinite(duration) || duration <= 0 || duration > 180) return List.of();
        Set<Integer> seen = new HashSet<>();
        for (int page = 0; page < 20 && clock.instant().isBefore(deadline); page++) {
            JsonNode response = read("/v1/videos/" + videoId + "/frames?start_frame=" + start, deadline);
            if (response == null || !response.path("processed_frames").isArray() || response.path("processed_frames").isEmpty()) break;
            int maxFrame = -1;
            for (JsonNode frame : response.path("processed_frames")) {
                int frameId = frame.path("frame_id").asInt(-1);
                maxFrame = Math.max(maxFrame, frameId);
                if (frameId < 0 || !seen.add(frameId)) continue;
                double seconds = frame.has("timestamp_seconds") ? frame.path("timestamp_seconds").asDouble(Double.NaN)
                        : frame.has("timestamp_millis") ? frame.path("timestamp_millis").asDouble(Double.NaN) / 1000.0
                        : "milliseconds".equals(response.path("timestamp_unit").asText()) || "milliseconds".equals(analytics.path("timestamp_unit").asText())
                            ? frame.path("timestamp").asDouble(Double.NaN) / 1000.0
                        : "seconds".equals(response.path("timestamp_unit").asText()) || "seconds".equals(analytics.path("timestamp_unit").asText())
                            ? frame.path("timestamp").asDouble(Double.NaN) : Double.NaN;
                // A bare integer timestamp is ambiguous: no scale-by-magnitude guesses.
                if (!Double.isFinite(seconds) || seconds < 0 || !Double.isFinite(duration) || seconds >= duration) continue;
                List<Map<String, Double>> faces = new ArrayList<>();
                Set<Integer> faceIds = new HashSet<>();
                for (JsonNode face : frame.path("faces")) {
                    if (face.has("face_id") && !faceIds.add(face.path("face_id").asInt())) continue;
                    var values = scores(face.path("emotions"));
                    values.keySet().retainAll(VISUAL_LABELS);
                    if (!values.isEmpty()) faces.add(values);
                }
                if (!faces.isEmpty()) result.add(new ImentivVisualFrame(seconds, List.copyOf(faces)));
            }
            if (maxFrame < start) break;
            start = maxFrame + 1;
        }
        return List.copyOf(result);
    }

    private JsonNode read(String path, Instant deadline) {
        checkTime(deadline);
        try { return json(client(deadline).get().uri(path).retrieve().body(String.class)); }
        catch (RestClientResponseException failure) {
            int status = failure.getStatusCode().value();
            if (status == 429 || status == 500 || status == 502 || status == 503 || status == 504) return null;
            throw new EmotionAnalysisException("Imentiv could not read the saved video analysis (HTTP " + status + ").", failure);
        } catch (RestClientException failure) {
            if (Thread.currentThread().isInterrupted()) throw new EmotionAnalysisException("Imentiv analysis was cancelled.", failure);
            boolean transportFailure = false;
            for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
                if (cause instanceof SSLException || cause instanceof InterruptedException
                        || cause instanceof InterruptedIOException && !(cause instanceof SocketTimeoutException))
                    throw new EmotionAnalysisException("Imentiv could not establish a verified connection or the request was cancelled.", failure);
                if (cause instanceof IOException) transportFailure = true;
            }
            if (transportFailure) return null;
            throw new EmotionAnalysisException("Imentiv returned an unreadable response.", failure);
        }
    }

    private JsonNode json(String body) {
        if (body == null || body.length() > 4_000_000) throw new EmotionAnalysisException("Imentiv returned an empty or oversized response.");
        try { return mapper.readTree(body); }
        catch (IOException invalid) { throw new EmotionAnalysisException("Imentiv returned an unreadable response.", invalid); }
    }

    private Map<String, Double> scores(JsonNode node) {
        Map<String, Double> scores = new LinkedHashMap<>();
        if (!node.isObject()) return scores;
        node.properties().forEach(entry -> {
            if (entry.getValue().isNumber() && EmotionProfiles.isUnit(entry.getValue().doubleValue()))
                scores.put(entry.getKey().toLowerCase(Locale.ROOT), entry.getValue().doubleValue());
        });
        return scores;
    }

    private RestClient client(Instant deadline) {
        checkTime(deadline);
        var copy = builder.clone();
        if (boundedTransport) {
            long remaining = Math.max(1, Duration.between(clock.instant(), deadline).toMillis());
            var factory = new SimpleClientHttpRequestFactory();
            factory.setConnectTimeout(Duration.ofMillis(Math.min(5000, remaining)));
            factory.setReadTimeout(Duration.ofMillis(Math.min(10000, remaining)));
            copy.requestFactory(factory);
        }
        return copy.build();
    }

    private void pause(Instant deadline) {
        long remaining = Math.max(0, Duration.between(clock.instant(), deadline).toMillis());
        try { Thread.sleep(Math.min(pollMillis, remaining)); }
        catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); throw new EmotionAnalysisException("Imentiv analysis was cancelled.", interrupted); }
    }
    private void checkTime(Instant deadline) {
        if (Thread.currentThread().isInterrupted()) throw new EmotionAnalysisException("Imentiv analysis was cancelled.");
        if (!clock.instant().isBefore(deadline)) throw new DeadlineExpiredException();
    }
    private static class DeadlineExpiredException extends EmotionAnalysisException {
        DeadlineExpiredException() { super("The Imentiv analysis deadline has expired; the saved job can be resumed."); }
    }
    private static ProviderEmotionResult timedOut(ProviderEmotionResult result) { return terminal(result.status()) ? result : ProviderEmotionResult.unavailable("TIMEOUT"); }
    private static boolean terminal(String state) { return !Set.of("PROCESSING", "QUEUED", "SUBMITTED").contains(state); }
    private static boolean completed(String state) { return "completed".equalsIgnoreCase(state) || "ready".equalsIgnoreCase(state); }
    private static boolean failed(String state) { return Set.of("failed", "error", "rejected", "cancelled").contains(state.toLowerCase(Locale.ROOT)); }
    private static boolean noSpeech(JsonNode analytics, JsonNode statuses) {
        return "no_speech".equalsIgnoreCase(statuses.path("speech_status").asText())
                || analytics.path("no_speech").asBoolean(false)
                || analytics.has("has_speech") && analytics.path("has_speech").isBoolean() && !analytics.path("has_speech").booleanValue();
    }
    private static Instant earlier(Instant first, Instant second) { return first.isBefore(second) ? first : second; }
    private static String identifier(JsonNode node, String previous) { String value = node.asText(""); if (value.isBlank()) return previous; validateId(value); return value; }
    private static void validateId(String value) { if (value == null || !value.matches("[A-Za-z0-9._:-]{1,128}")) throw new EmotionAnalysisException("Imentiv returned an invalid job identifier."); }
    private static void validateUrl(String url) {
        try {
            URI uri = URI.create(url);
            if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null || uri.getUserInfo() != null
                    || uri.getPort() != -1 && uri.getPort() != 443
                    || !Set.of("youtube.com", "www.youtube.com", "m.youtube.com", "youtu.be").contains(uri.getHost().toLowerCase(Locale.ROOT)))
                throw new IllegalArgumentException("Use a public HTTPS YouTube URL.");
        } catch (RuntimeException invalid) { throw new IllegalArgumentException("Use a public HTTPS YouTube URL.", invalid); }
    }
    private static void event(BiConsumer<String, ProviderEmotionResult> progress, Map<String, String> emitted, String name, ProviderEmotionResult result) {
        // Existing streamed source events represent completion or unavailability, not queued work.
        if (terminal(result.status()) && progress != null && !Objects.equals(emitted.put(name, result.status()), result.status())) progress.accept(name, result);
    }
}
