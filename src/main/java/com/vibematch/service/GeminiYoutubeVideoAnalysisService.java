package com.vibematch.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.vibematch.dto.gemini.GeminiGenerateContentResponse;
import com.vibematch.dto.gemini.GeminiYoutubeEmotionResponse;
import com.vibematch.dto.gemini.PlutchikScores;
import com.vibematch.dto.gemini.YoutubeVideoEmotionAnalysisResult;
import com.vibematch.service.exception.EmotionAnalysisException;
import com.vibematch.service.parser.GeminiGenerateContentResponseParser;
import com.vibematch.service.support.EmotionScoreNormalizer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Analyses a public YouTube video with Gemini and returns a constrained Plutchik
 * emotion result for the creator-profile pipeline.
 * <p>
 * The service sends the public watch URL directly to Gemini, requires structured
 * JSON for all eight emotion axes, and sanitises nullable or out-of-range provider
 * values before returning them. It does not download or store the video locally.
 * </p>
 *
 * @author Gabriel Chetty
 * @version 2.0
 * @since 2026-08-09
 */
@Service
public class GeminiYoutubeVideoAnalysisService {

    private static final Logger log = LoggerFactory.getLogger(GeminiYoutubeVideoAnalysisService.class);

    /** Prompt contract version stored with each analysis for reproducibility. */
    public static final String PROMPT_VERSION = "plutchik-youtube-url-v1";
    private static final String GEMINI_API_KEY_HEADER = "x-goog-api-key";
    private static final Set<String> ALLOWED_HOSTS =
            Set.of("youtube.com", "www.youtube.com", "m.youtube.com", "youtu.be");

    /** Structured-response schema that constrains Gemini to the persisted analysis contract. */
    private static final Map<String, Object> RESPONSE_SCHEMA = Map.of(
            "type", "object",
            "properties", Map.of(
                    "scores", plutchikScoreSchema(),
                    "dominantEmotion", Map.of(
                            "type", "string",
                            "enum", List.of(
                                    "joy", "trust", "fear", "surprise",
                                    "sadness", "disgust", "anger", "anticipation")),
                    "confidence", Map.of("type", "number", "minimum", 0, "maximum", 1),
                    "evidence", Map.of("type", "array", "items", Map.of("type", "string")),
                    "warnings", Map.of("type", "array", "items", Map.of("type", "string"))
            ),
            "required", List.of("scores", "dominantEmotion", "confidence", "evidence", "warnings"));

    private final RestClient restClient;
    private final ObjectMapper objectMapper;
    private final String apiKey;
    private final String model;
    @Nullable
    private final String fallbackModel;

    /**
     * Creates a configured Gemini client for public YouTube URL analysis.
     *
     * @param restClientBuilder builder used to create the provider HTTP client
     * @param objectMapper JSON mapper used for response envelopes and emotion payloads
     * @param apiKey Gemini API key supplied by application configuration
     * @param model Gemini model name used by the generate-content endpoint
     * @throws NullPointerException if {@code restClientBuilder} or {@code objectMapper} is {@code null}
     * @throws IllegalStateException if required Gemini text configuration is missing
     */
    public GeminiYoutubeVideoAnalysisService(
            RestClient.Builder restClientBuilder,
            ObjectMapper objectMapper,
            String apiKey,
            String model) {
        this(restClientBuilder, objectMapper, apiKey, model, null);
    }

    /**
     * Creates a configured Gemini client with an optional backup model and no read timeout.
     *
     * @param fallbackModel model used once when {@code model} returns HTTP 503, or blank to disable
     */
    public GeminiYoutubeVideoAnalysisService(
            RestClient.Builder restClientBuilder,
            ObjectMapper objectMapper,
            String apiKey,
            String model,
            @Nullable String fallbackModel) {
        this(restClientBuilder, objectMapper, apiKey, model, fallbackModel, null);
    }

