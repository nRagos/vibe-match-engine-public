package com.vibematch.dto.imentiv;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * The 28 emotion scores returned by Imentiv's Text Emotion API.
 * <p>
 * These field names are provisional and must be verified against a real API
 * response before the service is considered production-ready. Add
 * {@link com.fasterxml.jackson.annotation.JsonProperty} annotations if the
 * API uses different casing.
 * </p>
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ImentivTextEmotions(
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
