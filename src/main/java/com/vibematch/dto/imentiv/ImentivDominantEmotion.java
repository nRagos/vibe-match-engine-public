package com.vibematch.dto.imentiv;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * The single strongest emotion for one {@link ImentivAudioSegment}, as a label/score pair.
 *
 * @param score confidence or intensity of the dominant emotion, typically 0.0 to 1.0
 * @param label name of the dominant emotion, e.g. {@code "neutral"}, {@code "happy"}
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ImentivDominantEmotion(
        double score,
        String label
) {
}
