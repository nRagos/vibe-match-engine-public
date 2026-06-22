package com.vibematch.service.youtube;

public record YoutubeChannelSnapshot(
        String channelId,
        String title,
        String customUrl,
        String thumbnailUrl,
        String uploadsPlaylistId,
        long subscriberCount,
        boolean subscriberCountHidden,
        long viewCount,
        long videoCount
) {
}
