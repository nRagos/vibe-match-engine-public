package com.vibematch.service.youtube;

import com.vibematch.dto.ContentEmotionOutput;
import com.vibematch.dto.gemini.YoutubeVideoEmotionAnalysisResult;
import com.vibematch.dto.youtube.YoutubeAnalysisResponse;
import com.vibematch.service.GeminiYoutubeVideoAnalysisService;
import com.vibematch.service.ImentivAudioEmotionService;
import com.vibematch.service.ImentivTextEmotionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;

import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Coordinates Gemini analysis for one persisted YouTube Shorts candidate.
 * <p>
 * Work is serialised per creator so candidate state transitions and profile
 * updates cannot interleave. Completed candidates are idempotent: their stored
 * result is returned without a second provider call or profile update.
 * </p>
 * <p>
 * When an enabled {@link ImentivAudioEmotionService} is available, its result is folded
 * into the same completion as an additional audio signal for the content item. A failed
 * or disabled Imentiv call never fails the overall analysis - Gemini's result alone is
 * still a valid outcome. Likewise a failed Gemini call falls back to the Imentiv signals
 * alone; the analysis only fails when no provider produced a result.
 * </p>
 * <p>
 * Gemini is not waited on once the Imentiv audio and text analyses have both finished and
 * at least one produced a signal; a Gemini result arriving afterwards is discarded.
 * </p>
 * <p>
 * Text analysis runs on the video's transcript from {@link YoutubeTranscriptService},
 * in parallel with Gemini and Imentiv audio, so it does not depend on Gemini succeeding.
 * </p>
 *
 * @author Gabriel Chetty
 * @version 2.0
 * @since 2026-08-09
 */
@Service
public class YoutubeCandidateAnalysisService {

    private static final Logger log = LoggerFactory.getLogger(YoutubeCandidateAnalysisService.class);

    private final YoutubeAnalysisPersistenceService persistenceService;
    private final GeminiYoutubeVideoAnalysisService geminiAnalysisService;
    private final YoutubeCreatorAnalysisLockRegistry lockRegistry;
    private final ImentivAudioEmotionService imentivAudioService;
    private final ImentivTextEmotionService imentivTextService;
    private final YoutubeTranscriptService transcriptService;
    private final YoutubeCommentPreparationService commentPreparation;

    /**
     * Creates the service without starting comment collection after each analysis.
     *
     * @param persistenceService candidate state and profile persistence boundary
     * @param geminiAnalysisService provider client for public YouTube URL analysis
     * @param lockRegistry shared per-creator lock registry
     * @param imentivAudioService optional Imentiv audio analysis service, or {@code null} when disabled
     * @param imentivTextService optional Imentiv text analysis service, or {@code null} when disabled
     * @param transcriptService optional transcript source for text analysis, or {@code null} when disabled
     */
    public YoutubeCandidateAnalysisService(
            YoutubeAnalysisPersistenceService persistenceService,
            GeminiYoutubeVideoAnalysisService geminiAnalysisService,
            YoutubeCreatorAnalysisLockRegistry lockRegistry,
            @Nullable ImentivAudioEmotionService imentivAudioService,
            @Nullable ImentivTextEmotionService imentivTextService,
            @Nullable YoutubeTranscriptService transcriptService) {
        this(persistenceService, geminiAnalysisService, lockRegistry,
                imentivAudioService, imentivTextService, transcriptService, null);
    }

    /**
     * Creates the shared application service.
     *
     * @param commentPreparation optional comment collection started after each completed analysis
     *        for the audience insight, or {@code null} to skip it
     */
    @Autowired
    public YoutubeCandidateAnalysisService(
            YoutubeAnalysisPersistenceService persistenceService,
            GeminiYoutubeVideoAnalysisService geminiAnalysisService,
            YoutubeCreatorAnalysisLockRegistry lockRegistry,
            @Nullable ImentivAudioEmotionService imentivAudioService,
            @Nullable ImentivTextEmotionService imentivTextService,
            @Nullable YoutubeTranscriptService transcriptService,
            @Nullable YoutubeCommentPreparationService commentPreparation) {
        this.persistenceService = persistenceService;
        this.geminiAnalysisService = geminiAnalysisService;
        this.lockRegistry = lockRegistry;
        this.imentivAudioService = imentivAudioService;
        this.imentivTextService = imentivTextService;
        this.transcriptService = transcriptService;
        this.commentPreparation = commentPreparation;
    }

    /**
     * Creates an independently locked service without Imentiv analysis, primarily
     * for isolated use and tests.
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
                new YoutubeCreatorAnalysisLockRegistry(),
                null,
                null,
                null);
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

    /** Reports whether an enabled Imentiv audio service is available to call. */
    private boolean isImentivEnabled() {
        return imentivAudioService != null && imentivAudioService.isEnabled();
    }

    /** Reports whether an enabled Imentiv text service is available to call. */
    private boolean isImentivTextEnabled() {
        return imentivTextService != null && imentivTextService.isEnabled();
    }

    private boolean isTranscriptEnabled() {
        return transcriptService != null && transcriptService.isEnabled();
    }