    /**
     * Creates the production Gemini client.
     *
     * @param fallbackModel model used once when {@code model} returns HTTP 503, or blank to disable
     * @param readTimeoutSeconds longest wait for Gemini's response, so a stalled call fails
     *        instead of holding its thread indefinitely; {@code null} keeps the builder's defaults
     */
    @Autowired
    public GeminiYoutubeVideoAnalysisService(
            RestClient.Builder restClientBuilder,
            ObjectMapper objectMapper,
            @Value("${gemini.api-key:}") String apiKey,
            @Value("${gemini.model:gemini-3.7-flash}") String model,
            @Value("${gemini.fallback-model:}") @Nullable String fallbackModel,
            @Value("${gemini.read-timeout-seconds:300}") @Nullable Long readTimeoutSeconds) {
        this.objectMapper = Objects.requireNonNull(objectMapper, "objectMapper must not be null");
        this.apiKey = requireText(apiKey, "gemini.api-key", "GEMINI_API_KEY");
        this.model = requireText(model, "gemini.model", null);
        this.fallbackModel = StringUtils.hasText(fallbackModel) ? fallbackModel.trim() : null;
        RestClient.Builder builder = restClientBuilder.baseUrl("https://generativelanguage.googleapis.com");
        if (readTimeoutSeconds != null) {
            SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
            requestFactory.setConnectTimeout(Duration.ofSeconds(10));
            requestFactory.setReadTimeout(Duration.ofSeconds(readTimeoutSeconds));
            builder.requestFactory(requestFactory);
        }
        this.restClient = builder.build();
    }

    /**
     * Analyses one public YouTube video and associates the result with its candidate.
     * <p>
     * Only HTTPS URLs on the supported YouTube hosts are accepted. Provider scores
     * and confidence are clamped, while omitted evidence and warning collections are
     * returned as empty immutable lists.
     * </p>
     *
     * @param candidateId identifier of the discovered YouTube candidate
     * @param youtubeWatchUrl public HTTPS YouTube watch or short URL
     * @return structured emotion scores and provider metadata for the candidate
     * @throws NullPointerException if {@code candidateId} is {@code null}
     * @throws IllegalArgumentException if {@code youtubeWatchUrl} is blank, malformed, or unsupported
     * @throws EmotionAnalysisException if Gemini fails or returns an unusable response
     */
    public YoutubeVideoEmotionAnalysisResult analyse(UUID candidateId, String youtubeWatchUrl) {
        Objects.requireNonNull(candidateId, "candidateId must not be null");
        validateYoutubeUrl(youtubeWatchUrl);

        try {
            List<Map<String, Object>> parts = List.of(
                    Map.of("text", prompt()),
                    Map.of("file_data", Map.of("file_uri", youtubeWatchUrl)));

            Map<String, Object> requestBody = Map.of(
                    "contents", List.of(Map.of("parts", parts)),
                    "generationConfig", Map.of(
                            "temperature", 0.1,
                            "responseMimeType", "application/json",
                            "responseSchema", RESPONSE_SCHEMA));

            String usedModel = model;
            String rawResponse;
            try {
                rawResponse = generateContent(model, requestBody);
            } catch (HttpServerErrorException.ServiceUnavailable ex) {
                if (fallbackModel == null) {
                    throw ex;
                }
                log.warn("Gemini model {} unavailable (HTTP 503) for YouTube candidate {}; "
                        + "trying fallback model {}", model, candidateId, fallbackModel);
                usedModel = fallbackModel;
                rawResponse = generateContent(fallbackModel, requestBody);
            }

            log.debug("Gemini full raw response: {}", rawResponse);

            GeminiGenerateContentResponse envelope =
                    objectMapper.readValue(rawResponse, GeminiGenerateContentResponse.class);
            String json = GeminiGenerateContentResponseParser.extractText(envelope);
            GeminiYoutubeEmotionResponse response =
                    objectMapper.readValue(json, GeminiYoutubeEmotionResponse.class);

            PlutchikScores scores = response.scores() == null
                    ? new PlutchikScores(0, 0, 0, 0, 0, 0, 0, 0)
                    : response.scores().clamp();

            String contentSummary = (response.analysis() != null)
                    ? response.analysis().summary()
                    : null;

            return new YoutubeVideoEmotionAnalysisResult(
                    candidateId,
                    usedModel,
                    PROMPT_VERSION,
                    scores,
                    response.dominantEmotion(),
                    EmotionScoreNormalizer.clamp01(response.confidence()),
                    response.evidence() == null ? List.of() : List.copyOf(response.evidence()),
                    response.warnings() == null ? List.of() : List.copyOf(response.warnings()),
                    contentSummary);
        } catch (EmotionAnalysisException ex) {
            throw ex;
        } catch (RestClientResponseException ex) {
            log.error("Gemini call failed for YouTube candidate {}: HTTP {} - {}",
                    candidateId, ex.getStatusCode().value(), ex.getResponseBodyAsString(), ex);
            throw new EmotionAnalysisException(
                    "Gemini failed to analyse YouTube candidate " + candidateId,
                    ex);
        } catch (Exception ex) {
            log.error("Gemini call failed for YouTube candidate {}", candidateId, ex);
            throw new EmotionAnalysisException(
                    "Gemini failed to analyse YouTube candidate " + candidateId,
                    ex);
        }
    }

