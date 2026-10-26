package com.vibematch.dto.youtube;

import java.util.*;

/**
 * Stores one bounded video reading with provenance needed to replay its source blend.
 * <p>
 * Source availability, mapping version, and effective per-emotion weights travel
 * with the aggregate scores. This distinguishes an unavailable source from a real
 * zero reading and lets profile rebuilding use the same inputs as persistence.
 * </p>
 *
 * @author Gabriel Chetty
 */
public record EmotionAnalysisSnapshot(String mappingVersion, Map<String, Source> sources,
        Map<String, Double> contentScores, Map<String, Map<String, Double>> effectiveWeights) {
    public record Source(String status, Map<String, Double> scores, String providerId, String inputKind,
            List<Map<String, Double>> nativeObservations) {}
    public Map<String, Map<String, Double>> providerScores() {
        Map<String, Map<String, Double>> result = new LinkedHashMap<>();
        sources.forEach((key, source) -> result.put(key, source.scores()));
        return result;
    }
    public Map<String, String> sourceStatuses() {
        Map<String, String> result = new LinkedHashMap<>();
        sources.forEach((key, source) -> result.put(key, source.status()));
        return result;
    }
    public EmotionAnalysisSnapshot withoutNativeObservations() {
        Map<String, Source> compact = new LinkedHashMap<>();
        sources.forEach((key, s) -> compact.put(key, new Source(s.status(), s.scores(), s.providerId(), s.inputKind(), List.of())));
        return new EmotionAnalysisSnapshot(mappingVersion, compact, contentScores, effectiveWeights);
    }
}
