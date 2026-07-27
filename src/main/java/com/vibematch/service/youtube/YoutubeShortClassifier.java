package com.vibematch.service.youtube;

import com.vibematch.model.enums.YoutubeShortConfidence;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

@Service
public class YoutubeShortClassifier {

    static final Instant THREE_MINUTE_SHORTS_CUTOFF = Instant.parse("2024-10-15T00:00:00Z");
    private static final Pattern SHORTS_MARKER =
            Pattern.compile("(?i)(?:^|[^\\p{L}\\p{N}])#shorts?(?:$|[^\\p{L}\\p{N}])");

    public Optional<YoutubeShortClassification> classify(YoutubeVideoSnapshot video) {
        if (!"public".equalsIgnoreCase(video.privacyStatus())) {
            return Optional.empty();
        }
        if ("live".equalsIgnoreCase(video.liveBroadcastContent())
                || "upcoming".equalsIgnoreCase(video.liveBroadcastContent())) {
            return Optional.empty();
        }
        if (video.durationSeconds() < 1 || video.durationSeconds() > 180) {
            return Optional.empty();
        }

        if (hasExplicitShortsMarker(video)) {
            return Optional.of(new YoutubeShortClassification(
                    YoutubeShortConfidence.HIGH,
                    "Public video is at most 180 seconds and contains an explicit Shorts marker."));
        }

        if (!video.publishedAt().isBefore(THREE_MINUTE_SHORTS_CUTOFF)) {
            return Optional.of(new YoutubeShortClassification(
                    YoutubeShortConfidence.MEDIUM,
                    "Public video is at most 180 seconds and was published after three-minute Shorts launched."));
        }

        if (video.durationSeconds() <= 60) {
            return Optional.of(new YoutubeShortClassification(
                    YoutubeShortConfidence.LOW,
                    "Public legacy video is at most 60 seconds but has no explicit Shorts marker."));
        }

        return Optional.empty();
    }

    private boolean hasExplicitShortsMarker(YoutubeVideoSnapshot video) {
        if (containsMarker(video.title()) || containsMarker(video.description())) {
            return true;
        }
        return video.tags().stream()
                .map(tag -> tag.toLowerCase(Locale.ROOT).trim())
                .anyMatch(tag -> tag.equals("shorts")
                        || tag.equals("short")
                        || tag.equals("#shorts")
                        || tag.equals("#short"));
    }

    private boolean containsMarker(String value) {
        return value != null && SHORTS_MARKER.matcher(value).find();
    }
}
