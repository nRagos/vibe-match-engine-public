package com.vibematch.dto;

import java.util.LinkedHashMap;
import java.util.Map;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * One column of the creator emotion heatmap.
 * <p>
 * Each segment corresponds to an {@code EmotionalArcSegment} of the creator's
 * emotional arc — i.e. one slice of their analysed content journey. The
 * {@code emotions} map carries the eight emotion axes (0–100) for that slice,
 * in the same key order the React UI renders them.
 * </p>
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EmotionHeatmapSegmentDTO {

    /** Normalised start of the segment within the journey (0.0–1.0). */
    private double startPosition;

    /** Normalised end of the segment within the journey (0.0–1.0). */
    private double endPosition;

    /** Optional start timestamp in seconds (video-derived segments only). */
    private Integer startSecond;

    /** Optional end timestamp in seconds (video-derived segments only). */
    private Integer endSecond;

    /** The segment's eight emotion values on the UI's 0–100 scale. */
    @Builder.Default
    private Map<String, Double> emotions = new LinkedHashMap<>();
}
