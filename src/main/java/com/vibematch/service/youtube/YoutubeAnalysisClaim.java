package com.vibematch.service.youtube;

import java.time.Instant;
import java.util.UUID;

/**
 * Immutable claim returned when a Shorts candidate is reserved for analysis.
 * <p>
 * The claim exposes only the provider input and ordering metadata needed outside
 * the persistence transaction. {@code alreadyAnalysed} lets callers return the
 * stored result without invoking Gemini again.
 * </p>
 *
 * @param candidateId identifier of the claimed candidate
 * @param watchUrl canonical public YouTube watch URL sent to Gemini
 * @param publishedAt publication time used to enforce chronological processing
 * @param alreadyAnalysed whether a completed result already exists
 * @author Gabriel Chetty
 * @version 2.0
 * @since 2026-08-09
 */
public record YoutubeAnalysisClaim(
        UUID candidateId,
        String watchUrl,
        Instant publishedAt,
        boolean alreadyAnalysed,
        long durationSeconds,
        UUID attemptId
) {
    public YoutubeAnalysisClaim(UUID id, String url, Instant publishedAt, boolean cached) { this(id, url, publishedAt, cached, 180, null); }
}
