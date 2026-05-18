package com.vibematch.dto.gemini;

import java.util.List;
import java.util.UUID;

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
