package com.vibematch.Services.dto;

import com.vibematch.Services.support.EmotionScoreNormalizer;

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
