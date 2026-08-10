package com.vibematch.service.youtube;

/**
 * Base exception for failures while communicating with the YouTube Data API.
 *
 * @author Gabriel Chetty
 * @version 2.0
 * @since 2026-08-09
 */
public class YoutubeApiException extends RuntimeException {

    /**
     * Creates an API failure with a user-facing diagnostic message.
     *
     * @param message description of the upstream failure
     */
    public YoutubeApiException(String message) {
        super(message);
    }

    /**
     * Creates an API failure while retaining the original cause for logging.
     *
     * @param message description of the upstream failure
     * @param cause exception raised by the HTTP or response-processing layer
     */
    public YoutubeApiException(String message, Throwable cause) {
        super(message, cause);
    }
}
