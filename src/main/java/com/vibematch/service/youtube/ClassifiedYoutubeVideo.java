package com.vibematch.service.youtube;

/**
 * Couples a YouTube video snapshot with the Shorts classification derived from
 * its metadata.
 *
 * @param video the immutable video metadata returned by the YouTube Data API
 * @param classification the confidence and evidence produced by the classifier
 * @author Gabriel Chetty
 * @version 2.0
 * @since 2026-08-09
 */
public record ClassifiedYoutubeVideo(
        YoutubeVideoSnapshot video,
        YoutubeShortClassification classification
) {
}
