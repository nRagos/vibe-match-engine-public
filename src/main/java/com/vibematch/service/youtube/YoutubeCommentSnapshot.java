package com.vibematch.service.youtube;

import java.time.Instant;

/** Plain-text comment data, independent of the YouTube response structure. */
public record YoutubeCommentSnapshot(
        String commentId,
        String videoId,
        String parentId,
        String text,
        String authorDisplayName,
        String authorChannelId,
        long likeCount,
        Instant publishedAt,
        Instant updatedAt,
        long replyCount
) {
}
