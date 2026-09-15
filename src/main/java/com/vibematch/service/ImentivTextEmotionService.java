package com.vibematch.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.vibematch.dto.ContentEmotionOutput;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import java.time.Instant;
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
        Objects.requireNonNull(contentId, "contentId must not be null");
        if (!StringUtils.hasText(text)) {
            throw new IllegalArgumentException("text must not be blank.");
        }
        if (!enabled) {
            throw new IllegalStateException(
                    "Imentiv text analysis is disabled because imentiv.api-key is not configured.");
        }

        throw new UnsupportedOperationException("not yet implemented");
    }
}
