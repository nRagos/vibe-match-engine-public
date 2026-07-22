package com.vibematch.service.youtube;

import com.vibematch.model.enums.YoutubeShortConfidence;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class YoutubeShortClassifierTest {

    private final YoutubeShortClassifier classifier = new YoutubeShortClassifier();

    @Test
    void explicitMarkerProducesHighConfidenceUpToThreeMinutes() {
        var result = classifier.classify(video(
                180,
                Instant.parse("2024-01-01T00:00:00Z"),
                "A creator clip #Shorts",
                List.of()));

        assertTrue(result.isPresent());
        assertEquals(YoutubeShortConfidence.HIGH, result.orElseThrow().confidence());
    }

    @Test
    void postCutoffShortVideoProducesMediumConfidenceWithoutMarker() {
        var result = classifier.classify(video(
                180,
                YoutubeShortClassifier.THREE_MINUTE_SHORTS_CUTOFF,
                "A creator clip",
                List.of()));

        assertTrue(result.isPresent());
        assertEquals(YoutubeShortConfidence.MEDIUM, result.orElseThrow().confidence());
    }

    @Test
    void legacySixtySecondVideoProducesLowConfidence() {
        var result = classifier.classify(video(
                60,
                Instant.parse("2024-10-14T23:59:59Z"),
                "A creator clip",
                List.of()));

        assertTrue(result.isPresent());
        assertEquals(YoutubeShortConfidence.LOW, result.orElseThrow().confidence());
    }

    @Test
    void excludesLongPrivateAndLiveVideos() {
        assertTrue(classifier.classify(video(
                181,
                Instant.now(),
                "#shorts",
                List.of())).isEmpty());

        YoutubeVideoSnapshot privateVideo = new YoutubeVideoSnapshot(
                "private",
                "#shorts",
                "",
                List.of(),
                null,
                Instant.now(),
                30,
                1L,
                1L,
                1L,
                "private",
                "none");
        assertTrue(classifier.classify(privateVideo).isEmpty());

        YoutubeVideoSnapshot liveVideo = new YoutubeVideoSnapshot(
                "live",
                "#shorts",
                "",
                List.of(),
                null,
                Instant.now(),
                30,
                1L,
                1L,
                1L,
                "public",
                "live");
        assertTrue(classifier.classify(liveVideo).isEmpty());
    }

    private YoutubeVideoSnapshot video(
            long duration,
            Instant publishedAt,
            String title,
            List<String> tags) {
        return new YoutubeVideoSnapshot(
                "video-id",
                title,
                "",
                tags,
                "https://img.youtube.com/test.jpg",
                publishedAt,
                duration,
                100L,
                10L,
                2L,
                "public",
                "none");
    }
}
