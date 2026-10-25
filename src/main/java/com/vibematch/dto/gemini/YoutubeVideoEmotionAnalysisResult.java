package com.vibematch.dto.gemini;

import org.springframework.lang.Nullable;

import java.util.List;
import java.util.UUID;

/**
 * Sanitised Gemini emotion-analysis result for one public YouTube video.
 * <p>
 * Provider output is paired with the candidate identifier, model, and prompt
 * version so the stored result remains attributable and reproducible.
 * </p>
 *
 * @param contentId identifier of the analysed YouTube candidate
 * @param model Gemini model used for analysis
 * @param promptVersion prompt contract version used for reproducibility
 * @param aggregateScores Plutchik scores for the complete video
 * @param dominantEmotion strongest emotion label returned by Gemini
 * @param confidence confidence value clamped to the range 0.0 to 1.0
 * @param evidence short observations supporting the scores
 * @param warnings non-fatal provider, availability, or quality warnings
 * @param contentSummary Gemini's textual summary of the video content, or {@code null}
 * @author Gabriel Chetty
 * @version 2.0
 * @since 2026-08-09
 */
public record YoutubeVideoEmotionAnalysisResult(
        UUID contentId,
        String model,
        String promptVersion,
        PlutchikScores aggregateScores,
        String dominantEmotion,
        double confidence,
        List<String> evidence,
        List<String> warnings,
        @Nullable String contentSummary,
        List<GeminiTimelineInterval> timeline
) {
    public YoutubeVideoEmotionAnalysisResult(UUID contentId, String model, String promptVersion,
            PlutchikScores aggregateScores, String dominantEmotion, double confidence,
            List<String> evidence, List<String> warnings, String contentSummary) {
        this(contentId, model, promptVersion, aggregateScores, dominantEmotion, confidence, evidence, warnings, contentSummary, List.of());
    }
}
