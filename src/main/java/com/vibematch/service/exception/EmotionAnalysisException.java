package com.vibematch.service.exception;

/**
 * Runtime exception used when an external or internal emotion analysis step fails.
 * <p>
 * The analysis pipeline wraps provider failures, malformed responses, and unsupported
 * analysis states in this exception so controllers and callers can distinguish
 * analysis failures from ordinary validation errors.
 * </p>
 *
 * @author Karabo Motsileng
 * @version 1.0
 * @since 2026-05-18
 */
public class EmotionAnalysisException extends RuntimeException {
    /**
     * Creates an exception with a domain-specific failure message.
     */
    public EmotionAnalysisException(String message) {
        super(message);
    }

    /**
     * Creates an exception that preserves the underlying provider or parsing failure.
     */
    public EmotionAnalysisException(String message, Throwable cause) {
        super(message, cause);
    }
}
