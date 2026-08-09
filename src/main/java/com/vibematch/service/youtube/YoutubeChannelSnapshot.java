package com.vibematch.service.youtube;

/**
 * Immutable subset of YouTube channel metadata used by synchronisation.
 *
 * @param channelId stable provider identifier for the channel
 * @param title display title returned by YouTube
 * @param customUrl provider custom URL or handle, when available
 * @param thumbnailUrl preferred channel thumbnail URL
 * @param uploadsPlaylistId playlist containing the channel's uploads
 * @param subscriberCount public subscriber count, or zero when hidden
 * @param subscriberCountHidden whether YouTube suppresses the subscriber count
 * @param viewCount lifetime channel view count
 * @param videoCount lifetime channel upload count
 * @author Gabriel Chetty
 * @version 2.0
 * @since 2026-08-09
 */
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
