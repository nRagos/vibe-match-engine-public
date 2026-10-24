package com.vibematch.service.youtube;

/** A video or comment requested from YouTube no longer exists or is unavailable. */
public class YoutubeResourceNotFoundException extends YoutubeApiException {
    public YoutubeResourceNotFoundException(String message, Throwable cause) {
        super(message, cause);
    }
}
