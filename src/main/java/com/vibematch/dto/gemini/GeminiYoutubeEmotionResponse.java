package com.vibematch.dto.gemini;

import java.util.List;

public record GeminiYoutubeEmotionResponse(
        PlutchikScores scores,
        String dominantEmotion,
        double confidence,
        List<String> evidence,
        List<String> warnings
) {
}
