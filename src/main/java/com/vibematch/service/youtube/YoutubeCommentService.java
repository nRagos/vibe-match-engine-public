package com.vibematch.service.youtube;

import com.vibematch.dto.youtube.YoutubeCommentsResponse;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/** Retrieves public comments without persisting them or invoking emotion analysis. */
@Service
public class YoutubeCommentService {
    private final YoutubeDataApiClient apiClient;

    public YoutubeCommentService(YoutubeDataApiClient apiClient) {
        this.apiClient = apiClient;
    }

    /** Lists a video's top-level comments, newest first, using provider pagination. */
    public YoutubeCommentsResponse listComments(String videoId, int maxResults, String pageToken) {
        if (videoId == null || !videoId.matches("[A-Za-z0-9_-]{11}")) {
            throw new IllegalArgumentException("videoId must be an 11-character YouTube video ID");
        }
        validatePage(maxResults, pageToken);
        return YoutubeCommentsResponse.from(apiClient.fetchComments(videoId, maxResults, pageToken));
    }

    /** Lists replies using the top-level comment ID, rather than the thread ID. */
    public YoutubeCommentsResponse listReplies(String commentId, int maxResults, String pageToken) {
        if (!StringUtils.hasText(commentId) || commentId.length() > 255 || !commentId.equals(commentId.trim())) {
            throw new IllegalArgumentException("commentId must contain between 1 and 255 characters without surrounding whitespace");
        }
        validatePage(maxResults, pageToken);
        return YoutubeCommentsResponse.from(apiClient.fetchCommentReplies(commentId, maxResults, pageToken));
    }

    private static void validatePage(int maxResults, String pageToken) {
        if (maxResults < 1 || maxResults > 100) {
            throw new IllegalArgumentException("maxResults must be between 1 and 100");
        }
        if (pageToken != null && (!StringUtils.hasText(pageToken) || pageToken.length() > 2048)) {
            throw new IllegalArgumentException("pageToken must contain between 1 and 2048 characters when supplied");
        }
    }
}
