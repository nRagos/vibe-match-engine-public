package com.vibematch.dto.imentiv;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * The wrapper object that sits under {@code "text_emotions"} in Imentiv's
 * Text Emotion API response.
 *
 * @param sentenceEmotions per-sentence emotion breakdowns
 * @param dominantEmotion  the single highest-scoring emotion across the full text
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ImentivTextEmotionsWrapper(
        @JsonProperty("sentence_emotions") List<ImentivSentenceEmotion> sentenceEmotions,
        @JsonProperty("dominant_emotion") ImentivTextDominantEmotion dominantEmotion
) {}
