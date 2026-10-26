package com.vibematch.service.youtube;

import com.vibematch.dto.ContentEmotionOutput;
import com.vibematch.dto.gemini.PlutchikScores;
import com.vibematch.dto.gemini.YoutubeVideoEmotionAnalysisResult;
import com.vibematch.dto.youtube.YoutubeAnalysisResponse;
import com.vibematch.model.enums.ContentSignalType;
import com.vibematch.model.enums.ProfileEmotions;
import com.vibematch.service.GeminiYoutubeVideoAnalysisService;
import com.vibematch.service.ImentivAudioEmotionService;
import com.vibematch.service.ImentivTextEmotionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Runs the same concurrent Gemini/Imentiv analysis as {@link YoutubeCandidateAnalysisService},
 * but streams progress to the caller as server-sent events instead of returning a single
 * response once everything has finished.
 * <p>
 * Events emitted, in order: {@code gemini-complete} or {@code gemini-skipped}, and either
 * {@code imentiv-complete} or {@code imentiv-skipped} (order between these depends on which
 * provider finishes first; a skipped Gemini falls back to the Imentiv signals alone),
 * then {@code aggregation-complete} (which carries the stored {@code analysis} result),
 * or {@code analysis-failed} in place of the remaining
 * events if a fatal error occurs. The initial {@code analysis-started} event is sent by the
 * controller before this service is invoked, since it does not depend on any provider call
 * completing.
 * </p>
 * <p>
 * Gemini is not waited on once the Imentiv audio and text analyses have both finished and at
 * least one produced a signal: it is reported as {@code gemini-skipped} and the analysis
 * completes from the Imentiv signals. A Gemini result arriving afterwards is discarded.
 * </p>
 *
 * @author Karabo Motsileng
 * @version 1.0
 * @since 2026-08-11
 */
@Service
public class YoutubeStreamingAnalysisService {

    private static final Logger log = LoggerFactory.getLogger(YoutubeStreamingAnalysisService.class);

    static final String GEMINI_TOO_SLOW_REASON =
            "Gemini had not finished when the Imentiv analyses completed, so the analysis went ahead without it.";

    private final YoutubeAnalysisPersistenceService persistenceService;
    private final GeminiYoutubeVideoAnalysisService geminiAnalysisService;
    private final YoutubeCreatorAnalysisLockRegistry lockRegistry;
    private final ImentivAudioEmotionService imentivAudioService;
    private final ImentivTextEmotionService imentivTextService;
    private final YoutubeTranscriptService transcriptService;
    private final YoutubeCommentPreparationService commentPreparation;

