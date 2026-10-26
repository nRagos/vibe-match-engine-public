package com.vibematch.dto;

import java.time.Instant;
import java.util.Map;

/** Facts about the exact video history used to build a creator profile. */
public record EvidenceCoverage(int contributingVideoCount, Instant lastAnalysedAt,
        Map<String, Integer> sourceVideoCounts, String mappingVersion) {
    public EvidenceCoverage {
        sourceVideoCounts = Map.copyOf(sourceVideoCounts);
    }
}
