package com.vibematch.dto.youtube;

import java.time.Instant;
import java.util.UUID;

/** Read-only recovery snapshot; reading it never starts provider work. */
public record YoutubeAnalysisStatusResponse(UUID candidateId, String analysisState,
        Instant analysisStartedAt, String failureDetails, YoutubeAnalysisResponse result) {}
