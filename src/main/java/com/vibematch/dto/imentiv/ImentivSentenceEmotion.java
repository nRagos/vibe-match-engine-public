package com.vibematch.dto.imentiv;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * One entry in the {@code segments} (or older {@code sentence_emotions}) array
 * returned by Imentiv's Text Emotion API.
 *
 * @param sentence the sentence text
 * @param emotions the 28 emotion scores for this sentence
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ImentivSentenceEmotion(
        String sentence,
        ImentivTextEmotionScores emotions
) {}
