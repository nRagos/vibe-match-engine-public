package com.vibematch.controller;

import com.vibematch.service.youtube.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;
import java.util.List;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class YoutubeCommentEndpointTest {
    private static final String VIDEO_ID = "dQw4w9WgXcQ";
    private YoutubeDataApiClient client;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        client = mock(YoutubeDataApiClient.class);
        YoutubeController controller = new YoutubeController(
                mock(YoutubeChannelSyncService.class), mock(YoutubeCandidateQueryService.class),
                mock(YoutubeCandidateBatchAnalysisService.class), mock(YoutubeStreamingAnalysisService.class),
                new YoutubeCommentService(client));
        var converter = new MappingJackson2HttpMessageConverter();
        converter.getObjectMapper().disable(com.fasterxml.jackson.databind.SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        mvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new YoutubeControllerAdvice())
                .setMessageConverters(converter)
                .build();
    }

    @Test
    void returnsCommentJsonWithDefaultPageSizeAndPlainText() throws Exception {
        YoutubeCommentSnapshot comment = new YoutubeCommentSnapshot("parent", VIDEO_ID, null,
                "Love this 💛", "Viewer", "UC-viewer", 12,
                Instant.parse("2026-10-01T12:00:00Z"), Instant.parse("2026-10-02T12:00:00Z"), 8);
        when(client.fetchComments(VIDEO_ID, 100, null))
                .thenReturn(new YoutubeCommentPage(List.of(comment), "next-token"));

        mvc.perform(get("/api/v1/youtube/videos/{videoId}/comments", VIDEO_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.comments[0].commentId").value("parent"))
                .andExpect(jsonPath("$.comments[0].videoId").value(VIDEO_ID))
                .andExpect(jsonPath("$.comments[0].text").value("Love this 💛"))
                .andExpect(jsonPath("$.comments[0].publishedAt").value("2026-10-01T12:00:00Z"))
                .andExpect(jsonPath("$.comments[0].replyCount").value(8))
                .andExpect(jsonPath("$.nextPageToken").value("next-token"));
        verify(client).fetchComments(VIDEO_ID, 100, null);
    }

    @Test
    void replyRouteForwardsPaginationAndReturnsEmptyResults() throws Exception {
        when(client.fetchCommentReplies("parent", 20, "next-token"))
                .thenReturn(new YoutubeCommentPage(List.of(), null));
        mvc.perform(get("/api/v1/youtube/comments/parent/replies")
                        .param("maxResults", "20").param("pageToken", "next-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.comments").isEmpty())
                .andExpect(jsonPath("$.nextPageToken").isEmpty());
        verify(client).fetchCommentReplies("parent", 20, "next-token");
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "101", "not-a-number"})
    void rejectsInvalidPageSizesWithHttp400(String size) throws Exception {
        mvc.perform(get("/api/v1/youtube/videos/{videoId}/comments", VIDEO_ID).param("maxResults", size))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType("application/problem+json"))
                .andExpect(jsonPath("$.status").value(400));
        verifyNoInteractions(client);
    }

    @Test
    void invalidVideoIdReturnsHttp400WithoutProviderCall() throws Exception {
        mvc.perform(get("/api/v1/youtube/videos/bad/comments"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("videoId must be an 11-character YouTube video ID"));
        verifyNoInteractions(client);
    }

    @Test
    void providerFailuresUseTheExistingProblemDetailContract() throws Exception {
        RuntimeException[] failures = {
                new YoutubeCommentsDisabledException("Comments disabled", null),
                new YoutubeResourceNotFoundException("Video unavailable", null),
                new YoutubeQuotaExceededException("Quota exhausted", null),
                new YoutubeConfigurationException("API key missing"),
                new YoutubeApiException("Provider failure"),
                new IllegalArgumentException("Invalid page token")
        };
        int[] statuses = {403, 404, 429, 503, 502, 400};
        for (int i = 0; i < failures.length; i++) {
            doThrow(failures[i]).when(client).fetchComments(VIDEO_ID, 100, null);
            mvc.perform(get("/api/v1/youtube/videos/{videoId}/comments", VIDEO_ID))
                    .andExpect(status().is(statuses[i]))
                    .andExpect(content().contentType("application/problem+json"))
                    .andExpect(jsonPath("$.status").value(statuses[i]))
                    .andExpect(jsonPath("$.detail").value(failures[i].getMessage()));
        }
    }
}
