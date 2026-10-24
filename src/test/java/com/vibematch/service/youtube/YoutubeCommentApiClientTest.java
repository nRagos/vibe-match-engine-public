package com.vibematch.service.youtube;

import com.vibematch.config.YoutubeApiProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class YoutubeCommentApiClientTest {
    private static final String VIDEO_ID = "dQw4w9WgXcQ";
    private static final String COMMENT = """
            {
              "id": "comment-one",
              "snippet": {
                "videoId": "dQw4w9WgXcQ",
                "textDisplay": "I love this 💛 & I cried!",
                "authorDisplayName": "Viewer",
                "authorChannelId": {"value": "UC-viewer"},
                "likeCount": 12,
                "publishedAt": "2026-10-01T12:00:00Z",
                "updatedAt": "2026-10-02T12:00:00Z"
              }
            }
            """;

    private YoutubeApiProperties properties;
    private MockRestServiceServer server;
    private YoutubeDataApiClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        properties = new YoutubeApiProperties();
        properties.setApiKey("test-key");
        properties.setBaseUrl("https://youtube.test");
        client = new YoutubeDataApiClient(builder.baseUrl(properties.getBaseUrl()).build(), properties);
    }

    @Test
    void extractsPlainTextAndMetadataAndContinuesUsingAnOpaqueToken() {
        String token = "next+/=&?page";
        server.expect(request -> {
            URI uri = request.getURI();
            assertEquals("/commentThreads", uri.getPath());
            assertEquals("snippet", query(uri, "part"));
            assertEquals(VIDEO_ID, query(uri, "videoId"));
            assertEquals("100", query(uri, "maxResults"));
            assertEquals("plainText", query(uri, "textFormat"));
            assertEquals("time", query(uri, "order"));
            assertEquals("test-key", query(uri, "key"));
            assertNull(query(uri, "pageToken"));
        }).andRespond(withSuccess(threadPage(COMMENT, token), MediaType.APPLICATION_JSON));
        server.expect(request -> {
            assertEquals(token, query(request.getURI(), "pageToken"));
            assertEquals("100", query(request.getURI(), "maxResults"));
        }).andRespond(withSuccess(threadPage(COMMENT.replace("comment-one", "comment-two"), null),
                MediaType.APPLICATION_JSON));

        YoutubeCommentPage first = client.fetchComments(VIDEO_ID, 100, null);
        YoutubeCommentSnapshot comment = first.comments().getFirst();
        assertEquals("comment-one", comment.commentId());
        assertEquals(VIDEO_ID, comment.videoId());
        assertNull(comment.parentId());
        assertEquals("I love this 💛 & I cried!", comment.text());
        assertEquals("Viewer", comment.authorDisplayName());
        assertEquals("UC-viewer", comment.authorChannelId());
        assertEquals(12, comment.likeCount());
        assertEquals(Instant.parse("2026-10-01T12:00:00Z"), comment.publishedAt());
        assertEquals(Instant.parse("2026-10-02T12:00:00Z"), comment.updatedAt());
        assertEquals(8, comment.replyCount());
        assertEquals(token, first.nextPageToken());

        YoutubeCommentPage second = client.fetchComments(VIDEO_ID, 100, first.nextPageToken());
        assertEquals("comment-two", second.comments().getFirst().commentId());
        assertNull(second.nextPageToken());
        server.verify();
    }

    @Test
    void retrievesAndPagesRepliesThroughTheCommentsEndpoint() {
        String reply = COMMENT.replace("\"id\": \"comment-one\"", "\"id\": \"reply-one\"");
        server.expect(request -> {
            assertEquals("/comments", request.getURI().getPath());
            assertEquals("snippet", query(request.getURI(), "part"));
            assertEquals("comment-one", query(request.getURI(), "parentId"));
            assertEquals("1", query(request.getURI(), "maxResults"));
            assertEquals("plainText", query(request.getURI(), "textFormat"));
            assertEquals("test-key", query(request.getURI(), "key"));
            assertNull(query(request.getURI(), "pageToken"));
            assertNull(query(request.getURI(), "videoId"));
        }).andRespond(withSuccess("{\"items\":[" + reply + "],\"nextPageToken\":\"reply-next\"}",
                MediaType.APPLICATION_JSON));
        server.expect(request -> {
            assertEquals("comment-one", query(request.getURI(), "parentId"));
            assertEquals("reply-next", query(request.getURI(), "pageToken"));
        }).andRespond(withSuccess("{\"items\":[" + COMMENT.replace("comment-one", "reply-two") + "]}",
                MediaType.APPLICATION_JSON));

        YoutubeCommentPage first = client.fetchCommentReplies("comment-one", 1, null);
        assertEquals("reply-one", first.comments().getFirst().commentId());
        assertEquals("comment-one", first.comments().getFirst().parentId());
        assertEquals(0, first.comments().getFirst().replyCount());
        YoutubeCommentPage second = client.fetchCommentReplies("comment-one", 1, first.nextPageToken());
        assertEquals("reply-two", second.comments().getFirst().commentId());
        assertNull(second.nextPageToken());
        server.verify();
    }

    @Test
    void prefersOriginalTextAndAllowsMissingAuthorMetadata() {
        String comment = COMMENT
                .replace("\"authorDisplayName\": \"Viewer\",", "")
                .replace("\"authorChannelId\": {\"value\": \"UC-viewer\"},", "")
                .replace("\"textDisplay\":", "\"textOriginal\": \"Original feeling 😢\", \"textDisplay\":");
        server.expect(request -> {}).andRespond(withSuccess(threadPage(comment, null), MediaType.APPLICATION_JSON));

        YoutubeCommentSnapshot result = client.fetchComments(VIDEO_ID, 100, null).comments().getFirst();
        assertEquals("Original feeling 😢", result.text());
        assertNull(result.authorDisplayName());
        assertNull(result.authorChannelId());
        server.verify();
    }

    @Test
    void emptyCommentsAndRepliesAreSuccessfulEmptyPages() {
        server.expect(request -> {}).andRespond(withSuccess("{\"items\":[]}", MediaType.APPLICATION_JSON));
        server.expect(request -> {}).andRespond(withSuccess("{\"items\":[]}", MediaType.APPLICATION_JSON));

        YoutubeCommentPage comments = client.fetchComments(VIDEO_ID, 100, null);
        YoutubeCommentPage replies = client.fetchCommentReplies("comment-one", 100, null);
        assertTrue(comments.comments().isEmpty());
        assertNull(comments.nextPageToken());
        assertTrue(replies.comments().isEmpty());
        assertNull(replies.nextPageToken());
        server.verify();
    }

    @Test
    void replyCanOmitVideoIdWithoutLosingParentAssociation() {
        String reply = COMMENT.replace("\"videoId\": \"dQw4w9WgXcQ\",", "");
        server.expect(request -> {}).andRespond(withSuccess("{\"items\":[" + reply + "]}", MediaType.APPLICATION_JSON));
        YoutubeCommentSnapshot result = client.fetchCommentReplies("parent", 100, null).comments().getFirst();
        assertNull(result.videoId());
        assertEquals("parent", result.parentId());
        server.verify();
    }

    @Test
    void missingApiKeyFailsBeforeMakingARequest() {
        properties.setApiKey(" ");
        assertThrows(YoutubeConfigurationException.class, () -> client.fetchComments(VIDEO_ID, 100, null));
        assertThrows(YoutubeConfigurationException.class, () -> client.fetchCommentReplies("parent", 100, null));
        server.verify();
    }

    @ParameterizedTest
    @CsvSource({
            "403, commentsDisabled, YoutubeCommentsDisabledException",
            "404, videoNotFound, YoutubeResourceNotFoundException",
            "404, commentNotFound, YoutubeResourceNotFoundException",
            "403, quotaExceeded, YoutubeQuotaExceededException",
            "403, dailyLimitExceeded, YoutubeQuotaExceededException",
            "400, invalidPageToken, IllegalArgumentException",
            "403, forbidden, YoutubeApiException",
            "500, backendError, YoutubeApiException"
    })
    void translatesProviderErrors(int status, String reason, String exceptionName) {
        server.expect(request -> {}).andRespond(withStatus(HttpStatus.valueOf(status))
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"error\":{\"errors\":[{\"reason\":\"" + reason + "\"}]}}"));

        RuntimeException exception = assertThrows(RuntimeException.class,
                () -> client.fetchComments(VIDEO_ID, 100, "token"));
        assertEquals(exceptionName, exception.getClass().getSimpleName());
        assertNotNull(exception.getCause());
        assertFalse(exception.getMessage().contains("test-key"));
        server.verify();
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"items\":null}", "{\"items\":[{}]}", "not-json"})
    void malformedResponsesFailInsteadOfMasqueradingAsEmptyResults(String body) {
        server.expect(request -> {}).andRespond(withSuccess(body, MediaType.APPLICATION_JSON));
        assertThrows(YoutubeApiException.class, () -> client.fetchComments(VIDEO_ID, 100, null));
        server.verify();
    }

    @Test
    void invalidTimestampIsReportedAsAProviderError() {
        server.expect(request -> {}).andRespond(withSuccess(
                threadPage(COMMENT.replace("2026-10-01T12:00:00Z", "invalid-time"), null),
                MediaType.APPLICATION_JSON));
        assertThrows(YoutubeApiException.class, () -> client.fetchComments(VIDEO_ID, 100, null));
        server.verify();
    }

    private static String threadPage(String comment, String token) {
        return "{\"items\":[{\"snippet\":{\"topLevelComment\":" + comment + ",\"totalReplyCount\":8}}]"
                + (token == null ? "" : ",\"nextPageToken\":\"" + token + "\"") + "}";
    }

    private static String query(URI uri, String name) {
        for (String pair : uri.getRawQuery().split("&")) {
            String[] parts = pair.split("=", 2);
            if (parts[0].equals(name)) {
                return URLDecoder.decode(parts.length > 1 ? parts[1] : "", StandardCharsets.UTF_8);
            }
        }
        return null;
    }
}
