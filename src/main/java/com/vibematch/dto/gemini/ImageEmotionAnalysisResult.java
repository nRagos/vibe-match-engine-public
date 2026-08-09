package com.vibematch.dto.gemini;

import java.util.List;
import java.util.UUID;

/**
 * Gemini visual-analysis result for one image upload.
 *
 * @param contentId identifier of the analysed content
 * @param imageId image identifier returned by Gemini or inferred from the filename
 * @param model Gemini model used for analysis
 * @param promptVersion prompt contract version used for reproducibility
 * @param scores Plutchik scores for the image
 * @param dominantEmotion highest-level emotion label returned by Gemini
 * @param confidence confidence value clamped to the range 0.0 to 1.0
 * @param evidence short evidence notes supporting the score
 * @param qualityFlags non-fatal quality observations such as blur or low confidence
 * @param warnings non-fatal provider warnings
 * @author Gabriel Chetty
 * @version 2.0
 * @since 2026-08-09
 */
public record ImageEmotionAnalysisResult(
        UUID contentId,
        String imageId,
        String model,
        String promptVersion,
        PlutchikScores scores,
        String dominantEmotion,
        double confidence,
        List<String> evidence,
        List<String> qualityFlags,
        List<String> warnings
) {}
