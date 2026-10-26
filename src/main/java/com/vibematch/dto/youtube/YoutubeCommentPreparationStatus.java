package com.vibematch.dto.youtube;

import java.time.Instant;
import java.util.UUID;

/**
 * Reports the latest preparation attempt and any unexpired successful dataset.
 * <p>
 * A failed or running replacement attempt can coexist with a previously prepared
 * dataset. Clients must read attempt status and dataset availability independently;
 * comment text is deliberately excluded from this public response.
 * </p>
 *
 * @author Gabriel Chetty
 */
public record YoutubeCommentPreparationStatus(
        UUID candidateId, UUID attemptId, String status, Instant requestedAt, Instant finishedAt,
        String failureDetails, Dataset dataset) {
    public record Dataset(UUID datasetId, int commentCount, long textBytes, boolean sampled,
                          String limitReason, Instant collectedAt, Instant expiresAt) {}

    public static YoutubeCommentPreparationStatus empty(UUID candidateId) {
        return new YoutubeCommentPreparationStatus(candidateId, null, "NOT_STARTED", null, null, null, null);
    }
}
