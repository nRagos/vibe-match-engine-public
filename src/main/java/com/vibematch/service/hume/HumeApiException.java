package com.vibematch.service.hume;

/**
 * Thrown when communication with the Hume Expression Measurement API fails.
 * This includes network errors, timeout, unexpected responses, and job failures.
 * By using a custom exception, we can provide more context about the error and handle it gracefully in our application.
 *
 * @author Karabo Motsileng
 * @version 1.0
 * @since 2026-05-16
 */
public class HumeApiException extends RuntimeException {

    public HumeApiException(String message) {
        super(message);
    }

    public HumeApiException(String message, Throwable cause) {
        super(message, cause);
    }
}
