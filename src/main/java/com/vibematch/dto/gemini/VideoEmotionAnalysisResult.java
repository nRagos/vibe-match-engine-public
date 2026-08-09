package com.vibematch.dto.gemini;

import java.util.List;
import java.util.UUID;

/**
 * Gemini visual-analysis result for a sampled video.
 * <p>
 * Stores frame-level scores, the confidence-weighted aggregate score, and warning
 * messages produced while analysing the frame batch.
 * </p>
 *
 * @param contentId identifier of the analysed content
 * @param model Gemini model used for analysis
 * @param promptVersion prompt contract version used for reproducibility
 * @param frames frame-level Plutchik scores
 * @param aggregateScores aggregate Plutchik scores for the full video sample
 * @param warnings non-fatal provider or quality warnings
 * @author Gabriel Chetty
 * @version 2.0
 * @since 2026-08-09
 */
public record VideoEmotionAnalysisResult(
        UUID contentId,
        String model,
        String promptVersion,
        List<FrameEmotionScore> frames,
        PlutchikScores aggregateScores,
        List<String> warnings
) {}
