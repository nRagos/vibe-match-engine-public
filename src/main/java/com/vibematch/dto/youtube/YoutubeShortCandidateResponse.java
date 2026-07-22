package com.vibematch.dto.youtube;

import com.vibematch.model.enums.YoutubeAnalysisState;
import com.vibematch.model.enums.YoutubeShortConfidence;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record YoutubeShortCandidateResponse(
        UUID id,
        UUID youtubeAccountId,
        UUID creatorId,
        String youtubeVideoId,
        String title,
        String description,
        List<String> tags,
        String thumbnailUrl,
        Instant publishedAt,
        long durationSeconds,
        Long viewCount,
        Long likeCount,
        Long commentCount,
        String watchUrl,
        YoutubeShortConfidence confidence,
        String classificationReason,
        YoutubeAnalysisState analysisState,
        String analysisModel,
        String promptVersion,
        Double analysisConfidence,
        Instant analysedAt,
        String failureDetails
) {
}
