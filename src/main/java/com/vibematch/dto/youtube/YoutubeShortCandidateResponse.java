package com.vibematch.dto.youtube;

import com.vibematch.model.enums.YoutubeAnalysisState;
import com.vibematch.model.enums.YoutubeShortConfidence;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Detailed discovery and analysis view of a persisted YouTube Shorts candidate.
 *
 * @param id local candidate identifier
 * @param youtubeAccountId owning YouTube account identifier
 * @param creatorId owning creator identifier
 * @param youtubeVideoId stable provider video identifier
 * @param title provider video title
 * @param description provider video description
 * @param tags provider video tags
 * @param thumbnailUrl preferred provider thumbnail
 * @param publishedAt provider publication timestamp
 * @param durationSeconds content duration in seconds
 * @param viewCount public view count, when available
 * @param likeCount public like count, when available
 * @param commentCount public comment count, when available
 * @param watchUrl canonical public YouTube watch URL
 * @param confidence Shorts classification confidence
 * @param classificationReason explanation of the applied Shorts heuristic
 * @param analysisState current Gemini analysis state
 * @param analysisModel model used by a completed analysis
 * @param promptVersion analysis prompt contract version
 * @param analysisConfidence provider confidence in the emotional interpretation
 * @param analysedAt completion timestamp
 * @param failureDetails bounded diagnostic from the latest failed attempt
 * @author Gabriel Chetty
 * @version 2.0
 * @since 2026-08-09
 */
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
        String failureDetails,
        java.util.Map<String, Double> contentScores,
        boolean emotionRefreshRequired
) {
    public YoutubeShortCandidateResponse(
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
        String failureDetails) {
        this(id, youtubeAccountId, creatorId, youtubeVideoId, title, description, tags, thumbnailUrl, publishedAt, durationSeconds, viewCount, likeCount, commentCount, watchUrl, confidence, classificationReason, analysisState, analysisModel, promptVersion, analysisConfidence, analysedAt, failureDetails, java.util.Map.of(), true);
    }
}
