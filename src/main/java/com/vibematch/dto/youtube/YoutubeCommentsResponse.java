package com.vibematch.dto.youtube;

import com.vibematch.service.youtube.YoutubeCommentPage;

import java.util.List;

/** A page of comments and an opaque token for fetching the next page. */
public record YoutubeCommentsResponse(List<YoutubeCommentResponse> comments, String nextPageToken) {
    public YoutubeCommentsResponse {
        comments = List.copyOf(comments);
    }

    public static YoutubeCommentsResponse from(YoutubeCommentPage page) {
        return new YoutubeCommentsResponse(
                page.comments().stream().map(YoutubeCommentResponse::from).toList(),
                page.nextPageToken());
    }
}
