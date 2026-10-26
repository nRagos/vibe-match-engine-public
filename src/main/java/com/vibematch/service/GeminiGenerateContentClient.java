package com.vibematch.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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

import javax.net.ssl.SSLException;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.net.SocketTimeoutException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * One bounded, sequential model chain shared by Gemini-backed operations.
 *
 * @author Gabriel Chetty
 */
@Component
public class GeminiGenerateContentClient {
    private static final Logger log = LoggerFactory.getLogger(GeminiGenerateContentClient.class);
    private static final ObjectMapper ERROR_JSON = new ObjectMapper();
    private final RestClient client;
    private final String apiKey;
    private final List<String> models;
    private final Duration cooldown;
    private final Clock clock;
    // Keep expired deadlines: an in-flight success must not erase another request's cooldown.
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
        RestClientException lastFailure = null;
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
                if (!model.equals(primaryModel())) log.info("Gemini request used fallback model {}", model);
                return new GeneratedContent(body, model);
            } catch (RestClientResponseException failure) {
                int status = failure.getStatusCode().value();
                Duration wait = status == 429 ? modelQuotaCooldown(failure, model) : cooldown;
                // Only a recorded per-model quota can use another model's allowance.
                // Unclassified 429s, spending limits, authentication and bad requests stop here.
                if (status == 429 ? wait == null : status != 500 && status != 502 && status != 503 && status != 504)
                    throw failure;
                coolDown(model, wait);
                log.warn("Gemini model {} returned HTTP {}; cooldown={}s", model, status, wait.toSeconds());
                lastFailure = failure;
            } catch (RestClientException failure) {
                // Response-body timeouts can be wrapped after the HTTP request succeeds.
                // Continue the bounded model chain, but respect cancellation and TLS failures.
                if (!isTransientTransportFailure(failure)) throw failure;
                coolDown(model, cooldown);
                log.warn("Gemini model {} had a transport failure; cooldown={}s", model, cooldown.toSeconds());
                // Spring can wrap body-reading failures in a generic RestClientException.
                // Preserve the transport category for callers after the chain is exhausted.
                lastFailure = failure instanceof ResourceAccessException ? failure
                        : new ResourceAccessException("Gemini connection failed or timed out.", new IOException(failure));
            }
        }
        if (lastFailure != null) throw lastFailure;
        throw new ModelsCoolingDownException();
    }

    private void coolDown(String model, Duration wait) {
        Instant retryAt = clock.instant().plus(wait);
        unavailableUntil.merge(model, retryAt, (current, next) -> current.isAfter(next) ? current : next);
    }

    /** Keep an exhausted model out of subsequent requests until its provider retry time. */
    private Duration modelQuotaCooldown(RestClientResponseException failure, String model) {
        try {
            JsonNode error = ERROR_JSON.readTree(failure.getResponseBodyAsString()).path("error");
            if (!"RESOURCE_EXHAUSTED".equals(error.path("status").asText())) return null;
            boolean modelQuota = false;
            Duration wait = cooldown.compareTo(Duration.ofSeconds(60)) > 0 ? cooldown : Duration.ofSeconds(60);
            for (JsonNode detail : error.path("details")) {
                if ("type.googleapis.com/google.rpc.QuotaFailure".equals(detail.path("@type").asText())) {
                    JsonNode violations = detail.path("violations");
                    if (!violations.isArray() || violations.isEmpty()) return null;
                    for (JsonNode violation : violations) {
                        if (!model.equals(violation.path("quotaDimensions").path("model").asText())
                                || !violation.path("quotaMetric").asText().matches(
                                "generativelanguage\\.googleapis\\.com/generate_content_(?:(?:free|paid)_tier_)?(?:requests|input_token_count|output_token_count)"))
                            return null;
                        modelQuota = true;
                    }
                } else if ("type.googleapis.com/google.rpc.RetryInfo".equals(detail.path("@type").asText())) {
                    String delay = detail.path("retryDelay").asText();
                    if (delay.matches("\\d+(?:\\.\\d{1,9})?s"))
                        wait = longer(wait, Duration.parse("PT" + delay.replace('s', 'S')));
                }
            }
            if (!modelQuota) return null;
            String retryAfter = failure.getResponseHeaders() == null ? null
                    : failure.getResponseHeaders().getFirst("Retry-After");
            if (retryAfter != null) {
                try {
                    Duration delay = retryAfter.matches("\\d+") ? Duration.ofSeconds(Long.parseLong(retryAfter))
                            : Duration.between(clock.instant(), ZonedDateTime.parse(retryAfter, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant());
                    wait = longer(wait, delay);
                } catch (IllegalArgumentException | java.time.DateTimeException ignored) {
                    // A malformed optional header must not erase a valid model-specific quota.
                }
            }
            // Validate the resulting deadline before deciding that this response is recoverable.
            clock.instant().plus(wait);
            return wait;
        } catch (IOException | RuntimeException invalidMetadata) {
            return null;
        }
    }

    private static Duration longer(Duration first, Duration second) {
        return first.compareTo(second) >= 0 ? first : second;
    }

    private static boolean isTransientTransportFailure(RestClientException failure) {
        if (Thread.currentThread().isInterrupted()) return false;
        boolean ioFailure = false;
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (cause instanceof SSLException || cause instanceof InterruptedException
                    || (cause instanceof InterruptedIOException && !(cause instanceof SocketTimeoutException)))
                return false;
            if (cause instanceof IOException) ioFailure = true;
        }
        return ioFailure;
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
