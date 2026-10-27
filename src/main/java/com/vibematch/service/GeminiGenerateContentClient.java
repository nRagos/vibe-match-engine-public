package com.vibematch.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.time.Clock;
import java.time.Duration;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

/**
 * Gemini generate-content client shared by Gemini-backed operations.
 * <p>
 * One primary model, plus at most one backup model that is tried once, only when the
 * primary returns HTTP 503. No other failure moves to another model and nothing is retried.
 * Only the first configured fallback is used; any further names are ignored.
 * </p>
 *
 * @author Gabriel Chetty
 */
@Component
public class GeminiGenerateContentClient {
    private static final Logger log = LoggerFactory.getLogger(GeminiGenerateContentClient.class);
    private final RestClient client;
    private final String apiKey;
    private final List<String> models;

    /**
     * @param cooldownSeconds accepted for configuration compatibility; the single-backup rule
     *        has no cooldown
     */
    @Autowired
    public GeminiGenerateContentClient(RestClient.Builder builder,
            @Value("${gemini.api-key:}") String apiKey,
            @Value("${gemini.model:gemini-3.7-flash}") String primaryModel,
            @Value("${gemini.fallback-models:}") String fallbackModels,
            @Value("${gemini.fallback-cooldown-seconds:60}") int cooldownSeconds,
            @Value("${gemini.request-timeout-seconds:300}") int timeoutSeconds) {
        this(withTimeout(builder, timeoutSeconds), apiKey, configuredModels(primaryModel, fallbackModels),
                Duration.ofSeconds(cooldownSeconds), Clock.systemUTC());
    }

    GeminiGenerateContentClient(RestClient.Builder builder, String apiKey, List<String> models,
            Duration cooldown, Clock clock) {
        var distinctModels = new LinkedHashSet<>(models);
        if (distinctModels.isEmpty() || distinctModels.size() > 3 || distinctModels.stream().anyMatch(
                name -> name == null || !name.matches("[A-Za-z0-9._-]+")))
            throw new IllegalArgumentException("Configure between one and three valid Gemini model names.");
        this.models = List.copyOf(distinctModels.stream().limit(2).toList());
        if (distinctModels.size() > 2)
            log.warn("Only the first Gemini fallback model is used; ignoring {}", distinctModels.stream().skip(2).toList());
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.client = builder.baseUrl("https://generativelanguage.googleapis.com").build();
    }

    /** Compatibility for explicit single-model callers and offline service fixtures. */
    static GeminiGenerateContentClient singleModel(RestClient.Builder builder, String apiKey, String model) {
        return new GeminiGenerateContentClient(builder, apiKey, List.of(model), Duration.ZERO, Clock.systemUTC());
    }

    /** Explicit callers retain their supplied HTTP transport; production uses the configured bounded client. */
    static GeminiGenerateContentClient modelChain(RestClient.Builder builder, String apiKey, String model, String fallback) {
        return new GeminiGenerateContentClient(builder, apiKey,
                configuredModels(model, fallback), Duration.ZERO, Clock.systemUTC());
    }

    public boolean isConfigured() { return !apiKey.isBlank(); }
    public String primaryModel() { return models.getFirst(); }
    public String cacheIdentity() { return String.join(",", models); }

    /**
     * Calls the primary model. Only when it is overloaded (HTTP 503) and a backup model is
     * configured is that backup called, once. Every other failure, including timeouts and
     * quota errors, is returned to the caller unchanged; nothing is retried.
     */
    public GeneratedContent generate(Map<String, Object> request) {
        if (!isConfigured()) throw new IllegalStateException("Gemini is not configured.");
        String primary = primaryModel();
        try {
            return call(primary, request);
        } catch (RestClientResponseException failure) {
            if (failure.getStatusCode().value() != 503 || models.size() < 2) throw failure;
            String backup = models.get(1);
            log.warn("Gemini model {} is unavailable (HTTP 503); trying backup model {} once", primary, backup);
            return call(backup, request);
        }
    }

    private GeneratedContent call(String model, Map<String, Object> request) {
        if (Thread.currentThread().isInterrupted()) throw new ResourceAccessException("Gemini request was cancelled.");
        try {
            String body = client.post().uri("/v1beta/models/{model}:generateContent", model)
                    .header("x-goog-api-key", apiKey).body(request).retrieve().body(String.class);
            return new GeneratedContent(body, model);
        } catch (RestClientResponseException | ResourceAccessException failure) {
            throw failure;
        } catch (RestClientException failure) {
            // Spring wraps a response-body read timeout in a generic RestClientException;
            // keep it in the transport category so callers report it as a timeout.
            for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
                if (cause instanceof java.io.IOException io)
                    throw new ResourceAccessException("Gemini connection failed or timed out.", io);
            }
            throw failure;
        }
    }

    private static RestClient.Builder withTimeout(RestClient.Builder builder, int timeoutSeconds) {
        if (timeoutSeconds < 1) throw new IllegalArgumentException("Gemini timeout must be positive.");
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(5));
        factory.setReadTimeout(Duration.ofSeconds(timeoutSeconds));
        return builder.requestFactory(factory);
    }

    private static List<String> configuredModels(String primary, String fallbacks) {
        var names = new LinkedHashSet<String>();
        names.add(primary == null ? "" : primary.trim());
        if (fallbacks != null) Arrays.stream(fallbacks.split(",")).map(String::trim)
                .filter(name -> !name.isEmpty()).forEach(names::add);
        return List.copyOf(names);
    }

    /** The requested model is retained even when the response omits modelVersion. */
    public record GeneratedContent(String body, String model) {}

    public static class ModelsCoolingDownException extends RestClientException {
        public ModelsCoolingDownException() {
            super("Gemini models are temporarily unavailable. Try again later.");
        }
    }
}
