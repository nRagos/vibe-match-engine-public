package com.vibematch.service.youtube;

import java.time.Instant;
import java.util.UUID;

public record YoutubeAnalysisClaim(
        UUID candidateId,
        String watchUrl,
        Instant publishedAt,
        boolean alreadyAnalysed
) {
}
