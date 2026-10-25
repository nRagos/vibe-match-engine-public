package com.vibematch.service.exception;
import org.springframework.http.HttpStatus;
public class SuggestionException extends RuntimeException {
    public final HttpStatus status;
    public final String code;
    public SuggestionException(HttpStatus status, String code, String message) { super(message); this.status = status; this.code = code; }
}
