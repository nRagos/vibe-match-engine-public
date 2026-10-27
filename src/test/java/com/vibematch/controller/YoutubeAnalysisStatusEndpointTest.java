package com.vibematch.controller;

import com.vibematch.dto.youtube.YoutubeAnalysisStatusResponse;
import com.vibematch.service.youtube.*;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class YoutubeAnalysisStatusEndpointTest {
    @Test void recoveryReadsSavedStateWithoutStartingProviderWork() throws Exception {
        var persistence = mock(YoutubeAnalysisPersistenceService.class);
        var batch = mock(YoutubeCandidateBatchAnalysisService.class);
        var streaming = mock(YoutubeStreamingAnalysisService.class);
        var individual = mock(YoutubeCandidateAnalysisService.class);
        var controller = new YoutubeController(mock(YoutubeChannelSyncService.class), mock(YoutubeCandidateQueryService.class),
                batch, streaming, mock(YoutubeCommentService.class));
        ReflectionTestUtils.setField(controller, "analysisPersistence", persistence);
        ReflectionTestUtils.setField(controller, "individualAnalysis", individual);
        UUID id = UUID.randomUUID();
        when(persistence.analysisStatus(id)).thenReturn(new YoutubeAnalysisStatusResponse(id, "ANALYSING", Instant.now(), null, null));
        MockMvcBuilders.standaloneSetup(controller).build()
                .perform(get("/api/v1/youtube/short-candidates/{id}/analysis", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.candidateId").value(id.toString()))
                .andExpect(jsonPath("$.analysisState").value("ANALYSING"))
                .andExpect(jsonPath("$.result").isEmpty());
        verify(persistence).analysisStatus(id);
        verifyNoInteractions(batch, streaming, individual);
    }
    @Test void progressStreamDisablesProxyBufferingAndCaching() {
        var streaming = mock(YoutubeStreamingAnalysisService.class);
        var controller = new YoutubeController(mock(YoutubeChannelSyncService.class), mock(YoutubeCandidateQueryService.class),
                mock(YoutubeCandidateBatchAnalysisService.class), streaming, mock(YoutubeCommentService.class));
        UUID id = UUID.randomUUID();
        var response = controller.analyseStream(id, false);
        org.junit.jupiter.api.Assertions.assertEquals("no-cache, no-transform", response.getHeaders().getFirst("Cache-Control"));
        org.junit.jupiter.api.Assertions.assertEquals("no", response.getHeaders().getFirst("X-Accel-Buffering"));
        verify(streaming).start(id, response.getBody(), false);
    }
}
