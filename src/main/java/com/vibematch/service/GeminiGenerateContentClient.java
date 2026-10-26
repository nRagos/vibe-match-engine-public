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
import java.time.Instant;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/** One bounded, sequential model chain shared by Gemini-backed operations. */
@Component
public class GeminiGenerateContentClient {
    private static final Logger log = LoggerFactory.getLogger(GeminiGenerateContentClient.class);
    private final RestClient client;
    private final String apiKey;
    private final List<String> models;
    private final Duration cooldown;
    private final Clock clock;
    private final Map<String, Instant> unavailableUntil = new ConcurrentHashMap<>();

    @Autowired
    public GeminiGenerateContentClient(RestClient.Builder builder,
            @Value("${gemini.api-key:}") String apiKey,
            @Value("${gemini.model:gemini-3.7-flash}") String primaryModel,
            @Value("${gemini.fallback-models:gemini-3.6-flash,gemini-3.5-flash-lite}") String fallbackModels,
            @Value("${gemini.fallback-cooldown-seconds:60}") int cooldownSeconds,
            @Value("${gemini.request-timeout-seconds:60}") int timeoutSeconds) {
        this(withTimeout(builder, timeoutSeconds), apiKey, configuredModels(primaryModel, fallbackModels),
                Duration.ofSeconds(cooldownSeconds), Clock.systemUTC());
    }

    GeminiGenerateContentClient(RestClient.Builder builder, String apiKey, List<String> models,
            Duration cooldown, Clock clock) {
        var distinctModels = new LinkedHashSet<>(models);
        if (distinctModels.isEmpty() || distinctModels.size() > 3 || distinctModels.stream().anyMatch(
                name -> name == null || !name.matches("[A-Za-z0-9._-]+")))
            throw new IllegalArgumentException("Configure between one and three valid Gemini model names.");
        this.models = List.copyOf(distinctModels);
        if (cooldown.isNegative()) throw new IllegalArgumentException("Gemini cooldown cannot be negative.");
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.cooldown = cooldown;
        this.clock = clock;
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

    public GeneratedContent generate(Map<String, Object> request) {
        if (!isConfigured()) throw new IllegalStateException("Gemini is not configured.");
        RestClientResponseException lastFailure = null;
        int attempts = 0;
        for (String model : models) {
            Instant retryAt = unavailableUntil.get(model);
            if (retryAt != null && clock.instant().isBefore(retryAt)) continue;
            if (attempts > 0) pauseBeforeFallback(attempts);
            if (Thread.currentThread().isInterrupted())
                throw new ResourceAccessException("Gemini request was cancelled.");
            attempts++;
            try {
                String body = client.post().uri("/v1beta/models/{model}:generateContent", model)
                        .header("x-goog-api-key", apiKey).body(request).retrieve().body(String.class);
                unavailableUntil.remove(model);
                if (!model.equals(primaryModel())) log.info("Gemini request used fallback model {}", model);
                return new GeneratedContent(body, model);
            } catch (RestClientResponseException failure) {
                int status = failure.getStatusCode().value();
                // Quota, billing, authentication, permissions, and bad requests stop immediately.
                if (status != 500 && status != 502 && status != 503 && status != 504) throw failure;
                unavailableUntil.put(model, clock.instant().plus(cooldown));
                log.warn("Gemini model {} returned HTTP {}; cooldown={}s", model, status, cooldown.toSeconds());
                lastFailure = failure;
            }
        }
        if (lastFailure != null) throw lastFailure;
        throw new ModelsCoolingDownException();
    }

    private static void pauseBeforeFallback(int attempts) {
        try { Thread.sleep(250L * attempts + ThreadLocalRandom.current().nextLong(100)); }
        catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new ResourceAccessException("Gemini request was cancelled.");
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
