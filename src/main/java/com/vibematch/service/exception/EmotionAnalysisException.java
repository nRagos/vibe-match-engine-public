package com.vibematch.service.exception;

public class EmotionAnalysisException extends RuntimeException {
    public EmotionAnalysisException(String message) {
        super(message);
    }

    public EmotionAnalysisException(String message, Throwable cause) {
        super(message, cause);
    }
}
