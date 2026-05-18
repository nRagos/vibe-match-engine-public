package com.vibematch.dto.gemini;

import com.vibematch.service.support.EmotionScoreNormalizer;

/**
 * Score vector for Plutchik's eight primary emotions.
 * <p>
 * Scores are independent intensities on a 0.0 to 1.0 scale; they are not required
 * to sum to 1.0 because a single piece of content can express multiple emotional
 * tones at once.
 * </p>
 */
public record PlutchikScores(
        double joy,
        double trust,
        double fear,
        double surprise,
        double sadness,
        double disgust,
        double anger,
        double anticipation
) {
    /**
     * Returns a copy with each emotion score clamped to the inclusive range 0.0 to 1.0.
     */
    public PlutchikScores clamp() {
        return new PlutchikScores(
                EmotionScoreNormalizer.clamp01(joy),
                EmotionScoreNormalizer.clamp01(trust),
                EmotionScoreNormalizer.clamp01(fear),
                EmotionScoreNormalizer.clamp01(surprise),
                EmotionScoreNormalizer.clamp01(sadness),
                EmotionScoreNormalizer.clamp01(disgust),
                EmotionScoreNormalizer.clamp01(anger),
                EmotionScoreNormalizer.clamp01(anticipation)
        );
    }
}
