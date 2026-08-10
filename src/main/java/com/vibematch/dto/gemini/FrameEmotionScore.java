package com.vibematch.dto.gemini;

import java.util.List;

/**
 * Emotion score for one sampled video frame.
 *
 * @param frameId stable identifier for the sampled frame
 * @param frameIndex frame index from the original video timeline
 * @param timestampMs approximate timestamp in milliseconds
 * @param scores Plutchik emotion scores for this frame
 * @param dominantEmotion strongest emotion label returned by Gemini
 * @param confidence confidence value clamped to the range 0.0 to 1.0
 * @param evidence short notes supporting the score
 * @param qualityFlags non-fatal frame quality observations
 * @author Gabriel Chetty
 * @version 2.0
 * @since 2026-08-09
 */
public record FrameEmotionScore(
        String frameId,
        Integer frameIndex,
        Long timestampMs,
        PlutchikScores scores,
        String dominantEmotion,
        double confidence,
        List<String> evidence,
        List<String> qualityFlags
) {}
