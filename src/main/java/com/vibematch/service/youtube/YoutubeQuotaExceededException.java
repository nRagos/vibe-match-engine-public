package com.vibematch.service.youtube;

public class YoutubeQuotaExceededException extends YoutubeApiException {
    public YoutubeQuotaExceededException(String message, Throwable cause) {
        super(message, cause);
    }
}
