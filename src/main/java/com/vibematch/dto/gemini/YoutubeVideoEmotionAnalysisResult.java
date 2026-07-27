package com.vibematch.dto.gemini;

import java.util.List;
import java.util.UUID;

public record YoutubeVideoEmotionAnalysisResult(
        UUID contentId,
        String model,
        String promptVersion,
        PlutchikScores aggregateScores,
        String dominantEmotion,
        double confidence,
        List<String> evidence,
        List<String> warnings
) {
}
