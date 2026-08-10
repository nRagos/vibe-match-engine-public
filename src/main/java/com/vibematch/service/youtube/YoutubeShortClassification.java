package com.vibematch.service.youtube;

import com.vibematch.model.enums.YoutubeShortConfidence;

/**
 * Result of applying the Shorts heuristics to a YouTube upload.
 *
 * @param confidence strength of the available Shorts evidence
 * @param reason concise explanation of the rule that produced the confidence
 * @author Gabriel Chetty
 * @version 2.0
 * @since 2026-08-09
 */
public record YoutubeShortClassification(
        YoutubeShortConfidence confidence,
        String reason
) {
}
