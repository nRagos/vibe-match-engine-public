package com.vibematch.service.youtube;

import com.vibematch.model.enums.YoutubeShortConfidence;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Classifies public YouTube uploads as likely Shorts using provider metadata.
 * <p>
 * The YouTube Data API does not expose a definitive Shorts flag, so the service
 * combines duration, publication date, and explicit {@code #shorts} markers into
 * an explainable confidence level. Ineligible private, live, upcoming, or
 * over-length uploads are omitted rather than assigned a low confidence.
 * </p>
 *
 * @author Gabriel Chetty
 * @version 2.0
 * @since 2026-08-09
 */
@Service
public class YoutubeShortClassifier {

    /** Date on which YouTube began supporting Shorts of up to three minutes. */
    static final Instant THREE_MINUTE_SHORTS_CUTOFF = Instant.parse("2024-10-15T00:00:00Z");

    /** Standalone hashtag matcher that avoids matching marker text inside a word. */
    private static final Pattern SHORTS_MARKER =
            Pattern.compile("(?i)(?:^|[^\\p{L}\\p{N}])#shorts?(?:$|[^\\p{L}\\p{N}])");

    /**
     * Applies the Shorts eligibility and confidence rules to one upload.
     *
     * @param video provider metadata for the upload being classified
     * @return a classification for a likely Short, or empty when the upload is
     *         ineligible or lacks sufficient evidence
     */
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

    /**
     * Checks the title, description, and normalised provider tags for an explicit
     * Shorts marker.
     */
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

    /** Returns whether free-form text contains a standalone Shorts hashtag. */
    private boolean containsMarker(String value) {
        return value != null && SHORTS_MARKER.matcher(value).find();
    }
}
