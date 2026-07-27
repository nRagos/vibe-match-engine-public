package com.vibematch.service.youtube;

import java.util.List;

public record YoutubeChannelScan(
        YoutubeChannelSnapshot channel,
        List<YoutubeVideoSnapshot> videos
) {
}
