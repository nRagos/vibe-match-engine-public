package com.vibematch.dto.gemini;

import java.util.List;

/**
 * Raw structured response Gemini returns for a single image request.
 *
 * @param imageId image identifier from the prompt or provider response
 * @param scores Plutchik scores for the image
 * @param dominantEmotion strongest emotion label returned by Gemini
 * @param confidence provider confidence for the result
 * @param evidence evidence notes supporting the score
 * @param qualityFlags non-fatal image quality observations
 * @param warnings non-fatal response warnings
 */
public record GeminiImageEmotionResponse(
        String imageId,
        PlutchikScores scores,
        String dominantEmotion,
        double confidence,
        List<String> evidence,
        List<String> qualityFlags,
        List<String> warnings
) {}
