package com.vibematch.service.youtube;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.vibematch.service.exception.EmotionAnalysisException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Fetches the spoken transcript of a public YouTube video from the FastAPI transcript service
 * ({@code POST /api/v1/transcript}), for use as the input to text emotion analysis.
 * <p>
 * The service is optional: when {@code transcript.base-url} is blank, {@link #isEnabled()}
 * returns {@code false} and the shared pipeline can use Gemini's summary instead.
 * </p>
 */
@Service
public class YoutubeTranscriptService {

    private static final Logger log = LoggerFactory.getLogger(YoutubeTranscriptService.class);

    @Nullable
    private final RestClient restClient;

    /**
     * @param baseUrl transcript service root, e.g. {@code http://localhost:8000}, or blank to disable
     * @param readTimeoutSeconds how long to wait for a transcript; Whisper on CPU takes ~25-40s per Short
     */
    @Autowired
    public YoutubeTranscriptService(
            RestClient.Builder restClientBuilder,
            @Value("${transcript.base-url:}") String baseUrl,
            @Value("${transcript.read-timeout-seconds:120}") long readTimeoutSeconds) {
        if (!StringUtils.hasText(baseUrl)) {
            log.warn("transcript.base-url is not configured - transcript-based text analysis is disabled.");
            this.restClient = null;
            return;
        }
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(10));
        requestFactory.setReadTimeout(Duration.ofSeconds(readTimeoutSeconds));
        this.restClient = restClientBuilder
                .baseUrl(baseUrl.trim())
                .requestFactory(requestFactory)
                .build();
    }

    /** Allows tests to supply a mock HTTP transport. */
    YoutubeTranscriptService(RestClient restClient) {
        this.restClient = Objects.requireNonNull(restClient);
    }

    public boolean isEnabled() {
        return restClient != null;
    }

    /**
     * Returns the plain-text transcript of a video.
     *
     * @return the transcript, or empty when the video has no speech (e.g. music only)
     * @throws EmotionAnalysisException if the service fails, times out, or is unreachable
     * @throws IllegalStateException if the service is not configured
     */
    public Optional<String> fetchTranscript(UUID candidateId, String youtubeWatchUrl) {
        if (restClient == null) {
            throw new IllegalStateException("Transcript service is not configured (transcript.base-url).");
        }

        TranscriptResponse response;
        try {
            response = restClient.post()
                    .uri("/api/v1/transcript")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("url", youtubeWatchUrl, "source", "auto", "write_file", false))
                    .retrieve()
                    .body(TranscriptResponse.class);
        } catch (RestClientResponseException ex) {
            throw new EmotionAnalysisException(
                    "Transcript service returned HTTP " + ex.getStatusCode().value()
                            + " for candidate " + candidateId + ": " + ex.getResponseBodyAsString(),
                    ex);
        } catch (ResourceAccessException ex) {
            throw new EmotionAnalysisException(
                    "Transcript service unreachable or timed out for candidate " + candidateId
                            + ": " + ex.getMessage(),
                    ex);
        }

        if (response == null) {
            throw new EmotionAnalysisException(
                    "Transcript service returned an empty response for candidate " + candidateId);
        }
        if (response.warnings() != null && !response.warnings().isEmpty()) {
            log.info("Transcript warnings for candidate {}: {}", candidateId, response.warnings());
        }
        if (Boolean.FALSE.equals(response.hasSpeech()) || !StringUtils.hasText(response.transcript())) {
            return Optional.empty();
        }
        return Optional.of(response.transcript().trim());
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record TranscriptResponse(
            @Nullable String transcript,
            @JsonProperty("has_speech") @Nullable Boolean hasSpeech,
            @Nullable List<String> warnings) {}
}
