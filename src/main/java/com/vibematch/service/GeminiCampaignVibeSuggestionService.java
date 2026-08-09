package com.vibematch.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.vibematch.dto.VibeSuggestionDTO;
import com.vibematch.dto.gemini.GeminiGenerateContentResponse;
import com.vibematch.dto.gemini.GeminiVibeSuggestionResponse;
import com.vibematch.service.exception.EmotionAnalysisException;
import com.vibematch.service.parser.GeminiGenerateContentResponseParser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Turns a plain-language campaign brief into starting positions for the twelve
 * vibe
 * sliders, so a brand manager doesn't have to reason about every axis from
 * scratch.
 * <p>
 * Deliberately advisory: the result seeds the sliders and the manager edits
 * from there.
 * Unlike the analysis services, a missing API key is <em>not</em> a startup
 * failure —
 * the campaign builder must keep working by hand when suggestions are
 * unavailable.
 * </p>
 */
@Service
public class GeminiCampaignVibeSuggestionService {

    private static final Logger log = LoggerFactory.getLogger(GeminiCampaignVibeSuggestionService.class);

    public static final String PROMPT_VERSION = "campaign-vibe-suggest-v2";
    private static final String GEMINI_API_KEY_HEADER = "x-goog-api-key";
    private static final int MAX_BRIEF_LENGTH = 1000;

    /** Fallback when Gemini rejects a brief but doesn't say why. */
    private static final String DEFAULT_REJECTION_REASON =
            "That brief doesn't describe a mood we can read. Try saying how the campaign should feel.";

    private static final List<String> AXES = List.of(
            "excitement", "serenity", "empowerment", "playfulness",
            "warmth", "joy", "anger", "sadness",
            "intensity", "edginess", "inspiration", "seriousness");

    private static final Map<String, Object> RESPONSE_SCHEMA = Map.of(
            "type", "object",
            "properties", Map.of(
                    "weights", vibeWeightSchema(),
                    "summary", Map.of("type", "string"),
                    "usable", Map.of("type", "boolean"),
                    "rejectionReason", Map.of("type", "string")),
            "required", List.of("weights", "summary", "usable", "rejectionReason"));

    private final RestClient restClient;
    private final ObjectMapper objectMapper;
    private final String apiKey;
    private final String model;

    public GeminiCampaignVibeSuggestionService(
            RestClient.Builder restClientBuilder,
            ObjectMapper objectMapper,
            @Value("${gemini.api-key:}") String apiKey,
            @Value("${gemini.model:gemini-3.5-flash}") String model) {
        this.objectMapper = Objects.requireNonNull(objectMapper, "objectMapper must not be null");
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.model = StringUtils.hasText(model) ? model.trim() : "gemini-3.5-flash";
        this.restClient = restClientBuilder
                .baseUrl("https://generativelanguage.googleapis.com")
                .build();
    }

    /**
     * Whether a key is present — lets the controller answer 503 instead of blowing
     * up.
     */
    public boolean isConfigured() {
        return StringUtils.hasText(apiKey);
    }

    /**
     * Reads the brief and proposes a weight for every vibe axis.
     *
     * @param description the manager's plain-language brief, e.g. "beach" or a
     *                    paragraph
     * @return suggested slider positions plus a one-line read of the mood, or a
     *         rejection with {@code usable = false} when the brief describes no mood
     * @throws IllegalArgumentException if the brief is blank
     * @throws IllegalStateException    if no Gemini key is configured
     * @throws EmotionAnalysisException if Gemini fails or returns an unusable
     *                                  payload
     */
    public VibeSuggestionDTO suggest(String description) {
        if (!StringUtils.hasText(description)) {
            throw new IllegalArgumentException("Campaign description must not be blank.");
        }
        if (!isConfigured()) {
            throw new IllegalStateException("gemini.api-key must be configured through GEMINI_API_KEY");
        }

        String brief = description.trim();
        if (brief.length() > MAX_BRIEF_LENGTH) {
            brief = brief.substring(0, MAX_BRIEF_LENGTH);
        }

        try { // deliberately broad catch: any failure is advisory only, so the manager can
              // set the sliders manually
            Map<String, Object> requestBody = Map.of(
                    "contents", List.of(Map.of("parts", List.of(
                            Map.of("text", prompt()),
                            Map.of("text", "Campaign brief:\n" + brief)))),
                    "generationConfig", Map.of(
                            "temperature", 0.2,
                            "responseMimeType", "application/json",
                            "responseSchema", RESPONSE_SCHEMA));

            String rawResponse = restClient.post()
                    .uri("/v1beta/models/{model}:generateContent", model)
                    .header(GEMINI_API_KEY_HEADER, apiKey)
                    .body(requestBody)
                    .retrieve()
                    .body(String.class);

            GeminiGenerateContentResponse envelope = objectMapper.readValue(rawResponse,
                    GeminiGenerateContentResponse.class);
            String json = GeminiGenerateContentResponseParser.extractText(envelope);
            GeminiVibeSuggestionResponse response = objectMapper.readValue(json, GeminiVibeSuggestionResponse.class);

            // the brief said nothing about how anything should feel, so hand back the
            // reason instead of weights - guessing here would silently invent a campaign
            if (!response.isUsable()) {
                return VibeSuggestionDTO.builder()
                        .usable(false)
                        .rejectionReason(StringUtils.hasText(response.rejectionReason())
                                ? response.rejectionReason()
                                : DEFAULT_REJECTION_REASON)
                        .build();
            }

            if (response.weights() == null) {
                throw new EmotionAnalysisException("Gemini returned no vibe weights for the campaign brief.");
            }

            return VibeSuggestionDTO.builder()
                    .usable(true)
                    .emotionalProfile(response.weights().toEmotionalProfile())
                    .summary(response.summary() == null ? "" : response.summary())
                    .build();
        } catch (EmotionAnalysisException | IllegalArgumentException | IllegalStateException ex) {
            throw ex;
        } catch (RestClientResponseException ex) {
            log.error("Gemini call failed for campaign vibe suggestion: HTTP {} - {}",
                    ex.getStatusCode().value(), ex.getResponseBodyAsString(), ex);
            throw new EmotionAnalysisException(
                    "Gemini failed to suggest vibe weights for the campaign brief.", ex);
        } catch (Exception ex) {
            log.error("Gemini call failed for campaign vibe suggestion", ex);
            throw new EmotionAnalysisException(
                    "Gemini failed to suggest vibe weights for the campaign brief.", ex);
        }
    }

