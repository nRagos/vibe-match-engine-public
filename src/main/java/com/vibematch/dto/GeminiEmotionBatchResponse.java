package com.vibematch.dto;

import java.util.List;

public record GeminiEmotionBatchResponse(
        List<FrameEmotionScore> frames,
        PlutchikScores aggregateScores,
        List<String> warnings
) {}