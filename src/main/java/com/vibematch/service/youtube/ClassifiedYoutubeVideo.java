package com.vibematch.service.youtube;

public record ClassifiedYoutubeVideo(
        YoutubeVideoSnapshot video,
        YoutubeShortClassification classification
) {
}
