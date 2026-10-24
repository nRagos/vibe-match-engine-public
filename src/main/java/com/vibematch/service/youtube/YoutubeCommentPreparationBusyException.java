package com.vibematch.service.youtube;

public class YoutubeCommentPreparationBusyException extends RuntimeException {
    public YoutubeCommentPreparationBusyException() {
        super("Comment preparation is busy. Please try again shortly.");
    }
}
