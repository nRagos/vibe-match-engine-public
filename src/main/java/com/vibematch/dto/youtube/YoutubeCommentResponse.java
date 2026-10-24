package com.vibematch.dto.youtube;

import com.vibematch.service.youtube.YoutubeCommentSnapshot;

import java.time.Instant;

/**
 * Public comment text and metadata for downstream analysis.
 * parentId is null for top-level comments; replyCount is zero for replies.
 * Author fields and videoId may be absent when YouTube omits them.
 */
public record YoutubeCommentResponse(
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
    public static YoutubeCommentResponse from(YoutubeCommentSnapshot comment) {
        return new YoutubeCommentResponse(
                comment.commentId(), comment.videoId(), comment.parentId(), comment.text(),
                comment.authorDisplayName(), comment.authorChannelId(), comment.likeCount(),
                comment.publishedAt(), comment.updatedAt(), comment.replyCount());
    }
}
