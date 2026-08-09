package com.vibematch.service.youtube;

import java.time.Instant;
import java.util.List;

/**
 * Immutable subset of YouTube video metadata needed for Shorts discovery and
 * creator-profile enrichment.
 *
 * @param videoId stable provider identifier for the upload
 * @param title upload title
 * @param description upload description
 * @param tags provider tags, or an empty list when absent
 * @param thumbnailUrl preferred thumbnail URL
 * @param publishedAt publication time reported by YouTube
 * @param durationSeconds content duration in seconds
 * @param viewCount public view count, when supplied
 * @param likeCount public like count, when supplied
 * @param commentCount public comment count, when supplied
 * @param privacyStatus visibility state reported by YouTube
 * @param liveBroadcastContent live-broadcast state used to exclude live content
 * @author Gabriel Chetty
 * @version 2.0
 * @since 2026-08-09
 */
public record YoutubeVideoSnapshot(
        String videoId,
        String title,
        String description,
        List<String> tags,
        String thumbnailUrl,
        Instant publishedAt,
        long durationSeconds,
        Long viewCount,
        Long likeCount,
        Long commentCount,
        String privacyStatus,
        String liveBroadcastContent
) {
}
