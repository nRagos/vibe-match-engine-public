package com.vibematch.service.youtube;

import com.vibematch.config.YoutubeCommentPreparationProperties;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientResponseException;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Collects a bounded, deduplicated sample of public top-level YouTube comments.
 * <p>
 * Pages are accumulated in memory until the count, UTF-8 text budget, or page limit
 * is reached. A comment is retained in full or omitted; partial text is never saved.
 * The caller renews its job lease through the heartbeat before provider requests.
 * Collection itself performs neither intermediate writes nor emotion analysis.
 * </p>
 *
 * @author Gabriel Chetty
 */
@Component
public class YoutubeCommentCollector {
    private final YoutubeDataApiClient client;
    private final YoutubeCommentPreparationProperties limits;
    private final Sleeper sleeper;

    @Autowired
    public YoutubeCommentCollector(YoutubeDataApiClient client, YoutubeCommentPreparationProperties limits) {
        this(client, limits, Thread::sleep);
    }

    YoutubeCommentCollector(YoutubeDataApiClient client, YoutubeCommentPreparationProperties limits, Sleeper sleeper) {
        this.client = client;
        this.limits = limits;
        this.sleeper = sleeper;
    }

    public record Collection(List<StoredYoutubeComment> comments, long textBytes, String limitReason) {
        public Collection { comments = List.copyOf(comments); }
        public boolean sampled() { return limitReason != null; }
    }

    public Collection collect(String videoId, Runnable heartbeat) {
        List<StoredYoutubeComment> comments = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        Set<String> tokens = new HashSet<>();
        String token = null;
        long bytes = 0;
        for (int page = 0; page < limits.getMaxPages(); page++) {
            YoutubeCommentPage response = fetch(videoId, token, heartbeat);
            for (YoutubeCommentSnapshot comment : response.comments()) {
                if (!ids.add(comment.commentId())) continue;
                if (comments.size() == limits.getMaxComments()) {
                    return new Collection(comments, bytes, "COMMENT_LIMIT");
                }
                long size = comment.text().getBytes(StandardCharsets.UTF_8).length;
                if (size > limits.getMaxTextBytes() - bytes) {
                    return new Collection(comments, bytes, "TEXT_BUDGET");
                }
                comments.add(new StoredYoutubeComment(comment.commentId(), comment.text(),
                        comment.publishedAt(), comment.updatedAt()));
                bytes += size;
            }
            token = response.nextPageToken();
            if (token == null) return new Collection(comments, bytes, null);
            if (token.isBlank() || !tokens.add(token)) {
                throw new YoutubeApiException("YouTube returned an unusable pagination token. Please retry.");
            }
            if (comments.size() == limits.getMaxComments()) {
                return new Collection(comments, bytes, "COMMENT_LIMIT");
            }
        }
        return new Collection(comments, bytes, "PAGE_LIMIT");
    }

    private YoutubeCommentPage fetch(String videoId, String token, Runnable heartbeat) {
        for (int retry = 0; ; retry++) {
            heartbeat.run();
            try {
                return client.fetchComments(videoId, 100, token);
            } catch (YoutubeApiException ex) {
                if (retry == 3 || !transientFailure(ex)) throw ex;
                try {
                    sleeper.sleep(1000L << retry);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw new YoutubeApiException("Comment preparation was interrupted. Please retry.", interrupted);
                }
            }
        }
    }

    private static boolean transientFailure(Throwable ex) {
        for (Throwable cause = ex; cause != null; cause = cause.getCause()) {
            if (cause instanceof RestClientResponseException response) {
                return response.getStatusCode().is5xxServerError();
            }
            if (cause instanceof ResourceAccessException) return true;
        }
        return false;
    }

    @FunctionalInterface
    interface Sleeper { void sleep(long millis) throws InterruptedException; }
}
