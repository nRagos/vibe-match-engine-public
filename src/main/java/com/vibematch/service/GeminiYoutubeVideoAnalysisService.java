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

import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

@Service
public class GeminiYoutubeVideoAnalysisService {

    private static final Logger log = LoggerFactory.getLogger(GeminiYoutubeVideoAnalysisService.class);

    public static final String PROMPT_VERSION = "plutchik-youtube-url-v1";
    private static final String GEMINI_API_KEY_HEADER = "x-goog-api-key";
    private static final Set<String> ALLOWED_HOSTS =
            Set.of("youtube.com", "www.youtube.com", "m.youtube.com", "youtu.be");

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

    public GeminiYoutubeVideoAnalysisService(
            RestClient.Builder restClientBuilder,
            ObjectMapper objectMapper,
            @Value("${gemini.api-key:}") String apiKey,
            @Value("${gemini.model:gemini-3.5-flash}") String model) {
        this.objectMapper = Objects.requireNonNull(objectMapper, "objectMapper must not be null");
        this.apiKey = requireText(apiKey, "gemini.api-key", "GEMINI_API_KEY");
        this.model = requireText(model, "gemini.model", null);
        this.restClient = restClientBuilder
                .baseUrl("https://generativelanguage.googleapis.com")
                .build();
    }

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
                    objectMapper.readValue(json, GeminiYoutubeEmotionResponse.class);

            PlutchikScores scores = response.scores() == null
                    ? new PlutchikScores(0, 0, 0, 0, 0, 0, 0, 0)
                    : response.scores().clamp();

            return new YoutubeVideoEmotionAnalysisResult(
                    candidateId,
                    model,
                    PROMPT_VERSION,
                    scores,
                    response.dominantEmotion(),
                    EmotionScoreNormalizer.clamp01(response.confidence()),
                    response.evidence() == null ? List.of() : List.copyOf(response.evidence()),
                    response.warnings() == null ? List.of() : List.copyOf(response.warnings()));
        } catch (EmotionAnalysisException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("Gemini call failed for YouTube candidate {}", candidateId, ex);
            throw new EmotionAnalysisException(
                    "Gemini failed to analyse YouTube candidate " + candidateId,
                    ex);
        }
    }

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
