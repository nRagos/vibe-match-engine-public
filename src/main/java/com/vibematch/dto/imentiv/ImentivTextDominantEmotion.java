package com.vibematch.dto.imentiv;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * The dominant emotion returned by Imentiv's Text Emotion API.
 *
 * @param emotion the name of the dominant emotion
 * @param score   the confidence score of the dominant emotion
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ImentivTextDominantEmotion(
        String emotion,
        double score
) {}
