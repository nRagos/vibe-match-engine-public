package com.vibematch.controller;

import com.vibematch.dto.youtube.YoutubeAnalysisResponse;
import com.vibematch.dto.youtube.YoutubeBatchAnalysisResponse;
import com.vibematch.service.youtube.YoutubeCandidateBatchAnalysisService;
import com.vibematch.service.youtube.YoutubeCandidateQueryService;
import com.vibematch.service.youtube.YoutubeChannelSyncService;
import com.vibematch.service.youtube.YoutubeCommentService;
import com.vibematch.service.youtube.YoutubeStreamingAnalysisService;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class YoutubeControllerTest {

    @Test
    void singleCandidateEndpointUsesTheChronologicalBatchCoordinator() {
        YoutubeCandidateBatchAnalysisService batchAnalysisService =
                mock(YoutubeCandidateBatchAnalysisService.class);
        YoutubeController controller = new YoutubeController(
                mock(YoutubeChannelSyncService.class),
                mock(YoutubeCandidateQueryService.class),
                batchAnalysisService,
                mock(YoutubeStreamingAnalysisService.class),
                mock(YoutubeCommentService.class));
        UUID candidateId = UUID.randomUUID();
        YoutubeAnalysisResponse latestAnalysis = mock(YoutubeAnalysisResponse.class);
        when(batchAnalysisService.analyse(List.of(candidateId)))
                .thenReturn(new YoutubeBatchAnalysisResponse(
                        1,
                        List.of(latestAnalysis),
                        latestAnalysis));

        YoutubeAnalysisResponse response = controller.analyseCandidate(candidateId, false);

        assertSame(latestAnalysis, response);
        verify(batchAnalysisService).analyse(List.of(candidateId));
    }
}
