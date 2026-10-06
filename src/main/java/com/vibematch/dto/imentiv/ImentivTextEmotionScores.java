package com.vibematch.dto.imentiv;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * The 28 text emotions Imentiv returns per sentence.
 * All fields are primitives ({@code double}), defaulting to 0.0 if absent.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ImentivTextEmotionScores(
        double admiration,
        double amusement,
        double anger,
        double annoyance,
        double approval,
        double caring,
        double confusion,
        double curiosity,
        double desire,
        double disappointment,
        double disapproval,
        double disgust,
        double embarrassment,
        double excitement,
        double fear,
        double gratitude,
        double grief,
        double joy,
        double love,
        double nervousness,
        double optimism,
        double pride,
        double realization,
        double relief,
        double remorse,
        double sadness,
        double surprise,
        double neutral
) {}
