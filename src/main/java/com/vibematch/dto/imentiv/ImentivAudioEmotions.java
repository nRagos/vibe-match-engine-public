package com.vibematch.dto.imentiv;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Imentiv's nine audio emotion scores, each an independent 0.0 to 1.0 intensity.
 * <p>
 * Field names match Imentiv's real API response verbatim ({@code happy}, {@code sad},
 * {@code angry}, not the originally assumed {@code happiness}/{@code sadness}/{@code anger}).
 * There is no {@code boredom} field; instead Imentiv reports {@code other} and
 * {@code unknown} buckets for emotional content that doesn't fit its named categories.
 * </p>
 *
 * @param happy happiness intensity
 * @param sad sadness intensity
 * @param angry anger intensity
 * @param surprise surprise intensity
 * @param fear fear intensity
 * @param disgust disgust intensity
 * @param neutral neutral intensity
 * @param other intensity attributed to an emotion outside Imentiv's named categories
 * @param unknown intensity Imentiv could not confidently attribute to any category
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ImentivAudioEmotions(
        double happy,
        double sad,
        double angry,
        double surprise,
        double fear,
        double disgust,
        double neutral,
        double other,
        double unknown
) {
}
