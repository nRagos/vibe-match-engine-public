package com.vibematch.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.vibematch.dto.ContentEmotionOutput;
import com.vibematch.dto.imentiv.ImentivSentenceEmotion;
import com.vibematch.dto.imentiv.ImentivTextEmotionScores;
import com.vibematch.dto.imentiv.ImentivTextResponse;
import com.vibematch.service.mapper.ImentivTextEmotionMapper;
import com.vibematch.service.exception.EmotionAnalysisException;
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
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Submits text to Imentiv's Text Emotion API for sentiment and emotion analysis
 * and maps the completed result into the shared creator-profile input contract.
 * <p>
 * An Imentiv API key is optional at startup so the application can run without one
 * (not every environment has one configured); {@link #isEnabled()} reports whether a
 * key was supplied, and {@link #analyseText(UUID, String, Instant)} fails fast with
 * {@link IllegalStateException} if called while disabled.
 * </p>
 */
@Service
public class ImentivTextEmotionService {

    private static final Logger log = LoggerFactory.getLogger(ImentivTextEmotionService.class);
    private static final String API_KEY_HEADER = "X-API-Key";
    private static final String REFERER_HEADER_VALUE = "https://vibematch.azurewebsites.net/";

    private final RestClient restClient;
    private final ObjectMapper objectMapper;
    private final String apiKey;
    private final long pollIntervalMs;
    private final long pollTimeoutSeconds;
    private final boolean enabled;

    /**
     * Creates a configured Imentiv text analysis client.
     *
     * @param restClientBuilder  builder used to create the provider HTTP client
     * @param objectMapper       JSON mapper used for submit and poll responses
     * @param apiKey             Imentiv API key supplied by application configuration, or blank to disable the service
     * @param baseUrl            Imentiv API base URL
     * @param pollIntervalMs     delay in milliseconds between status polls
     * @param pollTimeoutSeconds maximum time in seconds to wait for analysis to complete
     * @throws NullPointerException if {@code restClientBuilder} or {@code objectMapper} is {@code null}
     */
    public ImentivTextEmotionService(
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
                    + "text emotion analysis via Imentiv is disabled.");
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
     * @return {@code true} if {@link #analyseText(UUID, String, Instant)} can be called
     */
    public boolean isEnabled() {
        return enabled;
    }

    /**
     * Submits text to Imentiv's Text Emotion API and returns the mapped emotion signal.
     *
     * @param contentId identifier of the content item this text belongs to
     * @param text      the text to analyse
     * @param postedAt  original publication time, or {@code null} when unavailable
     * @return mapped text-analysis output for the creator-profile pipeline
     * @throws NullPointerException     if {@code contentId} is {@code null}
     * @throws IllegalArgumentException if {@code text} is blank or {@code null}
     * @throws IllegalStateException    if no Imentiv API key was configured
     */
    public ContentEmotionOutput analyseText(UUID contentId, String text, Instant postedAt) {
        return analyseDetailed(contentId, text, postedAt).output();
    }

    /** Audience insights retain the native vocabulary without entering creator matching. */
    public record DetailedTextAnalysis(ContentEmotionOutput output, java.util.Map<String, Double> rawEmotions) {}

    public DetailedTextAnalysis analyseTextDetailed(UUID contentId, String text, Instant postedAt) {
        var result = analyseDetailed(contentId, text, postedAt);
        java.util.Map<String, Double> sums = new java.util.LinkedHashMap<>();
        result.nativeObservations().forEach(reading -> reading.forEach((label, value) -> {
            if (value != null) sums.merge(label, value, Double::sum);
        }));
        // Audience reactions report mean expression across sentences. Canonical source
        // blending below still averages each mapped axis only over measured observations.
        sums.replaceAll((label, sum) -> sum / result.nativeObservations().size());
        return new DetailedTextAnalysis(result.output(), sums);
    }

    public com.vibematch.dto.ProviderEmotionResult analyseDetailed(UUID contentId, String text, Instant postedAt) {
        return analyseDetailed(contentId, text, postedAt, null);
    }

    public com.vibematch.dto.ProviderEmotionResult analyseDetailed(UUID contentId, String text, Instant postedAt, String existingTextId) {
        Objects.requireNonNull(contentId, "contentId must not be null");
        if (!StringUtils.hasText(text)) {
            throw new IllegalArgumentException("text must not be blank.");
        }
        if (!enabled) {
            throw new IllegalStateException(
                    "Imentiv text analysis is disabled because imentiv.api-key is not configured.");
        }

        try {
            String textId = StringUtils.hasText(existingTextId) ? existingTextId : submit(contentId, text);
            ImentivTextResponse completed = pollUntilComplete(textId);
            var observations = completed.sentenceEmotions().stream()
                    .filter(s -> s != null && s.emotions() != null).map(s -> com.vibematch.service.mapper.ImentivPlutchikMapping.nativeScores(s.emotions())).toList();
            if (observations.isEmpty()) throw new EmotionAnalysisException("No usable sentence readings.");
            java.util.Map<com.vibematch.model.enums.ProfileEmotions, Double> totals = new java.util.EnumMap<>(com.vibematch.model.enums.ProfileEmotions.class);
            java.util.Map<com.vibematch.model.enums.ProfileEmotions, Integer> counts = new java.util.EnumMap<>(com.vibematch.model.enums.ProfileEmotions.class);
            for (var observation : observations) com.vibematch.service.mapper.ImentivPlutchikMapping.text(observation).forEach((e, v) -> {
                totals.merge(e, v, Double::sum); counts.merge(e, 1, Integer::sum);
            });
            totals.replaceAll((e, v) -> v / counts.get(e));
            var output = new ContentEmotionOutput(contentId.toString(), com.vibematch.model.enums.ContentSignalType.CAPTION_TEXT, postedAt, totals, 1);
            return new com.vibematch.dto.ProviderEmotionResult(output, textId, observations, java.util.List.of());
        } catch (EmotionAnalysisException ex) {
            log.warn("Optional Imentiv analysis did not complete for {}: {}", contentId, ex.getMessage());
            throw ex;
        } catch (RestClientResponseException ex) {
            log.error("Imentiv text call failed for content {}: HTTP {}",
                    contentId, ex.getStatusCode().value());
            throw new EmotionAnalysisException(
                    "Imentiv failed to analyse text for content " + contentId, ex);
        } catch (Exception ex) {
            log.error("Imentiv text call failed for content {}", contentId, ex);
            throw new EmotionAnalysisException(
                    "Imentiv failed to analyse text for content " + contentId, ex);
        }
    }

    /**
     * Submits the text to Imentiv and returns the resulting text analysis ID.
     */
    private String submit(UUID contentId, String text) throws Exception {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("text", text);
        form.add("title", contentId.toString());
        form.add("description", "");

        String rawSubmitResponse = restClient.post()
                .uri("/v2/texts")
                .header(API_KEY_HEADER, apiKey)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .body(String.class);


        ImentivTextResponse response = objectMapper.readValue(rawSubmitResponse, ImentivTextResponse.class);
        if (response == null || !StringUtils.hasText(response.textId())) {
            throw new EmotionAnalysisException("Imentiv did not return a text analysis ID.");
        }
        return response.textId();
    }

    /**
     * Polls Imentiv for the text analysis until it completes, fails, or times out.
     */
    private ImentivTextResponse pollUntilComplete(String textId) throws Exception {
        Instant deadline = Instant.now().plus(Duration.ofSeconds(pollTimeoutSeconds));

        while (true) {
            if (Instant.now().isAfter(deadline)) {
                throw new EmotionAnalysisException(
                        "Timed out after " + pollTimeoutSeconds
                                + "s waiting for Imentiv text analysis " + textId + " to complete.");
            }

            sleep(pollIntervalMs);

            try {
                String rawResponse = restClient.get()
                        .uri("/v1/texts/{textId}", textId)
                        .header(API_KEY_HEADER, apiKey)
                        .retrieve()
                        .body(String.class);


                ImentivTextResponse response = objectMapper.readValue(rawResponse, ImentivTextResponse.class);
                if (response == null || response.status() == null) {
                    throw new EmotionAnalysisException(
                            "Imentiv returned an unusable status for text analysis " + textId + ".");
                }

                switch (response.status()) {
                    case "completed" -> {
                        if (response.sentenceEmotions().isEmpty()) {
                            throw new EmotionAnalysisException(
                                    "Imentiv reported text analysis " + textId
                                            + " as completed but returned no sentence emotions.");
                        }
                        return response;
                    }
                    case "failed" -> throw new EmotionAnalysisException(
                            "Imentiv text analysis " + textId + " failed.");
                    default -> {
                        // "queue", "processing", or any other status -- keep polling
                    }
                }
            } catch (HttpServerErrorException ex) {
                log.warn("Imentiv poll returned {} for text {} (will retry): {}",
                        ex.getStatusCode().value(), textId, ex.getMessage());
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
            throw new EmotionAnalysisException("Interrupted while waiting for Imentiv text analysis.", ex);
        }
    }
}
