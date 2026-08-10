package com.vibematch.model.enums;

/**
 * Persistent lifecycle of Gemini emotion analysis for a YouTube Short candidate.
 * <p>
 * Values are stored by name, so they also form part of the database compatibility
 * contract used by atomic analysis claims and retry handling.
 * </p>
 *
 * @author Gabriel Chetty
 * @version 2.0
 * @since 2026-08-09
 */
public enum YoutubeAnalysisState {
    /** Discovered and eligible for its first analysis attempt. */
    PENDING,

    /** Atomically claimed by an analysis worker and currently in progress. */
    ANALYSING,

    /** Completed, persisted, and incorporated into the creator's emotional profile. */
    ANALYSED,

    /** Latest attempt failed; retained failure details make the candidate eligible for retry. */
    FAILED
}
