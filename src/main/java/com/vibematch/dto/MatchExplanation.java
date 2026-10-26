package com.vibematch.dto;

import java.time.Instant;
import java.util.Map;

/** Immutable scoring inputs in display units (0–100), saved with the score. */
public record MatchExplanation(Map<String, Double> campaignStrengths, Map<String, Double> creatorStrengths,
        String emotionalModel, Instant creatorProfileUpdatedAt, EvidenceCoverage evidenceCoverage,
        Instant calculatedAt) {
    public MatchExplanation {
        campaignStrengths = Map.copyOf(campaignStrengths);
        creatorStrengths = Map.copyOf(creatorStrengths);
    }
}
