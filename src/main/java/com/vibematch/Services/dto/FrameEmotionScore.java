package com.vibematch.Services.dto;

import java.util.List;

public record FrameEmotionScore(
        String frameId,
        Integer frameIndex,
        Long timestampMs,
        PlutchikScores scores,
        String dominantEmotion,
        double confidence,
        List<String> evidence,
        List<String> qualityFlags
) {}