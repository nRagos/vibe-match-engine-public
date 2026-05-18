package com.vibematch.dto.gemini;

import java.util.List;

public record GeminiImageEmotionResponse(
        String imageId,
        PlutchikScores scores,
        String dominantEmotion,
        double confidence,
        List<String> evidence,
        List<String> qualityFlags,
        List<String> warnings
) {}
