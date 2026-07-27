package com.vibematch.controller;

import com.vibematch.service.exception.EmotionAnalysisException;
import com.vibematch.service.youtube.YoutubeApiException;
import com.vibematch.service.youtube.YoutubeCandidateNotFoundException;
import com.vibematch.service.youtube.YoutubeChannelNotFoundException;
import com.vibematch.service.youtube.YoutubeConfigurationException;
import com.vibematch.service.youtube.YoutubeConflictException;
import com.vibematch.service.youtube.YoutubeQuotaExceededException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(assignableTypes = YoutubeController.class)
public class YoutubeControllerAdvice {

    @ExceptionHandler(IllegalArgumentException.class)
    ProblemDetail badRequest(IllegalArgumentException ex) {
        return problem(HttpStatus.BAD_REQUEST, ex);
    }

    @ExceptionHandler({YoutubeChannelNotFoundException.class, YoutubeCandidateNotFoundException.class})
    ProblemDetail notFound(RuntimeException ex) {
        return problem(HttpStatus.NOT_FOUND, ex);
    }

    @ExceptionHandler(YoutubeConflictException.class)
    ProblemDetail conflict(YoutubeConflictException ex) {
        return problem(HttpStatus.CONFLICT, ex);
    }

    @ExceptionHandler(YoutubeQuotaExceededException.class)
    ProblemDetail quota(YoutubeQuotaExceededException ex) {
        return problem(HttpStatus.TOO_MANY_REQUESTS, ex);
    }

    @ExceptionHandler(YoutubeConfigurationException.class)
    ProblemDetail unavailable(YoutubeConfigurationException ex) {
        return problem(HttpStatus.SERVICE_UNAVAILABLE, ex);
    }

    @ExceptionHandler({YoutubeApiException.class, EmotionAnalysisException.class})
    ProblemDetail badGateway(RuntimeException ex) {
        return problem(HttpStatus.BAD_GATEWAY, ex);
    }

    private ProblemDetail problem(HttpStatus status, RuntimeException ex) {
        ProblemDetail detail = ProblemDetail.forStatus(status);
        detail.setTitle(status.getReasonPhrase());
        detail.setDetail(ex.getMessage());
        return detail;
    }
}
