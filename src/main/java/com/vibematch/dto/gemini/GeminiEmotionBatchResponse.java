package com.vibematch.dto.gemini;

import java.util.List;

public record GeminiEmotionBatchResponse(
        List<FrameEmotionScore> frames,
        PlutchikScores aggregateScores,
        List<String> warnings
) {}
