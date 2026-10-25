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
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.net.URI;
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
    public static final String PROMPT_VERSION = "plutchik-youtube-url-v2-timeline";
    private static final String GEMINI_API_KEY_HEADER = "x-goog-api-key";
    private static final Set<String> ALLOWED_HOSTS =
            Set.of("youtube.com", "www.youtube.com", "m.youtube.com", "youtu.be");

    /** Structured response. Enforce the 90-point cap locally: maxItems=90 caused a live API 400. */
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
                    "warnings", Map.of("type", "array", "items", Map.of("type", "string")),
                    "analysis", Map.of("type", "object", "properties", Map.of("summary", Map.of("type", "string")), "required", List.of("summary")),
                    "timeline", Map.of("type", "array", "items", Map.of("type", "object",
                            "properties", Map.of("startSeconds", Map.of("type", "number"), "endSeconds", Map.of("type", "number"), "scores", plutchikScoreSchema()),
                            "required", List.of("startSeconds", "endSeconds", "scores")))
            ),
            "required", List.of("scores", "dominantEmotion", "confidence", "evidence", "warnings", "analysis", "timeline"));

    private final RestClient restClient;
    private final ObjectMapper objectMapper;
    private final String apiKey;
    private final String model;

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
            @Value("${gemini.api-key:}") String apiKey,
            @Value("${gemini.model:gemini-3.8-flash}") String model) {
        this.objectMapper = Objects.requireNonNull(objectMapper, "objectMapper must not be null");
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.model = requireText(model, "gemini.model", null);
        this.restClient = restClientBuilder
                .baseUrl("https://generativelanguage.googleapis.com")
                .build();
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
        return analyse(candidateId, youtubeWatchUrl, 180);
    }

    public YoutubeVideoEmotionAnalysisResult analyse(UUID candidateId, String youtubeWatchUrl, long durationSeconds) {
        Objects.requireNonNull(candidateId, "candidateId must not be null");
        validateYoutubeUrl(youtubeWatchUrl);
        if (apiKey.isBlank()) throw new EmotionAnalysisException("Gemini video analysis is not configured.");

        try {
            List<Map<String, Object>> parts = List.of(
                    Map.of("text", prompt() + "\nVideo duration: " + durationSeconds + " seconds. Return at most 90 consecutive two-second intervals starting at zero and ending at this duration; omit uncertain intervals."),
                    Map.of("file_data", Map.of("file_uri", youtubeWatchUrl, "mime_type", "video/mp4")));

            Map<String, Object> requestBody = Map.of(
                    "contents", List.of(Map.of("role", "user", "parts", parts)),
                    "generationConfig", Map.of(
                            "maxOutputTokens", 16384,
                            "responseMimeType", "application/json",
                            "responseSchema", RESPONSE_SCHEMA));

            String rawResponse = restClient.post()
                    .uri("/v1beta/models/{model}:generateContent", model)
                    .header(GEMINI_API_KEY_HEADER, apiKey)
                    .body(requestBody)
                    .retrieve()
                    .body(String.class);


            GeminiGenerateContentResponse envelope =
                    objectMapper.readValue(rawResponse, GeminiGenerateContentResponse.class);
            String json = GeminiGenerateContentResponseParser.extractText(envelope);
            GeminiYoutubeEmotionResponse response =
                    objectMapper.readerFor(GeminiYoutubeEmotionResponse.class)
                            .with(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES).readValue(json);

            if (response.scores() == null) throw new EmotionAnalysisException("Gemini returned no emotion scores.");
            com.vibematch.service.support.EmotionBlend.named(response.scores());
            PlutchikScores scores = response.scores();

            String contentSummary = (response.analysis() != null)
                    ? response.analysis().summary()
                    : null;

            return new YoutubeVideoEmotionAnalysisResult(
                    candidateId,
                    envelope.modelVersion() == null ? model : envelope.modelVersion(),
                    PROMPT_VERSION,
                    scores,
                    response.dominantEmotion(),
                    EmotionScoreNormalizer.clamp01(response.confidence()),
                    response.evidence() == null ? List.of() : List.copyOf(response.evidence()),
                    response.warnings() == null ? List.of() : List.copyOf(response.warnings()),
                    contentSummary, parseTimeline(response.timeline()));
        } catch (EmotionAnalysisException ex) {
            throw ex;
        } catch (RestClientResponseException ex) {
            log.error("Gemini call failed for YouTube candidate {}: HTTP {}",
                    candidateId, ex.getStatusCode().value());
            throw new EmotionAnalysisException(
                    httpFailureMessage(ex.getStatusCode().value()),
                    ex);
        } catch (Exception ex) {
            log.error("Gemini call failed for YouTube candidate {}", candidateId, ex);
            throw new EmotionAnalysisException(
                    "Gemini failed to analyse YouTube candidate " + candidateId,
                    ex);
        }
    }

    private static String httpFailureMessage(int status) {
        return switch (status) {
            case 429 -> "Gemini's video-analysis quota is exhausted (HTTP 429). Try again later.";
            case 401, 403 -> "Gemini video analysis is not authorized. Check the server's Gemini API configuration.";
            case 404 -> "The configured Gemini model was not found. Check the server's Gemini model setting.";
            case 408, 504 -> "Gemini video analysis timed out. Try again later.";
            case 500, 502, 503 -> "Gemini video analysis is temporarily unavailable (HTTP " + status + "). Try again later.";
            default -> "Gemini could not process this video (HTTP " + status + ").";
        };
    }

    private List<com.vibematch.dto.gemini.GeminiTimelineInterval> parseTimeline(com.fasterxml.jackson.databind.JsonNode node) {
        if (node == null || !node.isArray() || node.size() > 90) return List.of();
        var intervals = new java.util.ArrayList<com.vibematch.dto.gemini.GeminiTimelineInterval>();
        for (var item : node) {
            try { intervals.add(objectMapper.readerFor(com.vibematch.dto.gemini.GeminiTimelineInterval.class).with(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES).readValue(item)); }
            catch (Exception invalidInterval) { log.warn("Discarded malformed optional timeline interval"); }
        }
        return intervals;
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
                - Include analysis.summary: a factual short description of communicated content and delivery, for text analysis.
                - Include timestamped timeline readings: all eight independent scores for each two-second interval.
                - Do not infer the creator's internal state. Do not fill unavailable intervals with whole-video averages.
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
