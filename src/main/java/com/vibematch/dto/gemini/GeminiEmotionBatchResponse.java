package com.vibematch.dto.gemini;

import java.util.List;

/**
 * Raw structured response Gemini returns for a batch of sampled frames.
 *
 * @param frames frame-level emotion scores
 * @param aggregateScores provider-supplied aggregate scores for the batch
 * @param warnings non-fatal response or quality warnings
 * @author Gabriel Chetty
 * @version 2.0
 * @since 2026-08-09
 */
public record GeminiEmotionBatchResponse(
        List<FrameEmotionScore> frames,
        PlutchikScores aggregateScores,
        List<String> warnings
) {}