    /** Owns the claim-call-complete state machine while the creator lock is held. */
    private YoutubeAnalysisResponse analyseWithLock(UUID candidateId) {
        YoutubeAnalysisClaim claim = persistenceService.claim(candidateId);
        if (claim.alreadyAnalysed()) {
            return persistenceService.getCompletedResult(candidateId);
        }

        AtomicReference<RuntimeException> geminiFailure = new AtomicReference<>();
        // Whoever sets this first decides Gemini's part: Gemini finishing (success or failure),
        // or this method giving up on it once the Imentiv analyses are done.
        AtomicBoolean geminiSettled = new AtomicBoolean();
        try {
            CompletableFuture<YoutubeVideoEmotionAnalysisResult> geminiFuture =
                    CompletableFuture.supplyAsync(() ->
                                    geminiAnalysisService.analyse(candidateId, claim.watchUrl()))
                            .thenApply(result -> {
                                if (!geminiSettled.compareAndSet(false, true)) {
                                    logLateGemini(candidateId);
                                    return null;
                                }
                                return result;
                            })
                            .exceptionally(ex -> {
                                RuntimeException cause = unwrap(ex);
                                if (!geminiSettled.compareAndSet(false, true)) {
                                    logLateGemini(candidateId);
                                    return null;
                                }
                                geminiFailure.set(cause);
                                log.warn("Gemini analysis failed for candidate {} "
                                                + "(falling back to Imentiv audio if available): {}",
                                        candidateId, cause.getMessage());
                                return null;
                            });

            CompletableFuture<ContentEmotionOutput> imentivFuture;
            if (isImentivEnabled()) {
                imentivFuture = CompletableFuture.supplyAsync(() ->
                                imentivAudioService.analyseAudio(
                                        candidateId,
                                        claim.watchUrl(),
                                        claim.publishedAt()))
                        .exceptionally(ex -> {
                            // Log warning but do not fail the analysis. Gemini's result is still valid.
                            log.warn("Imentiv audio analysis failed for candidate {} "
                                            + "(proceeding with Gemini only): {}",
                                    candidateId, ex.getMessage());
                            return null;
                        });
            } else {
                imentivFuture = CompletableFuture.completedFuture(null);
            }

            CompletableFuture<ContentEmotionOutput> textFuture;
            if (isImentivTextEnabled() && isTranscriptEnabled()) {
                textFuture = CompletableFuture.supplyAsync(() -> {
                    Optional<String> transcript =
                            transcriptService.fetchTranscript(candidateId, claim.watchUrl());
                    if (transcript.isEmpty()) {
                        log.info("Video for candidate {} has no speech -- skipping text analysis.",
                                candidateId);
                        return null;
                    }
                    return imentivTextService.analyseText(
                            candidateId, transcript.get(), claim.publishedAt());
                }).exceptionally(ex -> {
                    Throwable cause = ex instanceof CompletionException
                            ? ex.getCause() : ex;
                    log.warn("Imentiv text analysis failed for candidate {} "
                                    + "(proceeding without text signal): {}",
                            candidateId, cause.getMessage());
                    return null;
                });
            } else {
                textFuture = CompletableFuture.completedFuture(null);
            }

            ContentEmotionOutput audioOutput = imentivFuture.join();
            ContentEmotionOutput textOutput = textFuture.join();
            boolean imentivProducedASignal = audioOutput != null || textOutput != null;

            YoutubeVideoEmotionAnalysisResult result;
            if (imentivProducedASignal && geminiSettled.compareAndSet(false, true)) {
                log.warn("Gemini was still running for candidate {} after the Imentiv analyses finished; "
                        + "completing without it.", candidateId);
                result = null;
            } else {
                result = geminiFuture.join();
            }

            if (result == null && !imentivProducedASignal) {
                throw geminiFailure.get();
            }
            YoutubeAnalysisResponse response =
                    persistenceService.complete(candidateId, result, audioOutput, textOutput);
            startCommentPreparation(candidateId);
            return response;
        } catch (RuntimeException failure) {
            // CompletableFuture.join() wraps a supplier's exception in CompletionException;
            // unwrap it so callers (e.g. YoutubeControllerAdvice's EmotionAnalysisException
            // handler) still see the original provider failure type, matching the pre-concurrent
            // behaviour where geminiAnalysisService.analyse(...) threw it directly.
            RuntimeException cause = unwrapCompletionException(failure);
            try {
                persistenceService.markFailed(candidateId, cause);
            } catch (RuntimeException persistenceFailure) {
                // Preserve the provider failure as the primary error while retaining any
                // secondary state-transition failure for diagnostics.
                cause.addSuppressed(persistenceFailure);
            }
            throw cause;
        }
    }

    /**
     * Queues background comment collection for the audience insight. It never throws, so a
     * completed analysis cannot be marked failed because of it.
     */
    private void startCommentPreparation(UUID candidateId) {
        if (commentPreparation == null || !commentPreparation.isConfigured()) return;
        try {
            commentPreparation.prepare(candidateId);
        } catch (RuntimeException ex) {
            log.info("Comment collection for the audience insight was not started for candidate {}: {}",
                    candidateId, ex.getClass().getSimpleName());
        }
    }

    private static void logLateGemini(UUID candidateId) {
        log.info("Gemini finished for candidate {} after the analysis completed without it; "
                + "its result was discarded.", candidateId);
    }

    /** Unwraps a {@link CompletionException} to the original {@link RuntimeException} cause. */
    private static RuntimeException unwrapCompletionException(RuntimeException failure) {
        if (failure instanceof CompletionException && failure.getCause() instanceof RuntimeException cause) {
            return cause;
        }
        return failure;
    }

    /** Unwraps an async failure to its original cause as a {@link RuntimeException}. */
    private static RuntimeException unwrap(Throwable ex) {
        Throwable cause = ex instanceof CompletionException && ex.getCause() != null ? ex.getCause() : ex;
        return cause instanceof RuntimeException runtime ? runtime : new CompletionException(cause);
    }
}
