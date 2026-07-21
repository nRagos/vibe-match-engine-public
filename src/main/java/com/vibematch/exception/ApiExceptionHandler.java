package com.vibematch.exception;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.Map;

/**
 * Translates controller-thrown exceptions into JSON error responses.
 * <p>
 * Without this handler, Spring MVC renders {@link ResponseStatusException} (and any
 * other uncaught exception) by internally forwarding the request to {@code /error}.
 * {@code SecurityConfig} only permits {@code /api/v1/**} and the actuator health
 * endpoints; {@code /error} isn't in that list, so Spring Security blocks the
 * forward and the client sees a bare {@code 403 Forbidden} instead of the real
 * status — a {@code 404} for a missing campaign came back as {@code 403} before
 * this handler existed. Handling the exception here bypasses the {@code /error}
 * forward entirely, so Spring Security never sees it and the real status reaches
 * the client.
 * </p>
 *
 * @author Karabo Motsileng
 * @version 1.0
 * @since 2026-07-21
 */
@RestControllerAdvice
public class ApiExceptionHandler {

    /**
     * Handles {@link ResponseStatusException}, thrown throughout the controller
     * layer (e.g. {@code CampaignController.parseCampaignId}) for lookup failures.
     *
     * @param ex the exception, carrying the intended status and reason
     * @return a JSON body with that same status, error message, and a timestamp
     */
    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, Object>> handleResponseStatus(ResponseStatusException ex) {
        return ResponseEntity.status(ex.getStatusCode())
                .body(Map.of(
                        "status", ex.getStatusCode().value(),
                        "error", ex.getReason() != null ? ex.getReason() : "Error",
                        "timestamp", Instant.now().toString()
                ));
    }

    /**
     * Handles {@link IllegalStateException} as {@code 409 Conflict}: this
     * exception type is used throughout the service layer for state-precondition
     * failures (e.g. {@code Campaign} lifecycle transitions,
     * {@code CreatorFilterService} candidates not yet cached) rather than
     * programming errors, so a client-correctable {@code 409} is the accurate
     * status — not a generic {@code 500}.
     *
     * @param ex the exception, whose message becomes the response's error text
     * @return a {@code 409} JSON body with that message and a timestamp
     */
    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<Map<String, Object>> handleIllegalState(IllegalStateException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(Map.of(
                        "status", HttpStatus.CONFLICT.value(),
                        "error", ex.getMessage(),
                        "timestamp", Instant.now().toString()
                ));
    }
}
