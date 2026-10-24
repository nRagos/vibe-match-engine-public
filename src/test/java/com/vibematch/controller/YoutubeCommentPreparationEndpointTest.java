package com.vibematch.controller;

import com.vibematch.dto.youtube.YoutubeCommentPreparationStatus;
import com.vibematch.service.youtube.*;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.UUID;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class YoutubeCommentPreparationEndpointTest {
    @Test
    void statusIsMetadataOnlyAndPreparationIsAccepted() throws Exception {
        var service = mock(YoutubeCommentPreparationService.class);
        UUID candidate = UUID.randomUUID();
        when(service.status(candidate)).thenReturn(YoutubeCommentPreparationStatus.empty(candidate));
        when(service.prepare(candidate)).thenReturn(YoutubeCommentPreparationStatus.empty(candidate));
        var mvc = MockMvcBuilders.standaloneSetup(new YoutubeCommentPreparationController(service))
                .setControllerAdvice(new YoutubeControllerAdvice()).build();
        String base = "/api/v1/youtube/short-candidates/" + candidate + "/comments";
        mvc.perform(get(base + "/status")).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("NOT_STARTED"))
                .andExpect(jsonPath("$.comments").doesNotExist());
        mvc.perform(post(base + "/prepare")).andExpect(status().isAccepted());
        when(service.prepare(candidate)).thenThrow(new YoutubeCommentPreparationBusyException());
        mvc.perform(post(base + "/prepare")).andExpect(status().isTooManyRequests())
                .andExpect(content().contentType("application/problem+json"));
        mvc.perform(get("/api/v1/youtube/short-candidates/not-a-uuid/comments/status"))
                .andExpect(status().isBadRequest());
    }
}
