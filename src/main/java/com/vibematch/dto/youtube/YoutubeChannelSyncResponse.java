package com.vibematch.dto.youtube;

import java.time.Instant;
import java.util.UUID;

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
        YoutubeLatestShortCandidateResponse latestShortCandidate
) {
}
