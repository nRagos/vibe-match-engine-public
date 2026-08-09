package com.vibematch.dto.youtube;

import com.vibematch.model.enums.YoutubeAnalysisState;
import com.vibematch.model.enums.YoutubeShortConfidence;

import java.time.Instant;
import java.util.UUID;

/**
 * Compact Shorts candidate embedded in a channel-sync response.
 *
 * @param id local candidate identifier
 * @param title provider video title
 * @param thumbnailUrl preferred provider thumbnail
 * @param watchUrl canonical public YouTube watch URL
 * @param confidence Shorts classification confidence
 * @param analysisState current Gemini analysis state
 * @param publishedAt provider publication timestamp
 * @author Gabriel Chetty
 * @version 2.0
 * @since 2026-08-09
 */
public record YoutubeLatestShortCandidateResponse(
        UUID id,
        String title,
        String thumbnailUrl,
        String watchUrl,
        YoutubeShortConfidence confidence,
        YoutubeAnalysisState analysisState,
        Instant publishedAt
) {
}
