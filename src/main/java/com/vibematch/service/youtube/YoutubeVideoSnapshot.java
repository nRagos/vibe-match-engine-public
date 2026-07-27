package com.vibematch.service.youtube;

import java.time.Instant;
import java.util.List;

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
