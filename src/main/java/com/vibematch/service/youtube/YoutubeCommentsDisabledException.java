package com.vibematch.service.youtube;

/** The requested video does not allow public comments. */
public class YoutubeCommentsDisabledException extends YoutubeApiException {
    public YoutubeCommentsDisabledException(String message, Throwable cause) {
        super(message, cause);
    }
}
