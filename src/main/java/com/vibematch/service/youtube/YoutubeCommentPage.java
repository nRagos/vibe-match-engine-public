package com.vibematch.service.youtube;

import java.util.List;

/** One provider page; a null nextPageToken marks the end of the results. */
public record YoutubeCommentPage(List<YoutubeCommentSnapshot> comments, String nextPageToken) {
    public YoutubeCommentPage {
        comments = List.copyOf(comments);
    }
}
