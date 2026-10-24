package com.vibematch.dto.youtube;

import java.time.Instant;
import java.util.UUID;

/** Preparation progress and the previous/current successful dataset; never includes comment text. */
public record YoutubeCommentPreparationStatus(
        UUID candidateId, UUID attemptId, String status, Instant requestedAt, Instant finishedAt,
        String failureDetails, Dataset dataset) {
    public record Dataset(UUID datasetId, int commentCount, long textBytes, boolean sampled,
                          String limitReason, Instant collectedAt, Instant expiresAt) {}

    public static YoutubeCommentPreparationStatus empty(UUID candidateId) {
        return new YoutubeCommentPreparationStatus(candidateId, null, "NOT_STARTED", null, null, null, null);
    }
}