    /**
     * Creates the streaming analysis coordinator.
     *
     * @param persistenceService candidate state and profile persistence boundary
     * @param geminiAnalysisService provider client for public YouTube URL visual analysis
     * @param lockRegistry shared per-creator lock registry, same one used by the synchronous endpoint
     * @param imentivAudioService optional Imentiv audio analysis service, or {@code null} when disabled
     * @param imentivTextService optional Imentiv text analysis service, or {@code null} when disabled
     * @param transcriptService optional transcript source for text analysis, or {@code null} when disabled
     * @param commentPreparation optional comment collection started after each completed analysis
     *        for the audience insight, or {@code null} to skip it
     */
    public YoutubeStreamingAnalysisService(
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
     * Analyses one candidate, sending progress events to {@code emitter} as each stage
     * completes, and persists the result exactly as {@link YoutubeCandidateAnalysisService}
     * would.
     * <p>
     * Runs under the same per-creator lock as the synchronous endpoint, so a streaming and a
     * synchronous request for the same creator still cannot interleave their profile updates.
     * </p>
     *
     * @param candidateId candidate to analyse
     * @param emitter open SSE connection to stream progress events to
     * @throws com.vibematch.service.youtube.YoutubeCandidateNotFoundException if the candidate does not exist
     * @throws com.vibematch.service.youtube.YoutubeConflictException if its state cannot be claimed for analysis
     */
    public void analyseWithProgress(UUID candidateId, SseEmitter emitter) {
        UUID creatorId = persistenceService.getCreatorId(candidateId);
        lockRegistry.withCreatorLock(creatorId, () -> {
            runAnalysis(candidateId, emitter);
            return null;
        });
    }

    private void runAnalysis(UUID candidateId, SseEmitter emitter) {
        YoutubeAnalysisClaim claim = persistenceService.claim(candidateId);
        if (claim.alreadyAnalysed()) {
            YoutubeAnalysisResponse stored = persistenceService.getCompletedResult(candidateId);
            sendEvent(emitter, candidateId, "aggregation-complete", Map.of(
                    "emotionVector", stored.creatorEmotionalProfile(),
                    "signalWeights", signalWeights(true, false, false),
                    "analysis", stored));
            return;
        }

        long startedAt = System.currentTimeMillis();

        AtomicReference<RuntimeException> geminiFailure = new AtomicReference<>();
        // Whoever sets this first decides Gemini's part: Gemini finishing (success or failure),
        // or the coordinator giving up on it once the Imentiv analyses are done.
        AtomicBoolean geminiSettled = new AtomicBoolean();
        CompletableFuture<YoutubeVideoEmotionAnalysisResult> geminiFuture =
                CompletableFuture.supplyAsync(() ->
                                geminiAnalysisService.analyse(candidateId, claim.watchUrl()))
                        .thenApply(result -> {
                            if (!geminiSettled.compareAndSet(false, true)) {
                                logLateGemini(candidateId);
                                return null;
                            }
                            sendEvent(emitter, candidateId, "gemini-complete", Map.of(
                                    "scores", plutchikScoresToMap(result.aggregateScores()),
                                    "elapsedMs", System.currentTimeMillis() - startedAt));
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
                            sendEvent(emitter, candidateId, "gemini-skipped", Map.of(
                                    "reason", describe(cause)));
                            return null;
                        });

        CompletableFuture<ContentEmotionOutput> imentivFuture;
        if (isImentivEnabled()) {
            imentivFuture = CompletableFuture.supplyAsync(() ->
                            imentivAudioService.analyseAudio(candidateId, claim.watchUrl(), claim.publishedAt()))
                    .thenApply(output -> {
                        sendEvent(emitter, candidateId, "imentiv-complete", Map.of(
                                "scores", contentEmotionOutputToMap(output),
                                "elapsedMs", System.currentTimeMillis() - startedAt));
                        return output;
                    })
                    .exceptionally(ex -> {
                        Throwable cause = ex instanceof CompletionException ? ex.getCause() : ex;
                        log.warn("Imentiv audio analysis failed for candidate {} (proceeding with Gemini only): {}",
                                candidateId, cause.getMessage());
                        sendEvent(emitter, candidateId, "imentiv-skipped", Map.of(
                                "reason", cause.getMessage() == null
                                        ? cause.getClass().getSimpleName()
                                        : cause.getMessage()));
                        return null;
                    });
        } else {
            imentivFuture = CompletableFuture.completedFuture(null);
            sendEvent(emitter, candidateId, "imentiv-skipped", Map.of(
                    "reason", "Imentiv audio analysis is not enabled."));
        }

        CompletableFuture<ContentEmotionOutput> textFuture;
        if (isImentivTextEnabled() && isTranscriptEnabled()) {
            textFuture = CompletableFuture.supplyAsync(() -> {
                Optional<String> transcript =
                        transcriptService.fetchTranscript(candidateId, claim.watchUrl());
                if (transcript.isEmpty()) {
                    sendEvent(emitter, candidateId, "text-skipped", Map.of(
                            "reason", "The video has no speech to transcribe."));
                    return null;
                }
                ContentEmotionOutput textOutput = imentivTextService.analyseText(
                        candidateId, transcript.get(), claim.publishedAt());
                sendEvent(emitter, candidateId, "text-complete", Map.of(
                        "scores", contentEmotionOutputToMap(textOutput),
                        "elapsedMs", System.currentTimeMillis() - startedAt));
                return textOutput;
            }).exceptionally(ex -> {
                Throwable cause = ex instanceof CompletionException ? ex.getCause() : ex;
                log.warn("Imentiv text analysis failed for candidate {}: {}",
                        candidateId, cause.getMessage());
                sendEvent(emitter, candidateId, "text-skipped", Map.of(
                        "reason", cause.getMessage() != null
                                ? cause.getMessage()
                                : cause.getClass().getSimpleName()));
                return null;
            });
        } else {
            textFuture = CompletableFuture.completedFuture(null);
            sendEvent(emitter, candidateId, "text-skipped", Map.of(
                    "reason", isImentivTextEnabled()
                            ? "The transcript service is not configured."
                            : "Imentiv text analysis is not enabled."));
        }

        YoutubeVideoEmotionAnalysisResult geminiResult;
        ContentEmotionOutput audioOutput;
        ContentEmotionOutput textOutput;
        try {
            audioOutput = imentivFuture.join();
            textOutput = textFuture.join();
            boolean imentivProducedASignal = audioOutput != null || textOutput != null;
            if (imentivProducedASignal && geminiSettled.compareAndSet(false, true)) {
                log.warn("Gemini was still running for candidate {} after the Imentiv analyses finished; "
                        + "completing without it.", candidateId);
                sendEvent(emitter, candidateId, "gemini-skipped", Map.of(
                        "reason", GEMINI_TOO_SLOW_REASON));
                geminiResult = null;
            } else {
                geminiResult = geminiFuture.join();
            }
            if (geminiResult == null && !imentivProducedASignal) {
                throw geminiFailure.get();
            }
        } catch (RuntimeException failure) {
            RuntimeException cause = unwrapCompletionException(failure);
            sendEvent(emitter, candidateId, "analysis-failed", Map.of(
                    "error", cause.getMessage() == null ? cause.getClass().getSimpleName() : cause.getMessage()));
            try {
                persistenceService.markFailed(candidateId, cause);
            } catch (RuntimeException persistenceFailure) {
                cause.addSuppressed(persistenceFailure);
            }
            throw cause;
        }

        YoutubeAnalysisResponse response;
        try {
            response = persistenceService.complete(candidateId, geminiResult, audioOutput, textOutput);
        } catch (RuntimeException failure) {
            sendEvent(emitter, candidateId, "analysis-failed", Map.of(
                    "error", failure.getMessage() == null ? failure.getClass().getSimpleName() : failure.getMessage()));
            try {
                persistenceService.markFailed(candidateId, failure);
            } catch (RuntimeException persistenceFailure) {
                failure.addSuppressed(persistenceFailure);
            }
            throw failure;
        }

        startCommentPreparation(candidateId);

        // carries the full stored result so the page can render it without waiting on the
        // separate batch request, which Azure cuts off after ~230s on long analyses
        sendEvent(emitter, candidateId, "aggregation-complete", Map.of(
                "emotionVector", response.creatorEmotionalProfile(),
                "signalWeights", signalWeights(geminiResult != null, audioOutput != null, textOutput != null),
                "analysis", response));
    }

    /**
     * Queues background comment collection for the audience insight. Runs off this thread,
     * and any problem (no YouTube key, quota, comments disabled, busy queue) is only logged.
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

    /** The {@link ContentSignalType} base weights actually used to build this profile update. */
    private Map<String, Double> signalWeights(
            boolean visualIncluded, boolean audioIncluded, boolean textIncluded) {
        Map<String, Double> weights = new LinkedHashMap<>();
        if (visualIncluded) {
            weights.put("visual", ContentSignalType.VISUAL_ANALYSIS.getBaseWeight());
        }
        if (audioIncluded) {
            weights.put("audio", ContentSignalType.AUDIO_ANALYSIS.getBaseWeight());
        }
        if (textIncluded) {
            weights.put("text", ContentSignalType.CAPTION_TEXT.getBaseWeight());
        }
        return weights;
    }

    /** Converts Gemini's raw Plutchik scores into a lower-case-keyed map for the SSE payload. */
    private Map<String, Double> plutchikScoresToMap(PlutchikScores scores) {
        Map<String, Double> map = new LinkedHashMap<>();
        map.put("joy", scores.joy());
        map.put("trust", scores.trust());
        map.put("fear", scores.fear());
        map.put("surprise", scores.surprise());
        map.put("sadness", scores.sadness());
        map.put("disgust", scores.disgust());
        map.put("anger", scores.anger());
        map.put("anticipation", scores.anticipation());
        return map;
    }

    /**
     * Converts Imentiv's mapped output into a complete, lower-case-keyed map covering all
     * eight Plutchik axes, with {@code null} for Trust and Anticipation, which
     * {@link com.vibematch.service.mapper.ImentivAudioEmotionMapper} deliberately omits rather
     * than measures. Sending explicit {@code null}s keeps the payload shape predictable for
     * the frontend instead of silently dropping keys.
     */
    private Map<String, Double> contentEmotionOutputToMap(ContentEmotionOutput output) {
        Map<String, Double> map = new LinkedHashMap<>();
        for (ProfileEmotions emotion : ProfileEmotions.values()) {
            map.put(emotion.name().toLowerCase(), output.emotionScores().get(emotion));
        }
        return map;
    }

    /** Sends an SSE event, logging (rather than failing the analysis) if the client has gone away. */
    private void sendEvent(SseEmitter emitter, UUID candidateId, String eventName, Object data) {
        try {
            emitter.send(SseEmitter.event().name(eventName).data(data));
        } catch (IOException ex) {
            log.warn("Failed to send SSE event '{}' for candidate {}: {}", eventName, candidateId, ex.getMessage());
        }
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

    private static String describe(Throwable cause) {
        return cause.getMessage() == null ? cause.getClass().getSimpleName() : cause.getMessage();
    }
}
