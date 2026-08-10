package com.vibematch.service.youtube;

import com.vibematch.dto.gemini.YoutubeVideoEmotionAnalysisResult;
import com.vibematch.dto.youtube.YoutubeAnalysisResponse;
import com.vibematch.service.GeminiYoutubeVideoAnalysisService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.UUID;

/**
 * Coordinates Gemini analysis for one persisted YouTube Shorts candidate.
 * <p>
 * Work is serialised per creator so candidate state transitions and profile
 * updates cannot interleave. Completed candidates are idempotent: their stored
 * result is returned without a second provider call or profile update.
 * </p>
 *
 * @author Gabriel Chetty
 * @version 2.0
 * @since 2026-08-09
 */
@Service
public class YoutubeCandidateAnalysisService {

    private final YoutubeAnalysisPersistenceService persistenceService;
    private final GeminiYoutubeVideoAnalysisService geminiAnalysisService;
    private final YoutubeCreatorAnalysisLockRegistry lockRegistry;

    /**
     * Creates the shared application service.
     *
     * @param persistenceService candidate state and profile persistence boundary
     * @param geminiAnalysisService provider client for public YouTube URL analysis
     * @param lockRegistry shared per-creator lock registry
     */
    @Autowired
    public YoutubeCandidateAnalysisService(
            YoutubeAnalysisPersistenceService persistenceService,
            GeminiYoutubeVideoAnalysisService geminiAnalysisService,
            YoutubeCreatorAnalysisLockRegistry lockRegistry) {
        this.persistenceService = persistenceService;
        this.geminiAnalysisService = geminiAnalysisService;
        this.lockRegistry = lockRegistry;
    }

    /**
     * Creates an independently locked service, primarily for isolated use and tests.
     *
     * @param persistenceService candidate state and profile persistence boundary
     * @param geminiAnalysisService provider client for public YouTube URL analysis
     */
    public YoutubeCandidateAnalysisService(
            YoutubeAnalysisPersistenceService persistenceService,
            GeminiYoutubeVideoAnalysisService geminiAnalysisService) {
        this(
                persistenceService,
                geminiAnalysisService,
                new YoutubeCreatorAnalysisLockRegistry());
    }

    /**
     * Analyses a candidate or returns its previously completed result.
     *
     * @param candidateId identifier of the candidate to analyse
     * @return persisted content scores and the refreshed creator profile
     * @throws YoutubeCandidateNotFoundException if the candidate does not exist
     * @throws YoutubeConflictException if its state cannot be claimed for analysis
     */
    public YoutubeAnalysisResponse analyse(UUID candidateId) {
        UUID creatorId = persistenceService.getCreatorId(candidateId);
        return lockRegistry.withCreatorLock(creatorId, () -> analyseWithLock(candidateId));
    }

    /**
     * Returns an existing completed result under the same creator lock used by writes.
     *
     * @param candidateId identifier of an analysed candidate
     * @return stored analysis and current creator profile
     */
    public YoutubeAnalysisResponse getCompletedResult(UUID candidateId) {
        UUID creatorId = persistenceService.getCreatorId(candidateId);
        return lockRegistry.withCreatorLock(
                creatorId,
                () -> persistenceService.getCompletedResult(candidateId));
    }

    /** Owns the claim-call-complete state machine while the creator lock is held. */
    private YoutubeAnalysisResponse analyseWithLock(UUID candidateId) {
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
                // Preserve the provider failure as the primary error while retaining any
                // secondary state-transition failure for diagnostics.
                failure.addSuppressed(persistenceFailure);
            }
            throw failure;
        }
    }
}
