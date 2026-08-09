package com.vibematch.dto.youtube;

import java.util.List;

/**
 * Result of analysing a chronological batch of YouTube Shorts.
 *
 * @param candidateCount number of unique candidates processed
 * @param analyses candidate results ordered oldest to newest
 * @param latestAnalysis result for the newest candidate in {@code analyses}
 * @author Gabriel Chetty
 * @version 2.0
 * @since 2026-08-09
 */
public record YoutubeBatchAnalysisResponse(
        int candidateCount,
        List<YoutubeAnalysisResponse> analyses,
        YoutubeAnalysisResponse latestAnalysis
) {

    /** Defensively copies the ordered analyses before exposing the response. */
    public YoutubeBatchAnalysisResponse {
        analyses = List.copyOf(analyses);
    }
}
