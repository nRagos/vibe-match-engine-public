package com.vibematch.dto.gemini;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.springframework.lang.Nullable;

import java.util.List;

/**
 * Raw structured emotion payload returned by Gemini for a public YouTube video.
 *
 * @param scores provider-supplied Plutchik emotion scores
 * @param dominantEmotion strongest emotion label returned by Gemini
 * @param confidence provider confidence in the analysis
 * @param evidence short observations supporting the scores
 * @param warnings non-fatal availability, ambiguity, or quality warnings
 * @param analysis optional analysis block containing a textual summary of the video
 * @author Gabriel Chetty
 * @version 2.0
 * @since 2026-08-09
 */
public record GeminiYoutubeEmotionResponse(
        PlutchikScores scores,
        String dominantEmotion,
        double confidence,
        List<String> evidence,
        List<String> warnings,
        @Nullable Analysis analysis,
        com.fasterxml.jackson.databind.JsonNode timeline
) {
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Analysis(@Nullable String summary) {}
}
