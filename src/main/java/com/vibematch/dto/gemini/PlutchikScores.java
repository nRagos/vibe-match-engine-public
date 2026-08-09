package com.vibematch.dto.gemini;

import com.vibematch.service.support.EmotionScoreNormalizer;

/**
 * Score vector for Plutchik's eight primary emotions.
 * <p>
 * Scores are independent intensities on a 0.0 to 1.0 scale; they are not required
 * to sum to 1.0 because a single piece of content can express multiple emotional
 * tones at once.
 * </p>
 *
 * @param joy positive, uplifting, or playful intensity
 * @param trust sincere, safe, or reliable intensity
 * @param fear anxious, threatened, or risk-aware intensity
 * @param surprise startled, unexpected, or attention-shifting intensity
 * @param sadness loss, disappointment, or serious low-energy intensity
 * @param disgust rejection, distaste, or aversive intensity
 * @param anger frustration, aggression, or conflict intensity
 * @param anticipation expectation, build-up, or suspense intensity
 * @author Gabriel Chetty
 * @version 2.0
 * @since 2026-08-09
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
     *
     * @return bounded copy of this score vector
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
