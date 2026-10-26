package com.vibematch.dto;

import java.time.Instant;
import java.util.Map;

/**
 * Freezes the emotion inputs and evidence used for one saved match score.
 * <p>
 * Both strength maps use the display scale of 0-100 without rounding away decimals.
 * Profile version, profile time, evidence, and score time remain together so a later
 * creator refresh cannot silently rewrite the explanation for an earlier score.
 * </p>
 *
 * @author Gabriel Chetty
 */
public record MatchExplanation(Map<String, Double> campaignStrengths, Map<String, Double> creatorStrengths,
        String emotionalModel, Instant creatorProfileUpdatedAt, EvidenceCoverage evidenceCoverage,
        Instant calculatedAt) {
    public MatchExplanation {
        campaignStrengths = Map.copyOf(campaignStrengths);
        creatorStrengths = Map.copyOf(creatorStrengths);
    }
}
