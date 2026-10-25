package com.vibematch.controller;

import com.vibematch.service.exception.EmotionAnalysisException;
import com.vibematch.service.youtube.YoutubeApiException;
import com.vibematch.service.youtube.YoutubeCandidateNotFoundException;
import com.vibematch.service.youtube.YoutubeChannelNotFoundException;
import com.vibematch.service.youtube.YoutubeConfigurationException;
import com.vibematch.service.youtube.YoutubeConflictException;
import com.vibematch.service.youtube.YoutubeCommentsDisabledException;
import com.vibematch.service.youtube.YoutubeQuotaExceededException;
import com.vibematch.service.youtube.YoutubeResourceNotFoundException;
import com.vibematch.service.youtube.YoutubeCommentPreparationBusyException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 * Converts failures from {@link YoutubeController} workflows into stable HTTP problem details.
 * <p>
 * Provider failures remain distinct from invalid client input, missing resources, concurrent
 * analysis conflicts, quota exhaustion, and local configuration errors. This gives the
 * frontend a consistent {@code detail} message without leaking Spring exception structures.
 * </p>
 *
 * @author Gabriel Chetty
 * @version 2.0
 * @since 2026-08-09
 */
@RestControllerAdvice(assignableTypes = {YoutubeController.class, YoutubeCommentPreparationController.class})
public class YoutubeControllerAdvice {

    /**
     * Maps invalid request values to HTTP 400.
     *
     * @param ex validation or workflow argument failure
     * @return client-facing bad-request detail
     */
    @ExceptionHandler(IllegalArgumentException.class)
    ProblemDetail badRequest(IllegalArgumentException ex) {
        return problem(HttpStatus.BAD_REQUEST, ex);
    }

    /** Keeps invalid query parameter types in the same problem-detail format. */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ProblemDetail invalidParameter(MethodArgumentTypeMismatchException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST,
                "Invalid value for parameter: " + ex.getName());
    }

    /**
     * Maps missing YouTube channels and persisted candidates to HTTP 404.
     *
     * @param ex domain-specific missing-resource failure
     * @return client-facing not-found detail
     */
    @ExceptionHandler({YoutubeChannelNotFoundException.class, YoutubeCandidateNotFoundException.class,
            YoutubeResourceNotFoundException.class})
    ProblemDetail notFound(RuntimeException ex) {
        return problem(HttpStatus.NOT_FOUND, ex);
    }

    /** Distinguishes a video with disabled comments from an upstream failure. */
    @ExceptionHandler(YoutubeCommentsDisabledException.class)
    ProblemDetail commentsDisabled(YoutubeCommentsDisabledException ex) {
        return problem(HttpStatus.FORBIDDEN, ex);
    }

    /**
     * Maps incompatible or concurrent analysis state to HTTP 409.
     *
     * @param ex workflow conflict
     * @return client-facing conflict detail
     */
    @ExceptionHandler(YoutubeConflictException.class)
    ProblemDetail conflict(YoutubeConflictException ex) {
        return problem(HttpStatus.CONFLICT, ex);
    }

    /**
     * Maps exhaustion of Google's YouTube API quota to HTTP 429.
     *
     * @param ex upstream quota failure
     * @return client-facing rate-limit detail
     */
    @ExceptionHandler({YoutubeQuotaExceededException.class, YoutubeCommentPreparationBusyException.class})
    ProblemDetail quota(RuntimeException ex) {
        return problem(HttpStatus.TOO_MANY_REQUESTS, ex);
    }

    /**
     * Maps missing server-side YouTube configuration to HTTP 503.
     *
     * @param ex local configuration failure
     * @return client-facing service-unavailable detail
     */
    @ExceptionHandler(YoutubeConfigurationException.class)
    ProblemDetail unavailable(YoutubeConfigurationException ex) {
        return problem(HttpStatus.SERVICE_UNAVAILABLE, ex);
    }

    /**
     * Maps YouTube or Gemini provider failures to HTTP 502.
     *
     * @param ex upstream API or emotion-analysis failure
     * @return client-facing bad-gateway detail
     */
    @ExceptionHandler({YoutubeApiException.class, EmotionAnalysisException.class})
    ProblemDetail badGateway(RuntimeException ex) {
        if (!(ex instanceof EmotionAnalysisException)) return problem(HttpStatus.BAD_GATEWAY, ex);
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_GATEWAY,
                com.vibematch.service.youtube.AnalysisFailureDetails.message(ex));
    }

    /**
     * Builds the common RFC 9457 response shape used by every YouTube error mapping.
     */
    private ProblemDetail problem(HttpStatus status, RuntimeException ex) {
        ProblemDetail detail = ProblemDetail.forStatus(status);
        detail.setTitle(status.getReasonPhrase());
        detail.setDetail(ex.getMessage());
        return detail;
    }
}
