package com.vibematch.dto;

import com.vibematch.dto.imentiv.ImentivAudioSegment;
import java.util.List;
import java.util.Map;

/** Private provider boundary: native scores never enter public analysis responses. */
public record ProviderEmotionResult(ContentEmotionOutput output, String providerId,
        List<Map<String, Double>> nativeObservations, List<ImentivAudioSegment> audioSegments, String status) {
    public ProviderEmotionResult(ContentEmotionOutput output, String providerId, List<Map<String, Double>> nativeObservations, List<ImentivAudioSegment> segments) {
        this(output, providerId, nativeObservations, segments, "READY");
    }
    public static ProviderEmotionResult unavailable(String status) { return new ProviderEmotionResult(null, null, List.of(), List.of(), status); }
}
