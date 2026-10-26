package com.vibematch.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.vibematch.dto.ContentEmotionOutput;
import com.vibematch.dto.imentiv.ImentivAudioResponse;
import com.vibematch.service.exception.EmotionAnalysisException;
import com.vibematch.service.mapper.ImentivAudioEmotionMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.util.StringUtils;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Submits a public YouTube video to Imentiv's Audio API for prosodic emotion analysis
 * and maps the completed result into the shared creator-profile input contract.
 * <p>
 * Imentiv accepts the same public watch URL Gemini analyses, so no audio extraction or
 * upload happens here. Analysis is asynchronous on Imentiv's side: this service submits
 * the URL, polls the resulting audio ID until it reaches a terminal state, and maps the
 * completed result's overall emotions through {@link ImentivAudioEmotionMapper}.
 * </p>
 * <p>
 * An Imentiv API key is optional at startup so the application can run without one
 * (not every environment has one configured); {@link #isEnabled()} reports whether a
 * key was supplied, and {@link #analyseAudio(UUID, String, Instant)} fails fast with
 * {@link IllegalStateException} if called while disabled.
 * </p>
 */
@Service
public class ImentivAudioEmotionService {

    private static final Logger log = LoggerFactory.getLogger(ImentivAudioEmotionService.class);

    private static final String API_KEY_HEADER = "X-API-Key";

    /**
     * Imentiv rejects requests with 403 {@code "Missing Referer header or is_internal header"}
     * unless a Referer is present; the value itself is not validated against an allowlist,
     * so the app's own hosted URL is sent for traceability.
     */
    private static final String REFERER_HEADER_VALUE = "https://vibematch.azurewebsites.net/";

    private final RestClient restClient;
    private final ObjectMapper objectMapper;
    private final String apiKey;
    private final long pollIntervalMs;
    private final long pollTimeoutSeconds;
    private final boolean enabled;

    /**
     * Creates a configured Imentiv audio analysis client.
     *
     * @param restClientBuilder builder used to create the provider HTTP client
     * @param objectMapper JSON mapper used for submit and poll responses
     * @param apiKey Imentiv API key supplied by application configuration, or blank to disable the service
     * @param baseUrl Imentiv API base URL
     * @param pollIntervalMs delay in milliseconds between status polls
     * @param pollTimeoutSeconds maximum time in seconds to wait for analysis to complete
     * @throws NullPointerException if {@code restClientBuilder} or {@code objectMapper} is {@code null}
     */
    public ImentivAudioEmotionService(
            RestClient.Builder restClientBuilder,
            ObjectMapper objectMapper,
            @Value("${imentiv.api-key}") String apiKey,
            @Value("${imentiv.base-url}") String baseUrl,
            @Value("${imentiv.poll-interval-ms}") long pollIntervalMs,
            @Value("${imentiv.poll-timeout-seconds}") long pollTimeoutSeconds) {
        Objects.requireNonNull(restClientBuilder, "restClientBuilder must not be null");
        this.objectMapper = Objects.requireNonNull(objectMapper, "objectMapper must not be null");
        this.pollIntervalMs = pollIntervalMs;
        this.pollTimeoutSeconds = pollTimeoutSeconds;

        if (StringUtils.hasText(apiKey)) {
            this.apiKey = apiKey.trim();
            this.enabled = true;
        } else {
            log.warn("imentiv.api-key is not configured - "
                    + "audio emotion analysis via Imentiv is disabled.");
            this.apiKey = null;
            this.enabled = false;
        }

        this.restClient = restClientBuilder
                .baseUrl(baseUrl)
                .defaultHeader("Referer", REFERER_HEADER_VALUE)
                .build();
    }

    /**
     * Reports whether an Imentiv API key was configured.
     *
     * @return {@code true} if {@link #analyseAudio(UUID, String, Instant)} can be called
     */
    public boolean isEnabled() {
        return enabled;
    }

    /**
     * Submits a public YouTube video to Imentiv and returns its mapped audio emotion signal.
     * <p>
     * Blocks the calling thread while polling for completion.
     * </p>
     *
     * @param contentId identifier of the content item the audio belongs to
     * @param youtubeWatchUrl public YouTube watch URL to analyse
     * @param postedAt original publication time, or {@code null} when unavailable
     * @return mapped audio-analysis output for the creator-profile pipeline
     * @throws NullPointerException if {@code contentId} or {@code youtubeWatchUrl} is {@code null}
     * @throws IllegalStateException if no Imentiv API key was configured
     * @throws EmotionAnalysisException if Imentiv fails, times out, or returns an unusable response
     */
    public ContentEmotionOutput analyseAudio(UUID contentId, String youtubeWatchUrl, Instant postedAt) {
        return analyseDetailed(contentId, youtubeWatchUrl, postedAt).output();
    }

    public com.vibematch.dto.ProviderEmotionResult analyseDetailed(UUID contentId, String youtubeWatchUrl, Instant postedAt) {
        return analyseDetailed(contentId, youtubeWatchUrl, postedAt, null);
    }

    public com.vibematch.dto.ProviderEmotionResult analyseDetailed(UUID contentId, String youtubeWatchUrl, Instant postedAt, String existingAudioId) {
        return analyseDetailed(contentId, youtubeWatchUrl, postedAt, existingAudioId, ignored -> {});
    }

    public com.vibematch.dto.ProviderEmotionResult analyseDetailed(UUID contentId, String youtubeWatchUrl, Instant postedAt, String existingAudioId, java.util.function.Consumer<String> onJobCreated) {
        return analyseDetailed(contentId, youtubeWatchUrl, postedAt, existingAudioId, onJobCreated, () -> false);
    }

    public com.vibematch.dto.ProviderEmotionResult analyseDetailed(UUID contentId, String youtubeWatchUrl, Instant postedAt, String existingAudioId, java.util.function.Consumer<String> onJobCreated, java.util.function.BooleanSupplier cancelled) {
        Objects.requireNonNull(contentId, "contentId must not be null");
        if (!StringUtils.hasText(youtubeWatchUrl)) {
            throw new IllegalArgumentException("youtubeWatchUrl must not be blank.");
        }
        if (!enabled) {
            throw new IllegalStateException(
                    "Imentiv audio analysis is disabled because imentiv.api-key is not configured.");
        }

        try {
            String audioId = StringUtils.hasText(existingAudioId) ? existingAudioId : submit(youtubeWatchUrl);
            onJobCreated.accept(audioId);
            ImentivAudioResponse completed = pollUntilComplete(audioId, cancelled);

            var output = ImentivAudioEmotionMapper.toAudioAnalysisOutput(contentId.toString(), completed.averageAudioEmotions(), postedAt);
            return new com.vibematch.dto.ProviderEmotionResult(output, audioId,
                    java.util.List.of(com.vibematch.service.mapper.ImentivPlutchikMapping.nativeScores(completed.averageAudioEmotions())),
                    completed.segmentAudioEmotions() == null ? java.util.List.of() : completed.segmentAudioEmotions());
        } catch (EmotionAnalysisException ex) {
            log.warn("Optional Imentiv analysis did not complete for {}: {}", contentId, ex.getMessage());
            throw ex;
        } catch (RestClientResponseException ex) {
            log.error("Imentiv call failed for content {}: HTTP {}",
                    contentId, ex.getStatusCode().value());
            throw new EmotionAnalysisException(
                    "Imentiv failed to analyse audio for content " + contentId,
                    ex);
        } catch (Exception ex) {
            log.error("Imentiv call failed for content {}", contentId, ex);
            throw new EmotionAnalysisException(
                    "Imentiv failed to analyse audio for content " + contentId,
                    ex);
        }
    }

    /**
     * Submits the YouTube URL to Imentiv and returns the resulting audio analysis ID.
     */
    private String submit(String youtubeWatchUrl) throws Exception {
        MultiValueMap<String, Object> form = new LinkedMultiValueMap<>();
        form.add("media_url", youtubeWatchUrl);
        form.add("title", youtubeWatchUrl);
        form.add("description", "");
        form.add("speaker_diarization", "true");
        form.add("text_emotion_analysis", "true");

        String rawSubmitResponse = restClient.post()
                .uri("/v2/audios")
                .header(API_KEY_HEADER, apiKey)
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(form)
                .retrieve()
                .body(String.class);


        ImentivAudioResponse response = objectMapper.readValue(rawSubmitResponse, ImentivAudioResponse.class);
        if (response == null || !StringUtils.hasText(response.audioId())) {
            throw new EmotionAnalysisException("Imentiv did not return an audio analysis ID.");
        }
        return response.audioId();
    }

    /**
     * Polls Imentiv for the audio analysis until it completes, fails, or times out.
     */
    private ImentivAudioResponse pollUntilComplete(String audioId, java.util.function.BooleanSupplier cancelled) throws Exception {
        Instant deadline = Instant.now().plus(Duration.ofSeconds(pollTimeoutSeconds));

        while (true) {
            if (cancelled.getAsBoolean()) throw new EmotionAnalysisException(
                    "Imentiv polling stopped because video analysis did not complete. The submitted job can be reused.");
            if (Instant.now().isAfter(deadline)) {
                throw new EmotionAnalysisException(
                        "Timed out after " + pollTimeoutSeconds
                                + "s waiting for Imentiv audio analysis " + audioId + " to complete.");
            }

            sleep(pollIntervalMs);
            if (cancelled.getAsBoolean()) continue;

            try {
                String rawResponse = restClient.get()
                        .uri("/v1/audios/{audioId}", audioId)
                        .header(API_KEY_HEADER, apiKey)
                        .retrieve()
                        .body(String.class);


                ImentivAudioResponse response = objectMapper.readValue(rawResponse, ImentivAudioResponse.class);
                if (response == null || response.status() == null) {
                    throw new EmotionAnalysisException(
                            "Imentiv returned an unusable status for audio analysis " + audioId + ".");
                }

                switch (response.status()) {
                    case "completed" -> {
                        if (response.averageAudioEmotions() == null) {
                            throw new EmotionAnalysisException(
                                    "Imentiv reported audio analysis " + audioId
                                            + " as completed but returned no result.");
                        }
                        return response;
                    }
                    case "failed" -> throw new EmotionAnalysisException(
                            "Imentiv audio analysis " + audioId + " failed.");
                    default -> {
                        // "queue", "processing", or any other status - keep polling
                    }
                }
            } catch (HttpServerErrorException ex) {
                // Treat server errors as transient; keep polling until the deadline above is hit.
                log.warn("Imentiv poll returned {} for audio {}; retaining the submitted job until the polling deadline.",
                        ex.getStatusCode().value(), audioId);
            }
        }
    }

    /**
     * Sleeps the calling thread, wrapping interruption in the domain exception.
     */
    private void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new EmotionAnalysisException("Interrupted while waiting for Imentiv audio analysis.", ex);
        }
    }
}
