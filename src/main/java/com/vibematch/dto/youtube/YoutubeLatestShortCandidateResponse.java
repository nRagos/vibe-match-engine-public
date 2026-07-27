package com.vibematch.dto.youtube;

import com.vibematch.model.enums.YoutubeAnalysisState;
import com.vibematch.model.enums.YoutubeShortConfidence;

import java.util.UUID;

public record YoutubeLatestShortCandidateResponse(
        UUID id,
        String title,
        String thumbnailUrl,
        String watchUrl,
        YoutubeShortConfidence confidence,
        YoutubeAnalysisState analysisState
) {
}
