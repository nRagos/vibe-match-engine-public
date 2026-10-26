package com.vibematch.dto.imentiv;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Top-level response returned by Imentiv's Text Emotion API.
 *
 * @param textId       Imentiv-assigned text analysis identifier ({@code id} in the API response)
 * @param status       analysis lifecycle state, e.g. {@code "completed"}, {@code "failed"}
 * @param textEmotions wrapper containing per-sentence emotions and the dominant emotion,
 *                     present once {@code status} is {@code "completed"}
 * @param wordCount    number of words detected in the submitted text
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ImentivTextResponse(
        @JsonProperty("id") String textId,
        String status,
        @JsonProperty("text_emotions") ImentivTextEmotionsWrapper textEmotions,
        @JsonProperty("word_count") Integer wordCount,
        @com.fasterxml.jackson.annotation.JsonAlias("sentence_emotions") java.util.List<ImentivSentenceEmotion> segments
) {
    public ImentivTextResponse {
        if (segments != null && !segments.isEmpty()) textEmotions = new ImentivTextEmotionsWrapper(segments, null);
    }
    public ImentivTextResponse(String textId, String status, ImentivTextEmotionsWrapper emotions, Integer wordCount) {
        this(textId, status, emotions, wordCount, null);
    }

    /** Live segments take precedence; older wrapped responses remain supported. */
    public java.util.List<ImentivSentenceEmotion> sentenceEmotions() {
        if (segments != null && !segments.isEmpty()) return segments;
        return textEmotions != null && textEmotions.sentenceEmotions() != null
                ? textEmotions.sentenceEmotions() : java.util.List.of();
    }
}
