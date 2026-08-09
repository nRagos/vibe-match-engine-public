package com.vibematch.service.youtube;

import java.util.List;

/**
 * Provider response assembled for one YouTube channel scan.
 *
 * @param channel channel identity and aggregate statistics
 * @param videos recent uploads in the order returned by the provider client
 * @author Gabriel Chetty
 * @version 2.0
 * @since 2026-08-09
 */
public record YoutubeChannelScan(
        YoutubeChannelSnapshot channel,
        List<YoutubeVideoSnapshot> videos
) {
}
