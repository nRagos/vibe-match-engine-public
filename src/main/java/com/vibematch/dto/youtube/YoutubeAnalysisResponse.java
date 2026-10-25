package com.vibematch.dto.youtube;

import com.vibematch.dto.gemini.PlutchikScores;
import com.vibematch.model.enums.YoutubeAnalysisState;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Completed YouTube candidate analysis returned to creator-analysis clients.
 *
 * @param candidateId analysed Shorts candidate identifier
 * @param state persisted analysis state
 * @param model Gemini model used for the analysis
 * @param promptVersion version of the constrained analysis prompt
 * @param scores eight Plutchik scores for this content item
 * @param confidence provider confidence in the content analysis
 * @param evidence observable cues supporting the scores
 * @param warnings quality or interpretation cautions
 * @param analysedAt completion timestamp
 * @param creatorId owning creator identifier
 * @param analysedContentCount number of items represented in the creator profile
 * @param creatorEmotionalProfile current weighted profile keyed by lower-case emotion
 * @author Gabriel Chetty
 * @version 2.0
 * @since 2026-08-09
 */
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
        Map<String, Double> creatorEmotionalProfile,
        Map<String, Map<String, Double>> providerScores,
        Map<String, Double> contentScores,
        Map<String, String> sourceStatuses,
        Map<String, Map<String, Double>> effectiveWeights,
        String mappingVersion,
        long awaitingRefreshCount
) {
    public YoutubeAnalysisResponse(UUID candidateId, YoutubeAnalysisState state, String model, String promptVersion,
            PlutchikScores scores, double confidence, List<String> evidence, List<String> warnings, Instant analysedAt,
            UUID creatorId, int analysedContentCount, Map<String, Double> creatorEmotionalProfile) {
        this(candidateId, state, model, promptVersion, scores, confidence, evidence, warnings, analysedAt,
                creatorId, analysedContentCount, creatorEmotionalProfile, Map.of(), Map.of(), Map.of(), Map.of(), null, 0);
    }
}
