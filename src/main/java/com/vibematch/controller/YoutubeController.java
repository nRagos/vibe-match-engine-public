package com.vibematch.controller;

import com.vibematch.dto.youtube.PagedResponse;
import com.vibematch.dto.youtube.YoutubeAnalysisResponse;
import com.vibematch.dto.youtube.YoutubeChannelSyncRequest;
import com.vibematch.dto.youtube.YoutubeChannelSyncResponse;
import com.vibematch.dto.youtube.YoutubeShortCandidateResponse;
import com.vibematch.model.enums.YoutubeShortConfidence;
import com.vibematch.service.youtube.YoutubeCandidateAnalysisService;
import com.vibematch.service.youtube.YoutubeCandidateQueryService;
import com.vibematch.service.youtube.YoutubeChannelSyncService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/youtube")
@CrossOrigin(origins = {"http://localhost:5173", "http://localhost:3000"})
public class YoutubeController {

    private final YoutubeChannelSyncService channelSyncService;
    private final YoutubeCandidateQueryService candidateQueryService;
    private final YoutubeCandidateAnalysisService candidateAnalysisService;

    public YoutubeController(
            YoutubeChannelSyncService channelSyncService,
            YoutubeCandidateQueryService candidateQueryService,
            YoutubeCandidateAnalysisService candidateAnalysisService) {
        this.channelSyncService = channelSyncService;
        this.candidateQueryService = candidateQueryService;
        this.candidateAnalysisService = candidateAnalysisService;
    }

    @PostMapping("/channels/sync")
    public YoutubeChannelSyncResponse syncChannel(
            @Valid @RequestBody YoutubeChannelSyncRequest request) {
        return channelSyncService.sync(request);
    }

    @GetMapping("/accounts/{accountId}/short-candidates")
    public PagedResponse<YoutubeShortCandidateResponse> listCandidates(
            @PathVariable UUID accountId,
            @RequestParam(defaultValue = "MEDIUM") YoutubeShortConfidence minConfidence,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return candidateQueryService.list(accountId, minConfidence, page, size);
    }

    @GetMapping("/short-candidates/{candidateId}")
    public YoutubeShortCandidateResponse getCandidate(@PathVariable UUID candidateId) {
        return candidateQueryService.get(candidateId);
    }

    @PostMapping("/short-candidates/{candidateId}/analyse")
    public YoutubeAnalysisResponse analyseCandidate(@PathVariable UUID candidateId) {
        return candidateAnalysisService.analyse(candidateId);
    }
}
