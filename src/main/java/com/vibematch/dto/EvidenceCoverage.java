package com.vibematch.dto;

import java.time.Instant;
import java.util.Map;

/**
 * Records factual coverage for the exact videos used in a creator-profile rebuild.
 * <p>
 * Source counts describe contributing videos, not a confidence rating. The latest
 * contributing analysis time is distinct from the score's calculation time. A null
 * coverage field on older records means provenance was not recorded.
 * </p>
 *
 * @author Gabriel Chetty
 */
public record EvidenceCoverage(int contributingVideoCount, Instant lastAnalysedAt,
        Map<String, Integer> sourceVideoCounts, String mappingVersion) {
    public EvidenceCoverage {
        sourceVideoCounts = Map.copyOf(sourceVideoCounts);
    }
}
