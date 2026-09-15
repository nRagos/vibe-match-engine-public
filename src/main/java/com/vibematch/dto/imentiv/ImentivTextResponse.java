package com.vibematch.dto.imentiv;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Top-level response returned by Imentiv's Text Emotion API.
 *
 * @param textId   Imentiv-assigned text analysis identifier ({@code id} in the API response)
 * @param status   analysis lifecycle state, e.g. {@code "completed"}, {@code "failed"}
 * @param textEmotions emotion scores for the submitted text, present once {@code status} is {@code "completed"}
 * @param wordCount number of words detected in the submitted text
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ImentivTextResponse(
        @JsonProperty("id") String textId,
        String status,
        @JsonProperty("text_emotions") ImentivTextEmotions textEmotions,
        @JsonProperty("word_count") Integer wordCount
) {}
