package com.vibematch.dto.youtube;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Summary of a completed channel sync and its discovered Shorts candidates.
 *
 * @param creatorId creator linked to the channel
 * @param youtubeAccountId local YouTube account identifier
 * @param channelId stable provider channel identifier
 * @param handle canonical channel handle
 * @param channelTitle provider channel title
 * @param subscriberCount public subscriber count, or zero when hidden
 * @param subscriberCountHidden whether YouTube suppresses subscriber statistics
 * @param uploadsScanned number of recent uploads inspected
 * @param candidatesInserted number of newly persisted candidates
 * @param candidatesUpdated number of existing candidates refreshed
 * @param highConfidenceCandidates number classified with high confidence
 * @param mediumConfidenceCandidates number classified with medium confidence
 * @param lowConfidenceCandidates number classified with low confidence
 * @param syncedAt shared sync timestamp
 * @param latestShortCandidate newest discovered candidate, retained for older clients
 * @param shortCandidates all discovered candidates ordered oldest to newest
 * @author Gabriel Chetty
 * @version 2.0
 * @since 2026-08-09
 */
public record YoutubeChannelSyncResponse(
        UUID creatorId,
        UUID youtubeAccountId,
        String channelId,
        String handle,
        String channelTitle,
        long subscriberCount,
        boolean subscriberCountHidden,
        int uploadsScanned,
        int candidatesInserted,
        int candidatesUpdated,
        int highConfidenceCandidates,
        int mediumConfidenceCandidates,
        int lowConfidenceCandidates,
        Instant syncedAt,
        YoutubeLatestShortCandidateResponse latestShortCandidate,
        List<YoutubeLatestShortCandidateResponse> shortCandidates
) {

    /** Preserves backwards compatibility when older producers omit the candidate list. */
    public YoutubeChannelSyncResponse {
        shortCandidates = shortCandidates == null ? List.of() : List.copyOf(shortCandidates);
    }
}
