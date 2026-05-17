package com.vibematch.Services.dto;

import java.util.List;
import java.util.UUID;

public record VideoEmotionAnalysisResult(
        UUID contentId,
        String model,
        String promptVersion,
        List<FrameEmotionScore> frames,
        PlutchikScores aggregateScores,
        List<String> warnings
) {}