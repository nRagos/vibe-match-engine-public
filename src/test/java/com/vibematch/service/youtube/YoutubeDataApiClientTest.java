package com.vibematch.service.youtube;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.vibematch.config.YoutubeApiProperties;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class YoutubeDataApiClientTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void scansOneHundredUploadsUsingTwoPlaylistAndTwoVideoBatches() throws Exception {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        YoutubeApiProperties properties = new YoutubeApiProperties();
        properties.setApiKey("test-key");
        properties.setBaseUrl("https://youtube.test");
        YoutubeDataApiClient client = new YoutubeDataApiClient(builder.baseUrl(properties.getBaseUrl()).build(), properties);

        server.expect(request -> {
                    var uri = request.getURI();
                    assertEquals("/channels", uri.getPath());
                    assertEquals("creator", query(uri.getQuery(), "forHandle"));
                })
                .andRespond(withSuccess(channelResponse(), MediaType.APPLICATION_JSON));

        List<String> firstIds = ids(0, 50);
        List<String> secondIds = ids(50, 100);
        List<String> reversedFirstIds = new ArrayList<>(firstIds);
        Collections.reverse(reversedFirstIds);
        server.expect(request -> {
                    var uri = request.getURI();
                    assertEquals("/playlistItems", uri.getPath());
                    assertEquals("50", query(uri.getQuery(), "maxResults"));
                })
                .andRespond(withSuccess(
                        playlistResponse(firstIds, "page-two"),
                        MediaType.APPLICATION_JSON));
        server.expect(request -> {
                    var uri = request.getURI();
                    assertEquals("/playlistItems", uri.getPath());
                    assertEquals("page-two", query(uri.getQuery(), "pageToken"));
                })
                .andRespond(withSuccess(
                        playlistResponse(secondIds, null),
                        MediaType.APPLICATION_JSON));

        server.expect(request -> {
                    var uri = request.getURI();
                    assertEquals("/videos", uri.getPath());
                    assertEquals(50, query(uri.getQuery(), "id").split(",").length);
                })
                .andRespond(withSuccess(videoResponse(reversedFirstIds), MediaType.APPLICATION_JSON));
        server.expect(request -> {
                    var uri = request.getURI();
                    assertEquals("/videos", uri.getPath());
                    assertEquals(50, query(uri.getQuery(), "id").split(",").length);
                })
                .andRespond(withSuccess(videoResponse(secondIds), MediaType.APPLICATION_JSON));

        YoutubeChannelScan scan = client.scanChannel("creator", 100);

        assertEquals("UC-test-channel", scan.channel().channelId());
        assertEquals(100, scan.videos().size());
        assertEquals("video-0", scan.videos().getFirst().videoId());
        assertEquals("video-99", scan.videos().getLast().videoId());
        assertEquals(90, scan.videos().get(0).durationSeconds());
        server.verify();
    }

    private String channelResponse() throws Exception {
        ObjectNode root = objectMapper.createObjectNode();
        ObjectNode item = root.putArray("items").addObject();
        item.put("id", "UC-test-channel");
        ObjectNode snippet = item.putObject("snippet");
        snippet.put("title", "Creator");
        snippet.put("customUrl", "@creator");
        snippet.putObject("thumbnails").putObject("high").put("url", "https://img.test/channel.jpg");
        item.putObject("contentDetails")
                .putObject("relatedPlaylists")
                .put("uploads", "UU-test");
        ObjectNode statistics = item.putObject("statistics");
        statistics.put("subscriberCount", "1234");
        statistics.put("hiddenSubscriberCount", false);
        statistics.put("viewCount", "9999");
        statistics.put("videoCount", "100");
        return objectMapper.writeValueAsString(root);
    }

    private String playlistResponse(List<String> ids, String nextPageToken) throws Exception {
        ObjectNode root = objectMapper.createObjectNode();
        ArrayNode items = root.putArray("items");
        ids.forEach(id -> items.addObject().putObject("contentDetails").put("videoId", id));
        if (nextPageToken != null) {
            root.put("nextPageToken", nextPageToken);
        }
        return objectMapper.writeValueAsString(root);
    }

    private String videoResponse(List<String> ids) throws Exception {
        ObjectNode root = objectMapper.createObjectNode();
        ArrayNode items = root.putArray("items");
        for (String id : ids) {
            ObjectNode item = items.addObject();
            item.put("id", id);
            ObjectNode snippet = item.putObject("snippet");
            snippet.put("title", "Video " + id);
            snippet.put("description", "#shorts");
            snippet.put("publishedAt", "2026-01-01T00:00:00Z");
            snippet.put("liveBroadcastContent", "none");
            snippet.putArray("tags").add("shorts");
            snippet.putObject("thumbnails").putObject("high").put("url", "https://img.test/" + id);
            item.putObject("contentDetails").put("duration", "PT1M30S");
            ObjectNode statistics = item.putObject("statistics");
            statistics.put("viewCount", "100");
            statistics.put("likeCount", "10");
            statistics.put("commentCount", "2");
            item.putObject("status").put("privacyStatus", "public");
        }
        return objectMapper.writeValueAsString(root);
    }

    private List<String> ids(int start, int end) {
        List<String> ids = new ArrayList<>();
        for (int i = start; i < end; i++) {
            ids.add("video-" + i);
        }
        return ids;
    }

    private String query(String rawQuery, String name) {
        for (String pair : rawQuery.split("&")) {
            String[] parts = pair.split("=", 2);
            if (parts[0].equals(name)) {
                return java.net.URLDecoder.decode(
                        parts.length > 1 ? parts[1] : "",
                        java.nio.charset.StandardCharsets.UTF_8);
            }
        }
        return null;
    }
}
