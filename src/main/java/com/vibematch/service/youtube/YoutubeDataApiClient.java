package com.vibematch.service.youtube;

import com.fasterxml.jackson.databind.JsonNode;
import com.vibematch.config.YoutubeApiProperties;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Client for YouTube channel discovery, video metadata, and public comments.
 * <p>
 * It resolves a handle, pages through the channel's uploads playlist, and fetches
 * detailed video metadata in provider-sized batches. Raw JSON is converted into
 * immutable snapshots so classification and persistence remain independent of
 * the external response shape.
 * </p>
 *
 * @author Gabriel Chetty
 * @version 2.0
 * @since 2026-08-09
 */
@Service
public class YoutubeDataApiClient {

    /** Maximum result count supported by the relevant YouTube Data API methods. */
    private static final int API_PAGE_SIZE = 50;

    private final RestClient restClient;
    private final YoutubeApiProperties properties;

    /**
     * Creates a client rooted at the configured YouTube API base URL.
     *
     * @param restClientBuilder shared Spring REST client builder
     * @param properties API credentials, base URL, and scan defaults
     */
    @Autowired
    public YoutubeDataApiClient(RestClient.Builder restClientBuilder, YoutubeApiProperties properties) {
        this(restClientBuilder.baseUrl(properties.getBaseUrl()).requestFactory(requestFactory()).build(), properties);
    }

    /** Allows tests to supply a mock HTTP transport without overriding production timeouts. */
    YoutubeDataApiClient(RestClient restClient, YoutubeApiProperties properties) {
        this.properties = Objects.requireNonNull(properties, "properties must not be null");
        this.restClient = Objects.requireNonNull(restClient);
    }