    // The prompt is deliberately long and detailed, so Gemini has enough context to
    // propose a full twelve-axis profile. The schema is also supplied so the model
    // knows exactly what to return.
    private String prompt() {
        return """
                You are helping a brand manager set up a VibeMatch campaign.

                Read the campaign brief and estimate how strongly the finished campaign
                should FEEL on each of the twelve vibe axes below. These weights tell the
                match engine what emotional tone to look for in creators.

                The axes:
                - excitement  — energy, hype, adrenaline
                - serenity    — calm, stillness, ease
                - empowerment — confidence, strength, self-belief
                - playfulness — fun, humour, lightheartedness
                - warmth      — affection, comfort, belonging
                - joy         — happiness, delight, celebration
                - anger       — frustration, protest, defiance
                - sadness     — melancholy, longing, grief
                - intensity   — drama, force, high stakes
                - edginess    — boldness, rebellion, counterculture
                - inspiration — aspiration, motivation, awe
                - seriousness — gravity, focus, professionalism

                FIRST, decide whether the brief can be read as a mood at all.

                Set usable = false, leave rejectionReason as a short sentence addressed to
                the manager, and set every weight to 0 when the brief is:
                - keyboard mash or nonsense words ("aksdj aksdjasd jasdkj lkj fhfu")
                - only numbers, symbols, or punctuation ("12345", "!!!!")
                - a single meaningless fragment with no subject ("asdf", "test", "aaa")
                - real words that describe nothing about feeling, subject or audience
                  ("the the the", a bare URL, a copy-pasted id)

                Do NOT reject a brief just because it is short or plain. "beach",
                "gym ad", "kids cereal" and "funeral home" are all perfectly usable —
                infer the obvious mood. Only reject when there is genuinely nothing to read.
                When rejecting, say what would help, e.g. "Try describing how the campaign
                should feel — energetic, calm, funny?"

                OTHERWISE set usable = true, leave rejectionReason as an empty string, and
                fill in the weights using the rules below.

                Rules:
                - Each weight is a whole number from 0 (absent) to 100 (defines the campaign).
                - Weights are independent intensities and do NOT need to sum to 100.
                - Give at least five axes a weight above 0, and make the strongest axis at
                  least 25 points higher than the weakest non-zero axis. A flat profile is
                  useless to the match engine.
                - Keep anger and sadness low unless the brief clearly calls for them.
                - A one-word brief such as "beach" is still valid: infer the obvious mood.
                - summary: one sentence, at most 15 words, naming the mood you read —
                  for example "Sunlit and easygoing, with a playful social edge."
                - Return JSON only and follow the supplied response schema.
                """;
    }

    /**
     * Builds the twelve-axis schema. Uses a LinkedHashMap rather than Map.of
     * because
     * Map.of tops out at ten key/value pairs and there are twelve axes.
     */
    private static Map<String, Object> vibeWeightSchema() {
        Map<String, Object> value = Map.of("type", "integer", "minimum", 0, "maximum", 100);
        Map<String, Object> properties = new LinkedHashMap<>();
        AXES.forEach(axis -> properties.put(axis, value));
        return Map.of(
                "type", "object",
                "properties", properties,
                "required", AXES);
    }
}