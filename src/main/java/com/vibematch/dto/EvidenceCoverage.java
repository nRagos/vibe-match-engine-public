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
        Map<String, Integer> sourceVideoCounts, String mappingVersion,
        Map<String, java.util.List<String>> sourceInputKinds) {
    public EvidenceCoverage(int count, Instant time, Map<String, Integer> sources, String version) {
        this(count, time, sources, version, Map.of());
    }
    public EvidenceCoverage {
        sourceVideoCounts = Map.copyOf(sourceVideoCounts);
        sourceInputKinds = sourceInputKinds == null ? Map.of() : Map.copyOf(sourceInputKinds);
    }
}
