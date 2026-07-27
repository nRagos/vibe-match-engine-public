package com.vibematch.service.youtube;

import com.vibematch.dto.gemini.YoutubeVideoEmotionAnalysisResult;
import com.vibematch.dto.youtube.YoutubeAnalysisResponse;
import com.vibematch.service.GeminiYoutubeVideoAnalysisService;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
public class YoutubeCandidateAnalysisService {

    private final YoutubeAnalysisPersistenceService persistenceService;
    private final GeminiYoutubeVideoAnalysisService geminiAnalysisService;

    public YoutubeCandidateAnalysisService(
            YoutubeAnalysisPersistenceService persistenceService,
            GeminiYoutubeVideoAnalysisService geminiAnalysisService) {
        this.persistenceService = persistenceService;
        this.geminiAnalysisService = geminiAnalysisService;
    }

    public YoutubeAnalysisResponse analyse(UUID candidateId) {
        YoutubeAnalysisClaim claim = persistenceService.claim(candidateId);
        if (claim.alreadyAnalysed()) {
            return persistenceService.getCompletedResult(candidateId);
        }

        try {
            YoutubeVideoEmotionAnalysisResult result =
                    geminiAnalysisService.analyse(candidateId, claim.watchUrl());
            return persistenceService.complete(candidateId, result);
        } catch (RuntimeException failure) {
            try {
                persistenceService.markFailed(candidateId, failure);
            } catch (RuntimeException persistenceFailure) {
                failure.addSuppressed(persistenceFailure);
            }
            throw failure;
        }
    }
}
