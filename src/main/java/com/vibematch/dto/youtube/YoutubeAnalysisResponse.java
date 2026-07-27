package com.vibematch.dto.youtube;

import com.vibematch.dto.gemini.PlutchikScores;
import com.vibematch.model.enums.YoutubeAnalysisState;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record YoutubeAnalysisResponse(
        UUID candidateId,
        YoutubeAnalysisState state,
        String model,
        String promptVersion,
        PlutchikScores scores,
        double confidence,
        List<String> evidence,
        List<String> warnings,
        Instant analysedAt,
        UUID creatorId,
        int analysedContentCount,
        Map<String, Double> creatorEmotionalProfile
) {
}
