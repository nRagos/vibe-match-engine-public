package com.vibematch.service.youtube;

/**
 * Indicates that a YouTube operation conflicts with persisted ownership or
 * analysis-ordering rules.
 *
 * @author Gabriel Chetty
 * @version 2.0
 * @since 2026-08-09
 */
public class YoutubeConflictException extends RuntimeException {

    /**
     * Creates a conflict with a message suitable for the API problem response.
     *
     * @param message explanation of the violated workflow invariant
     */
    public YoutubeConflictException(String message) {
        super(message);
    }
}
