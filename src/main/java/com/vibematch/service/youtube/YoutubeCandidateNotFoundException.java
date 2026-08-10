package com.vibematch.service.youtube;

/**
 * Indicates that a requested YouTube Shorts candidate does not exist.
 *
 * @author Gabriel Chetty
 * @version 2.0
 * @since 2026-08-09
 */
public class YoutubeCandidateNotFoundException extends RuntimeException {

    /**
     * Creates a not-found failure for the requested candidate.
     *
     * @param message description containing the missing candidate context
     */
    public YoutubeCandidateNotFoundException(String message) {
        super(message);
    }
}