    private String generateContent(String modelName, Map<String, Object> requestBody) {
        return restClient.post()
                .uri("/v1beta/models/{model}:generateContent", modelName)
                .header(GEMINI_API_KEY_HEADER, apiKey)
                .body(requestBody)
                .retrieve()
                .body(String.class);
    }

    /**
     * Rejects URLs that cannot safely be sent to Gemini as public YouTube content.
     *
     * @param value candidate watch URL
     * @throws IllegalArgumentException if the URL is blank, malformed, non-HTTPS, or off-domain
     */
    private void validateYoutubeUrl(String value) {
        if (!StringUtils.hasText(value)) {
            throw new IllegalArgumentException("YouTube watch URL must not be blank.");
        }
        URI uri;
        try {
            uri = URI.create(value);
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Invalid YouTube watch URL.", ex);
        }

        if (!"https".equalsIgnoreCase(uri.getScheme())
                || uri.getHost() == null
                || !ALLOWED_HOSTS.contains(uri.getHost().toLowerCase())) {
            throw new IllegalArgumentException("Only public HTTPS YouTube URLs can be analysed.");
        }
    }

    /**
     * Builds the provider instructions for audience-facing YouTube emotion analysis.
     *
     * @return versioned analysis prompt paired with {@link #PROMPT_VERSION}
     */
    private String prompt() {
        return """
                Analyse the supplied public YouTube video for VibeMatch.

                Estimate the audience-facing emotional tone across the complete video,
                using both visible content and audible delivery where available.

                Constraints:
                - Do not diagnose the creator's real psychological state.
                - Score only the communicated content tone using Plutchik's eight primary emotions.
                - Scores are independent intensities from 0.0 to 1.0 and need not sum to 1.
                - Use low confidence and warnings when the video is unavailable, ambiguous,
                  mostly text, or contains weak emotional evidence.
                - Return JSON only and follow the supplied response schema.
                """;
    }

    /**
     * Builds the structured-response schema for all eight Plutchik emotion scores.
     *
     * @return required score object whose values are bounded from 0.0 to 1.0
     */
    private static Map<String, Object> plutchikScoreSchema() {
        Map<String, Object> value = Map.of("type", "number", "minimum", 0, "maximum", 1);
        return Map.of(
                "type", "object",
                "properties", Map.of(
                        "joy", value,
                        "trust", value,
                        "fear", value,
                        "surprise", value,
                        "sadness", value,
                        "disgust", value,
                        "anger", value,
                        "anticipation", value),
                "required", List.of(
                        "joy", "trust", "fear", "surprise",
                        "sadness", "disgust", "anger", "anticipation"));
    }

    /**
     * Requires configuration text so provider calls fail at startup rather than mid-analysis.
     *
     * @param value configured value to validate
     * @param propertyName application property named in validation messages
     * @param environmentVariableName optional environment variable named in validation messages
     * @return the trimmed configuration value
     * @throws IllegalStateException if {@code value} is blank
     */
    private static String requireText(String value, String propertyName, String environmentVariableName) {
        if (StringUtils.hasText(value)) {
            return value.trim();
        }
        String message = propertyName + " must be configured";
        if (StringUtils.hasText(environmentVariableName)) {
            message += " through " + environmentVariableName;
        }
        throw new IllegalStateException(message);
    }
}
