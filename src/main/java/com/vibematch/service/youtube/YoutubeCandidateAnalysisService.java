package com.vibematch.service.youtube;
import com.vibematch.dto.*;
import com.vibematch.dto.gemini.*;
import com.vibematch.dto.youtube.*;
import com.vibematch.dto.imentiv.*;
import com.vibematch.service.*;
import com.vibematch.service.support.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;
import jakarta.annotation.PreDestroy;
import java.util.*;
import java.time.*;
import java.util.concurrent.*;
import java.util.function.BiConsumer;

/**
 * Runs the shared candidate-analysis workflow for REST, batches, and streaming clients.
 * <p>
 * The same claim and persistence path handles cached results and explicit refreshes.
 * Provider work is separated from transactional persistence so progress transport
 * does not change the stored blend, timeline, or creator-profile rebuilding rules.
 * </p>
 * <p>
 * Imentiv starts after Gemini settles, choosing its audio/text path on success
 * or one multimodal video job on failure. Configured transcripts or Gemini's summary
 * supply text on the successful Gemini path. Saved source input kinds distinguish both
 * paths, and incomplete fallback readings remain excluded from profile evidence.
 * </p>
 *
 * @author Gabriel Chetty
 */
@Service
public class YoutubeCandidateAnalysisService {
    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(YoutubeCandidateAnalysisService.class);
    private final YoutubeAnalysisPersistenceService persistence;
    private final GeminiYoutubeVideoAnalysisService gemini;
    private final YoutubeCreatorAnalysisLockRegistry locks;
    private final ImentivAudioEmotionService audio;
    private final ImentivTextEmotionService text;
    private final YoutubeTranscriptService transcript;
    private final YoutubeCommentPreparationService comments;
    private final ImentivVideoEmotionService imentivVideo;
    private static final Duration ATTEMPT_TIMEOUT = Duration.ofSeconds(540);
    private final ExecutorService executor = new ThreadPoolExecutor(3, 3, 30, TimeUnit.SECONDS, new ArrayBlockingQueue<>(12),
            task -> { var thread = new Thread(task, "emotion-provider"); thread.setDaemon(true); return thread; }, new ThreadPoolExecutor.AbortPolicy());
    @Autowired
    public YoutubeCandidateAnalysisService(YoutubeAnalysisPersistenceService persistence, GeminiYoutubeVideoAnalysisService gemini,
            YoutubeCreatorAnalysisLockRegistry locks, @Nullable ImentivAudioEmotionService audio, @Nullable ImentivTextEmotionService text,
            @Nullable YoutubeTranscriptService transcript, @Nullable YoutubeCommentPreparationService comments,
            @Nullable ImentivVideoEmotionService imentivVideo) {
        this.persistence = persistence; this.gemini = gemini; this.locks = locks; this.audio = audio; this.text = text;
        this.transcript = transcript; this.comments = comments;
        this.imentivVideo = imentivVideo;
    }
    public YoutubeCandidateAnalysisService(YoutubeAnalysisPersistenceService persistence, GeminiYoutubeVideoAnalysisService gemini,
            YoutubeCreatorAnalysisLockRegistry locks, ImentivAudioEmotionService audio, ImentivTextEmotionService text,
            YoutubeTranscriptService transcript, YoutubeCommentPreparationService comments) {
        this(persistence, gemini, locks, audio, text, transcript, comments, null);
    }
    public YoutubeCandidateAnalysisService(YoutubeAnalysisPersistenceService persistence, GeminiYoutubeVideoAnalysisService gemini,
            YoutubeCreatorAnalysisLockRegistry locks, ImentivAudioEmotionService audio, ImentivTextEmotionService text) {
        this(persistence, gemini, locks, audio, text, null, null);
    }
    public YoutubeCandidateAnalysisService(YoutubeAnalysisPersistenceService persistence, GeminiYoutubeVideoAnalysisService gemini,
            YoutubeCreatorAnalysisLockRegistry locks, ImentivAudioEmotionService audio, ImentivTextEmotionService text, YoutubeTranscriptService transcript) {
        this(persistence, gemini, locks, audio, text, transcript, null);
    }
    public YoutubeCandidateAnalysisService(YoutubeAnalysisPersistenceService persistence, GeminiYoutubeVideoAnalysisService gemini) {
        this(persistence, gemini, new YoutubeCreatorAnalysisLockRegistry(), null, null);
    }
    public YoutubeAnalysisResponse analyse(UUID id) { return analyse(id, false, (event, data) -> {}); }
    public YoutubeAnalysisResponse analyse(UUID id, boolean refresh) { return analyse(id, refresh, (event, data) -> {}); }
    public YoutubeAnalysisResponse getCompletedResult(UUID id) { return persistence.getCompletedResult(id); }
    public YoutubeAnalysisResponse analyse(UUID id, boolean refresh, BiConsumer<String, Object> progress) {
        java.time.Instant requestedAt = java.time.Instant.now();
        return locks.withCreatorLock(persistence.getCreatorId(id), () -> {
            var claim = persistence.claim(id, refresh, requestedAt);
            if (claim.alreadyAnalysed()) {
                var stored = persistence.getCompletedResult(id);
                replay(stored, progress); return stored;
            }
            Instant deadline = Instant.now().plus(ATTEMPT_TIMEOUT);
            try {
                if (Thread.currentThread().isInterrupted()) throw new CancellationException("Analysis was cancelled.");
                YoutubeVideoEmotionAnalysisResult videoResult = null;
                RuntimeException geminiFailure = null;
                try {
                    // Gabriel: wait for the bounded Gemini chain before buying either Imentiv path.
                    videoResult = await(executor.submit(() -> gemini.analyse(id, claim.watchUrl(), claim.durationSeconds())),
                            earlier(deadline, Instant.now().plusSeconds(195)));
                    // A returned payload must still be usable before choosing the cheaper companion path.
                    Map<String, Double> geminiScores;
                    try {
                        if (videoResult == null || videoResult.aggregateScores() == null)
                            throw new IllegalArgumentException("Missing Gemini scores");
                        geminiScores = EmotionBlend.named(videoResult.aggregateScores());
                    } catch (IllegalArgumentException invalidReading) {
                        videoResult = null;
                        throw new com.vibematch.service.exception.EmotionAnalysisException("Gemini returned unusable emotion scores.", invalidReading);
                    }
                    emit(progress, "gemini-complete", Map.of("scores", geminiScores));
                } catch (RuntimeException failure) {
                    if (!canUseFallback(failure)) throw failure;
                    geminiFailure = failure;
                    emit(progress, "gemini-skipped", Map.of("reason", AnalysisFailureDetails.message(failure)));
                }
                YoutubeAnalysisResponse result;
                if (videoResult == null && imentivVideo != null && imentivVideo.isEnabled()) {
                    emit(progress, "imentiv-fallback-started", Map.of("reason", "Gemini unavailable — using Imentiv analysis"));
                    var fallback = await(executor.submit(() -> imentivVideo.analyse(id, claim.watchUrl(), claim.publishedAt(),
                            deadline, persistence.existingVideoJob(id),
                            job -> persistence.recordVideoJob(id, claim.attemptId(), job),
                            (source, reading) -> sourceEvent(progress, source, reading))), deadline);
                    result = persistence.completeDetailed(id, null, fallback.visual(), fallback.audio(), fallback.text(),
                            fallback.frames(), claim.attemptId(), "IMENTIV_TRANSCRIPT");
                } else {
                    var geminiReading = videoResult;
                    Future<ProviderEmotionResult> voice = executor.submit(() -> {
                        requireTime(deadline);
                        return audio == null || !audio.isEnabled() ? ProviderEmotionResult.unavailable("DISABLED")
                            : audio.analyseDetailed(id, claim.watchUrl(), claim.publishedAt(), persistence.existingAudioJobId(id),
                                    job -> persistence.recordAudioJobId(id, claim.attemptId(), job),
                                    () -> Thread.currentThread().isInterrupted() || !Instant.now().isBefore(deadline));
                    });
                    boolean transcriptEnabled = transcript != null && transcript.isEnabled();
                    Future<ProviderEmotionResult> language = executor.submit(() -> {
                        requireTime(deadline);
                        if (text == null || !text.isEnabled()) return ProviderEmotionResult.unavailable("DISABLED");
                        if (transcriptEnabled) {
                            var words = transcript.fetchTranscript(id, claim.watchUrl());
                            requireTime(deadline);
                            return words.isEmpty() ? ProviderEmotionResult.unavailable("NO_SPEECH")
                                    : text.analyseDetailed(id, words.get(), claim.publishedAt());
                        }
                        return geminiReading == null || geminiReading.contentSummary() == null || geminiReading.contentSummary().isBlank()
                                ? ProviderEmotionResult.unavailable("NO_SUMMARY")
                                : text.analyseDetailed(id, geminiReading.contentSummary(), claim.publishedAt());
                    });
                    ProviderEmotionResult audioResult;
                    ProviderEmotionResult textResult;
                    try {
                        audioResult = optional(voice, deadline);
                        sourceEvent(progress, "imentiv", audioResult);
                        textResult = optional(language, deadline);
                        sourceEvent(progress, "text", textResult);
                    } finally {
                        if (!voice.isDone()) voice.cancel(true);
                        if (!language.isDone()) language.cancel(true);
                    }
                    if (videoResult == null && audioResult.output() == null && textResult.output() == null)
                        throw geminiFailure == null ? new com.vibematch.service.exception.EmotionAnalysisException("No analysis source produced a reading.") : geminiFailure;
                    result = transcriptEnabled
                            ? persistence.completeDetailed(id, videoResult, audioResult, textResult, claim.attemptId(), "TRANSCRIPT")
                            : persistence.completeDetailed(id, videoResult, audioResult, textResult, claim.attemptId());
                }
                startComments(id);
                emit(progress, "aggregation-complete", result);
                return result;
            } catch (RuntimeException failure) {
                try { persistence.markFailed(id, claim.attemptId(), failure); }
                catch (RuntimeException saveFailure) { log.warn("Could not record failure for candidate {}: {}", id, saveFailure.getClass().getSimpleName()); }
                emit(progress, "analysis-failed", Map.of("error", AnalysisFailureDetails.message(failure)));
                throw failure;
            }
        });
    }
    private static Instant earlier(Instant first, Instant second) { return first.isBefore(second) ? first : second; }
    private static void requireTime(Instant deadline) {
        if (Thread.currentThread().isInterrupted()) throw new CancellationException("Analysis was cancelled.");
        if (!Instant.now().isBefore(deadline))
            throw new com.vibematch.service.exception.EmotionAnalysisException("Analysis reached its time limit.");
    }
    private static <T> T await(Future<T> task, Instant deadline) {
        try {
            long remaining = Duration.between(Instant.now(), deadline).toMillis();
            if (remaining <= 0) throw new TimeoutException();
            return task.get(remaining, TimeUnit.MILLISECONDS);
        } catch (InterruptedException interrupted) {
            task.cancel(true); Thread.currentThread().interrupt();
            throw new CancellationException("Analysis was cancelled. The saved provider job can be resumed.");
        } catch (TimeoutException timeout) {
            task.cancel(true);
            throw new com.vibematch.service.exception.EmotionAnalysisException("Analysis reached its time limit. The saved provider job can be resumed.", timeout);
        } catch (ExecutionException failure) {
            Throwable cause = failure.getCause();
            throw cause instanceof RuntimeException runtime ? runtime : new CompletionException(cause);
        }
    }
    private static ProviderEmotionResult optional(Future<ProviderEmotionResult> task, Instant deadline) {
        try { return await(task, deadline); }
        catch (RuntimeException failure) {
            if (!canUseFallback(failure)) throw failure;
            return ProviderEmotionResult.unavailable(Instant.now().isBefore(deadline) ? "FAILED" : "TIMED_OUT");
        }
    }
    private static boolean canUseFallback(RuntimeException failure) {
        if (Thread.currentThread().isInterrupted() || failure instanceof IllegalArgumentException
                || failure instanceof CancellationException || failure instanceof YoutubeConflictException) return false;
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (cause instanceof InterruptedException || cause instanceof CancellationException
                    || cause instanceof java.io.InterruptedIOException && !(cause instanceof java.net.SocketTimeoutException)) return false;
        }
        return true;
    }
    private void startComments(UUID id) {
        if (comments == null || !comments.isConfigured()) return;
        try { comments.prepare(id); }
        catch (RuntimeException failure) { log.info("Audience comment preparation could not start for {} ({})", id, failure.getClass().getSimpleName()); }
    }
    private void replay(YoutubeAnalysisResponse result, BiConsumer<String, Object> progress) {
        if (result.sourceStatuses().containsKey("imentivVisual") && !"SKIPPED".equals(result.sourceStatuses().get("imentivVisual")))
            emit(progress, "imentiv-fallback-started", Map.of("reason", "Gemini unavailable — using Imentiv analysis"));
        for (String source : List.of("gemini", "imentivVisual", "imentivAudio", "imentivText")) {
            String event = source.equals("gemini") ? "gemini" : source.equals("imentivVisual") ? "imentiv-visual" : source.equals("imentivAudio") ? "imentiv" : "text";
            boolean ready = "READY".equals(result.sourceStatuses().get(source));
            emit(progress, event + (ready ? "-complete" : "-skipped"), ready
                    ? Map.of("scores", result.providerScores().get(source)) : Map.of("reason", result.sourceStatuses().getOrDefault(source, "Refresh required")));
        }
        emit(progress, "aggregation-complete", result);
    }
    private static void sourceEvent(BiConsumer<String, Object> progress, String event, ProviderEmotionResult result) {
        emit(progress, event + (result.output() == null ? "-skipped" : "-complete"), result.output() == null
                ? Map.of("reason", result.status()) : Map.of("scores", EmotionProfiles.named(result.output().emotionScores())));
    }
    private static void emit(BiConsumer<String, Object> progress, String event, Object data) {
        try { progress.accept(event, data); } catch (RuntimeException ignored) { /* Client disconnect must not cancel persistence. */ }
    }
    @PreDestroy public void shutdown() { executor.shutdownNow(); }
}
