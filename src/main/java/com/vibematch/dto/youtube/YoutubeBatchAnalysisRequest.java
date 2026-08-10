package com.vibematch.dto.youtube;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

/**
 * Request to analyse a bounded set of Shorts belonging to one YouTube account.
 *
 * @param candidateIds non-empty candidate identifier list; duplicates are
 *                     normalised by the service layer
 * @author Gabriel Chetty
 * @version 2.0
 * @since 2026-08-09
 */
public record YoutubeBatchAnalysisRequest(
        @NotEmpty
        @Size(max = 100)
        List<@NotNull UUID> candidateIds
) {
}