    private static SimpleClientHttpRequestFactory requestFactory() {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(10));
        factory.setReadTimeout(Duration.ofSeconds(30));
        return factory;
    }

    /**
     * Retrieves channel metadata and up to {@code maxUploads} recent uploads.
     *
     * @param handle normalised handle without a leading {@code @}
     * @param maxUploads maximum number of upload identifiers to follow
     * @return channel snapshot and detailed video snapshots
     * @throws YoutubeConfigurationException if the API key is not configured
     * @throws YoutubeChannelNotFoundException if the handle cannot be resolved
     * @throws YoutubeApiException if a provider request or response is invalid
     */
    public YoutubeChannelScan scanChannel(String handle, int maxUploads) {
        requireConfigured();
        YoutubeChannelSnapshot channel = fetchChannel(handle);
        List<String> videoIds = fetchUploadVideoIds(channel.uploadsPlaylistId(), maxUploads);
        List<YoutubeVideoSnapshot> videos = fetchVideos(videoIds);
        return new YoutubeChannelScan(channel, videos);
    }

    /**
     * Fetches one page of top-level comments in plain text, newest first.
     * Replies are fetched separately so no partial inline reply list is mistaken
     * for the complete conversation.
     */
    public YoutubeCommentPage fetchComments(String videoId, int maxResults, String pageToken) {
        requireConfigured();
        JsonNode response = get(uriBuilder -> {
            var builder = uriBuilder.path("/commentThreads")
                    .queryParam("part", "snippet")
                    .queryParam("videoId", videoId)
                    .queryParam("maxResults", maxResults)
                    .queryParam("order", "time")
                    .queryParam("textFormat", "plainText")
                    .queryParam("key", properties.getApiKey());
            if (StringUtils.hasText(pageToken)) {
                builder.queryParam("pageToken", "{pageToken}");
                return builder.build(Map.of("pageToken", pageToken));
            }
            return builder.build();
        });

        List<YoutubeCommentSnapshot> comments = new ArrayList<>();
        for (JsonNode item : commentItems(response)) {
            JsonNode snippet = item.path("snippet");
            comments.add(toComment(snippet.path("topLevelComment"), videoId, null,
                    longValue(snippet, "totalReplyCount", 0L)));
        }
        return new YoutubeCommentPage(comments, textOrNull(response, "nextPageToken"));
    }

    /** Fetches a complete provider page of replies to a top-level comment. */
    public YoutubeCommentPage fetchCommentReplies(String commentId, int maxResults, String pageToken) {
        requireConfigured();
        JsonNode response = get(uriBuilder -> {
            var builder = uriBuilder.path("/comments")
                    .queryParam("part", "snippet")
                    .queryParam("parentId", "{commentId}")
                    .queryParam("maxResults", maxResults)
                    .queryParam("textFormat", "plainText")
                    .queryParam("key", properties.getApiKey());
            if (StringUtils.hasText(pageToken)) {
                builder.queryParam("pageToken", "{pageToken}");
                return builder.build(Map.of("commentId", commentId, "pageToken", pageToken));
            }
            return builder.build(Map.of("commentId", commentId));
        });

        List<YoutubeCommentSnapshot> comments = new ArrayList<>();
        for (JsonNode item : commentItems(response)) {
            comments.add(toComment(item, null, commentId, 0L));
        }
        return new YoutubeCommentPage(comments, textOrNull(response, "nextPageToken"));
    }

    private static JsonNode commentItems(JsonNode response) {
        JsonNode items = response.path("items");
        if (!items.isArray()) {
            throw new YoutubeApiException("YouTube Data API response omitted the comments array");
        }
        return items;
    }

    private static YoutubeCommentSnapshot toComment(
            JsonNode item, String videoId, String parentId, long replyCount) {
        JsonNode snippet = item.path("snippet");
        // textOriginal is not always available to API-key callers. textDisplay
        // is plain text because every comment request sets textFormat=plainText.
        String text = textOrNull(snippet, "textOriginal");
        if (text == null) {
            text = textOrNull(snippet, "textDisplay");
        }
        if (text == null) {
            throw new YoutubeApiException("YouTube Data API response omitted comment text");
        }
        try {
            String commentVideoId = textOrNull(snippet, "videoId");
            return new YoutubeCommentSnapshot(
                    requiredText(item, "id"),
                    commentVideoId == null ? videoId : commentVideoId,
                    parentId,
                    text,
                    textOrNull(snippet, "authorDisplayName"),
                    textOrNull(snippet.path("authorChannelId"), "value"),
                    longValue(snippet, "likeCount", 0L),
                    Instant.parse(requiredText(snippet, "publishedAt")),
                    Instant.parse(requiredText(snippet, "updatedAt")),
                    replyCount);
        } catch (java.time.format.DateTimeParseException ex) {
            throw new YoutubeApiException("YouTube Data API returned an invalid comment timestamp", ex);
        }
    }

    /** Resolves a handle and maps the channel snippet, uploads playlist, and statistics. */
    private YoutubeChannelSnapshot fetchChannel(String handle) {
        JsonNode response = get(uriBuilder -> uriBuilder
                .path("/channels")
                .queryParam("part", "snippet,contentDetails,statistics")
                .queryParam("forHandle", handle)
                .queryParam("key", properties.getApiKey())
                .build());

        JsonNode items = response.path("items");
        if (!items.isArray() || items.isEmpty()) {
            throw new YoutubeChannelNotFoundException("YouTube channel not found for handle: @" + handle);
        }

        JsonNode item = items.get(0);
        JsonNode snippet = item.path("snippet");
        JsonNode statistics = item.path("statistics");

        return new YoutubeChannelSnapshot(
                requiredText(item, "id"),
                requiredText(snippet, "title"),
                textOrNull(snippet, "customUrl"),
                bestThumbnail(snippet.path("thumbnails")),
                requiredText(item.path("contentDetails").path("relatedPlaylists"), "uploads"),
                longValue(statistics, "subscriberCount", 0L),
                statistics.path("hiddenSubscriberCount").asBoolean(false),
                longValue(statistics, "viewCount", 0L),
                longValue(statistics, "videoCount", 0L));
    }

    /**
     * Pages through the channel uploads playlist until the requested limit or end
     * of the playlist is reached.
     */
    private List<String> fetchUploadVideoIds(String uploadsPlaylistId, int maxUploads) {
        List<String> videoIds = new ArrayList<>();
        String pageToken = null;

        while (videoIds.size() < maxUploads) {
            int pageSize = Math.min(API_PAGE_SIZE, maxUploads - videoIds.size());
            String currentPageToken = pageToken;
            JsonNode response = get(uriBuilder -> {
                var builder = uriBuilder
                        .path("/playlistItems")
                        .queryParam("part", "contentDetails")
                        .queryParam("playlistId", uploadsPlaylistId)
                        .queryParam("maxResults", pageSize)
                        .queryParam("key", properties.getApiKey());
                if (StringUtils.hasText(currentPageToken)) {
                    builder.queryParam("pageToken", currentPageToken);
                }
                return builder.build();
            });

            JsonNode items = response.path("items");
            if (items.isArray()) {
                for (JsonNode item : items) {
                    String videoId = textOrNull(item.path("contentDetails"), "videoId");
                    if (StringUtils.hasText(videoId)) {
                        videoIds.add(videoId);
                    }
                }
            }

            pageToken = textOrNull(response, "nextPageToken");
            if (!StringUtils.hasText(pageToken) || items.isEmpty()) {
                break;
            }
        }

        return videoIds;
    }

    /**
     * Fetches detailed metadata in provider-sized batches and restores the uploads
     * playlist order before returning.
     */
    private List<YoutubeVideoSnapshot> fetchVideos(List<String> videoIds) {
        Map<String, YoutubeVideoSnapshot> videosById = new HashMap<>();

        for (int start = 0; start < videoIds.size(); start += API_PAGE_SIZE) {
            List<String> batch = videoIds.subList(start, Math.min(start + API_PAGE_SIZE, videoIds.size()));
            JsonNode response = get(uriBuilder -> uriBuilder
                    .path("/videos")
                    .queryParam("part", "snippet,contentDetails,statistics,status")
                    .queryParam("id", String.join(",", batch))
                    .queryParam("maxResults", API_PAGE_SIZE)
                    .queryParam("key", properties.getApiKey())
                    .build());

            JsonNode items = response.path("items");
            if (!items.isArray()) {
                continue;
            }

            for (JsonNode item : items) {
                JsonNode snippet = item.path("snippet");
                JsonNode contentDetails = item.path("contentDetails");
                JsonNode statistics = item.path("statistics");
                JsonNode status = item.path("status");

                YoutubeVideoSnapshot video = new YoutubeVideoSnapshot(
                        requiredText(item, "id"),
                        requiredText(snippet, "title"),
                        snippet.path("description").asText(""),
                        stringList(snippet.path("tags")),
                        bestThumbnail(snippet.path("thumbnails")),
                        Instant.parse(requiredText(snippet, "publishedAt")),
                        Duration.parse(requiredText(contentDetails, "duration")).getSeconds(),
                        nullableLong(statistics, "viewCount"),
                        nullableLong(statistics, "likeCount"),
                        nullableLong(statistics, "commentCount"),
                        status.path("privacyStatus").asText(""),
                        snippet.path("liveBroadcastContent").asText("none"));
                videosById.put(video.videoId(), video);
            }
        }

        return videoIds.stream()
                .map(videosById::get)
                .filter(Objects::nonNull)
                .toList();
    }

    /**
     * Executes one GET request and translates provider/network errors into the
     * YouTube exception hierarchy used by controller advice.
     */
    private JsonNode get(java.util.function.Function<org.springframework.web.util.UriBuilder, java.net.URI> uriFunction) {
        try {
            JsonNode body = restClient.get()
                    .uri(uriFunction)
                    .retrieve()
                    .body(JsonNode.class);
            if (body == null) {
                throw new YoutubeApiException("YouTube Data API returned an empty response");
            }
            return body;
        } catch (RestClientResponseException ex) {
            String body = ex.getResponseBodyAsString();
            if (body.contains("quotaExceeded") || body.contains("dailyLimitExceeded")) {
                throw new YoutubeQuotaExceededException("YouTube Data API quota has been exhausted", ex);
            }
            if (body.contains("commentsDisabled")) {
                throw new YoutubeCommentsDisabledException("Comments are disabled for this YouTube video", ex);
            }
            if (body.contains("videoNotFound") || body.contains("commentNotFound")
                    || body.contains("commentThreadNotFound")) {
                throw new YoutubeResourceNotFoundException("YouTube video or comment was not found", ex);
            }
            if (body.contains("invalidPageToken")) {
                throw new IllegalArgumentException("YouTube rejected the pageToken; restart from the first page", ex);
            }
            throw new YoutubeApiException(
                    "YouTube Data API request failed with HTTP " + ex.getStatusCode().value(),
                    ex);
        } catch (YoutubeApiException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            throw new YoutubeApiException("Could not call the YouTube Data API", ex);
        }
    }

    /** Fails before consuming a request when the YouTube API key is absent. */
    private void requireConfigured() {
        if (!properties.isConfigured()) {
            throw new YoutubeConfigurationException(
                    "youtube.api-key must be configured through YOUTUBE_API_KEY");
        }
    }

    /** Returns a required textual JSON field or reports a malformed provider response. */
    private static String requiredText(JsonNode node, String field) {
        String value = textOrNull(node, field);
        if (!StringUtils.hasText(value)) {
            throw new YoutubeApiException("YouTube Data API response omitted required field: " + field);
        }
        return value;
    }

    /** Returns a textual JSON field, preserving missing and explicit null as {@code null}. */
    private static String textOrNull(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isMissingNode() || value.isNull() ? null : value.asText();
    }

    /** Reads a numeric string while supplying a default for an omitted statistic. */
    private static long longValue(JsonNode node, String field, long defaultValue) {
        Long value = nullableLong(node, field);
        return value == null ? defaultValue : value;
    }

    /** Parses an optional numeric statistic and rejects malformed non-empty values. */
    private static Long nullableLong(JsonNode node, String field) {
        String value = textOrNull(node, field);
        if (!StringUtils.hasText(value)) {
            return null;
        }
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException ex) {
            throw new YoutubeApiException("Invalid numeric YouTube field: " + field, ex);
        }
    }

    /** Copies a JSON string array into an immutable Java list. */
    private static List<String> stringList(JsonNode node) {
        if (!node.isArray()) {
            return List.of();
        }
        List<String> values = new ArrayList<>();
        node.forEach(value -> values.add(value.asText()));
        return List.copyOf(values);
    }

    /** Selects the highest-resolution thumbnail URL available in the response. */
    private static String bestThumbnail(JsonNode thumbnails) {
        for (String quality : List.of("maxres", "standard", "high", "medium", "default")) {
            String url = textOrNull(thumbnails.path(quality), "url");
            if (StringUtils.hasText(url)) {
                return url;
            }
        }
        return null;
    }
}
