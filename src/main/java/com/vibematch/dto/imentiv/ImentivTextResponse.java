package com.vibematch.dto.imentiv;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * Top-level response returned by Imentiv's Text Emotion API.
 *
 * @param textId       Imentiv-assigned text analysis identifier ({@code id} in the API response)
 * @param status       analysis lifecycle state, e.g. {@code "completed"}, {@code "failed"}
 * @param segments     per-sentence emotions, which is where the live API returns them
 *                     once {@code status} is {@code "completed"}
 * @param textEmotions older wrapper containing per-sentence emotions and the dominant emotion;
 *                     kept as a fallback for responses that still use it
 * @param wordCount    number of words detected in the submitted text
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ImentivTextResponse(
        @JsonProperty("id") String textId,
        String status,
        List<ImentivSentenceEmotion> segments,
        @JsonProperty("text_emotions") ImentivTextEmotionsWrapper textEmotions,
        @JsonProperty("word_count") Integer wordCount
) {

    /**
     * Returns the per-sentence emotions from whichever field the response used.
     *
     * @return {@code segments} when present, otherwise {@code text_emotions.sentence_emotions},
     *         or an empty list when neither is present
     */
    public List<ImentivSentenceEmotion> sentenceEmotions() {
        if (segments != null && !segments.isEmpty()) {
            return segments;
        }
        if (textEmotions != null && textEmotions.sentenceEmotions() != null) {
            return textEmotions.sentenceEmotions();
        }
        return List.of();
    }
}
