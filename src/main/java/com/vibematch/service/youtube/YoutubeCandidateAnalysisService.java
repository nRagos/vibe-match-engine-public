package com.vibematch.service.youtube;
import com.vibematch.dto.*;
import com.vibematch.dto.gemini.*;
import com.vibematch.dto.youtube.*;
import com.vibematch.service.*;
import com.vibematch.service.support.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;
import jakarta.annotation.PreDestroy;
import java.util.*;
import java.time.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiConsumer;

/**
 * Runs the shared candidate-analysis workflow for REST, batches, and streaming clients.
 * <p>
 * The same claim and persistence path handles cached results and explicit refreshes.
 * Provider work is separated from transactional persistence so progress transport
 * does not change the stored blend, timeline, or creator-profile rebuilding rules.
 * </p>
 * <p>
 * Gemini, Imentiv audio and Imentiv text run concurrently, and each covers for the others.
 * Text analysis reads the Short's transcript from the transcript service. Once both Imentiv
 * analyses have finished and at least one produced a reading, Gemini is not waited on: the
 * analysis completes from the readings available and a late Gemini result is discarded.
 * An analysis fails only when no source produced a reading.
 * </p>
 *
 * @author Gabriel Chetty
 */
@Service
public class YoutubeCandidateAnalysisService {
    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(YoutubeCandidateAnalysisService.class);
    static final String GEMINI_TOO_SLOW_REASON =
            "Gemini had not finished when the Imentiv analyses completed, so the analysis went ahead without it.";
    private final YoutubeAnalysisPersistenceService persistence;
    private final GeminiYoutubeVideoAnalysisService gemini;
    private final YoutubeCreatorAnalysisLockRegistry locks;
    private final ImentivAudioEmotionService audio;
    private final ImentivTextEmotionService text;
    private final YoutubeTranscriptService transcript;
    private final YoutubeCommentPreparationService comments;
    private static final Duration ATTEMPT_TIMEOUT = Duration.ofSeconds(540);
    // Three provider calls per analysis; an abandoned Gemini call can hold its thread until its timeout.
    private final ExecutorService executor = new ThreadPoolExecutor(6, 6, 30, TimeUnit.SECONDS, new ArrayBlockingQueue<>(12),
            task -> { var thread = new Thread(task, "emotion-provider"); thread.setDaemon(true); return thread; }, new ThreadPoolExecutor.AbortPolicy());
    @Autowired
    public YoutubeCandidateAnalysisService(YoutubeAnalysisPersistenceService persistence, GeminiYoutubeVideoAnalysisService gemini,
            YoutubeCreatorAnalysisLockRegistry locks, @Nullable ImentivAudioEmotionService audio, @Nullable ImentivTextEmotionService text,
            @Nullable YoutubeTranscriptService transcript, @Nullable YoutubeCommentPreparationService comments) {
        this.persistence = persistence; this.gemini = gemini; this.locks = locks; this.audio = audio; this.text = text;
        this.transcript = transcript; this.comments = comments;
    }
    public YoutubeCandidateAnalysisService(YoutubeAnalysisPersistenceService persistence, GeminiYoutubeVideoAnalysisService gemini,
            YoutubeCreatorAnalysisLockRegistry locks, ImentivAudioEmotionService audio, ImentivTextEmotionService text) {
        this(persistence, gemini, locks, audio, text, null, null);
    }
    public YoutubeCandidateAnalysisService(YoutubeAnalysisPersistenceService persistence, GeminiYoutubeVideoAnalysisService gemini,
            YoutubeCreatorAnalysisLockRegistry locks, ImentivAudioEmotionService audio, ImentivTextEmotionService text, YoutubeTranscriptService transcript) {
        this(persistence, gemini, locks, audio, text, transcript, null);
    }
    public YoutubeCandidateAnalysisService(YoutubeAnalysisPersistenceService persistence, GeminiYoutubeVideoAnalysisService gemini) {
        this(persistence, gemini, new YoutubeCreatorAnalysisLockRegistry(), null, null);
    }
    public YoutubeAnalysisResponse analyse(UUID id) { return analyse(id, false, (event, data) -> {}); }
    public YoutubeAnalysisResponse analyse(UUID id, boolean refresh) { return analyse(id, refresh, (event, data) -> {}); }
    public YoutubeAnalysisResponse getCompletedResult(UUID id) { return persistence.getCompletedResult(id); }
    public YoutubeAnalysisResponse analyse(UUID id, boolean refresh, BiConsumer<String, Object> progress) {
        java.time.Instant requestedAt = java.time.Instant.now();
        return locks.withCreatorLock(persistence.getCreatorId(id), () -> {
            var claim = persistence.claim(id, refresh, requestedAt);
            if (claim.alreadyAnalysed()) {
                var stored = persistence.getCompletedResult(id);
                replay(stored, progress); return stored;
            }
            Instant deadline = Instant.now().plus(ATTEMPT_TIMEOUT);
            Future<VideoOutcome> video = null;
            try {
                if (Thread.currentThread().isInterrupted()) throw new CancellationException("Analysis was cancelled.");
                // Whoever sets this first decides Gemini's part: Gemini finishing, or the
                // analysis going ahead without it once the Imentiv analyses are done.
                AtomicBoolean geminiSettled = new AtomicBoolean();
                video = executor.submit(() -> runGemini(id, claim, geminiSettled, progress));
                Future<ProviderEmotionResult> voice = executor.submit(() -> {
                    requireTime(deadline);
                    var result = audio == null || !audio.isEnabled() ? ProviderEmotionResult.unavailable("DISABLED")
                        : audio.analyseDetailed(id, claim.watchUrl(), claim.publishedAt(), persistence.existingAudioJobId(id),
                                job -> persistence.recordAudioJobId(id, claim.attemptId(), job),
                                () -> Thread.currentThread().isInterrupted() || !Instant.now().isBefore(deadline));
                    sourceEvent(progress, "imentiv", result);
                    return result;
                });
                Future<ProviderEmotionResult> language = executor.submit(() -> {
                    requireTime(deadline);
                    var result = transcriptText(id, claim, deadline);
                    sourceEvent(progress, "text", result);
                    return result;
                });
                ProviderEmotionResult audioResult;
                ProviderEmotionResult textResult;
                try {
                    audioResult = optional(voice, deadline, progress, "imentiv");
                    textResult = optional(language, deadline, progress, "text");
                } finally {
                    if (!voice.isDone()) voice.cancel(true);
                    if (!language.isDone()) language.cancel(true);
                }
                boolean hasImentiv = audioResult.output() != null || textResult.output() != null;
                YoutubeVideoEmotionAnalysisResult videoResult;
                if (hasImentiv && geminiSettled.compareAndSet(false, true)) {
                    video.cancel(true);
                    log.warn("Gemini was still running for candidate {} after the Imentiv analyses finished; completing without it.", id);
                    emit(progress, "gemini-skipped", Map.of("reason", GEMINI_TOO_SLOW_REASON));
                    videoResult = null;
                } else {
                    var outcome = await(video, deadline);
                    videoResult = outcome.result();
                    if (videoResult == null && !hasImentiv) throw outcome.failure() == null
                            ? new com.vibematch.service.exception.EmotionAnalysisException("No analysis source produced a reading.") : outcome.failure();
                }
                var result = persistence.completeDetailed(id, videoResult, audioResult, textResult, claim.attemptId(), "TRANSCRIPT");
                startComments(id);
                emit(progress, "aggregation-complete", result);
                return result;
            } catch (RuntimeException failure) {
                if (video != null && !video.isDone()) video.cancel(true);
                try { persistence.markFailed(id, claim.attemptId(), failure); }
                catch (RuntimeException saveFailure) { log.warn("Could not record failure for candidate {}: {}", id, saveFailure.getClass().getSimpleName()); }
                emit(progress, "analysis-failed", Map.of("error", AnalysisFailureDetails.message(failure)));
                throw failure;
            }
        });
    }

    /** Gemini's visual reading. A failure is reported as skipped so the Imentiv signals can cover it. */
    private VideoOutcome runGemini(UUID id, YoutubeAnalysisClaim claim, AtomicBoolean settled,
            BiConsumer<String, Object> progress) {
        YoutubeVideoEmotionAnalysisResult result = null;
        Map<String, Double> scores = null;
        RuntimeException failure = null;
        try {
            result = gemini.analyse(id, claim.watchUrl(), claim.durationSeconds());
            if (result == null || result.aggregateScores() == null)
                throw new com.vibematch.service.exception.EmotionAnalysisException("Gemini returned unusable emotion scores.");
            try { scores = EmotionBlend.named(result.aggregateScores()); }
            catch (IllegalArgumentException invalidReading) {
                throw new com.vibematch.service.exception.EmotionAnalysisException("Gemini returned unusable emotion scores.", invalidReading);
            }
        } catch (RuntimeException geminiFailure) {
            failure = geminiFailure;
        }
        if (!settled.compareAndSet(false, true)) {
            log.info("Gemini finished for candidate {} after the analysis completed without it; its result was discarded.", id);
            return new VideoOutcome(null, null);
        }
        if (failure != null) {
            emit(progress, "gemini-skipped", Map.of("reason", AnalysisFailureDetails.message(failure)));
            return new VideoOutcome(null, failure);
        }
        emit(progress, "gemini-complete", Map.of("scores", scores));
        return new VideoOutcome(result, null);
    }

    /** Text analysis reads the transcript only; without a transcript service there is no text signal. */
    private ProviderEmotionResult transcriptText(UUID id, YoutubeAnalysisClaim claim, Instant deadline) {
        if (text == null || !text.isEnabled()) return ProviderEmotionResult.unavailable("DISABLED");
        if (transcript == null || !transcript.isEnabled()) return ProviderEmotionResult.unavailable("NO_TRANSCRIPT_SERVICE");
        var words = transcript.fetchTranscript(id, claim.watchUrl());
        requireTime(deadline);
        return words.isEmpty() ? ProviderEmotionResult.unavailable("NO_SPEECH")
                : text.analyseDetailed(id, words.get(), claim.publishedAt());
    }

    private record VideoOutcome(YoutubeVideoEmotionAnalysisResult result, RuntimeException failure) {}
    private static void requireTime(Instant deadline) {
        if (Thread.currentThread().isInterrupted()) throw new CancellationException("Analysis was cancelled.");
        if (!Instant.now().isBefore(deadline))
            throw new com.vibematch.service.exception.EmotionAnalysisException("Analysis reached its time limit.");
    }
    private static <T> T await(Future<T> task, Instant deadline) {
        try {
            long remaining = Duration.between(Instant.now(), deadline).toMillis();
            if (remaining <= 0) throw new TimeoutException();
            return task.get(remaining, TimeUnit.MILLISECONDS);
        } catch (InterruptedException interrupted) {
            task.cancel(true); Thread.currentThread().interrupt();
            throw new CancellationException("Analysis was cancelled. The saved provider job can be resumed.");
        } catch (TimeoutException timeout) {
            task.cancel(true);
            throw new com.vibematch.service.exception.EmotionAnalysisException("Analysis reached its time limit. The saved provider job can be resumed.", timeout);
        } catch (ExecutionException failure) {
            Throwable cause = failure.getCause();
            throw cause instanceof RuntimeException runtime ? runtime : new CompletionException(cause);
        }
    }
    /** An Imentiv signal that fails or times out is skipped; the other sources carry the analysis. */
    private static ProviderEmotionResult optional(Future<ProviderEmotionResult> task, Instant deadline,
            BiConsumer<String, Object> progress, String event) {
        try { return await(task, deadline); }
        catch (RuntimeException failure) {
            if (!canUseFallback(failure)) throw failure;
            var skipped = ProviderEmotionResult.unavailable(Instant.now().isBefore(deadline) ? "FAILED" : "TIMED_OUT");
            sourceEvent(progress, event, skipped);
            return skipped;
        }
    }
    private static boolean canUseFallback(RuntimeException failure) {
        if (Thread.currentThread().isInterrupted() || failure instanceof IllegalArgumentException
                || failure instanceof CancellationException || failure instanceof YoutubeConflictException) return false;
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (cause instanceof InterruptedException || cause instanceof CancellationException
                    || cause instanceof java.io.InterruptedIOException && !(cause instanceof java.net.SocketTimeoutException)) return false;
        }
        return true;
    }
    private void startComments(UUID id) {
        if (comments == null || !comments.isConfigured()) return;
        try { comments.prepare(id); }
        catch (RuntimeException failure) { log.info("Audience comment preparation could not start for {} ({})", id, failure.getClass().getSimpleName()); }
    }
    private void replay(YoutubeAnalysisResponse result, BiConsumer<String, Object> progress) {
        if (result.sourceStatuses().containsKey("imentivVisual") && !"SKIPPED".equals(result.sourceStatuses().get("imentivVisual")))
            emit(progress, "imentiv-fallback-started", Map.of("reason", "Gemini unavailable — using Imentiv analysis"));
        for (String source : List.of("gemini", "imentivVisual", "imentivAudio", "imentivText")) {
            String event = source.equals("gemini") ? "gemini" : source.equals("imentivVisual") ? "imentiv-visual" : source.equals("imentivAudio") ? "imentiv" : "text";
            boolean ready = "READY".equals(result.sourceStatuses().get(source));
            emit(progress, event + (ready ? "-complete" : "-skipped"), ready
                    ? Map.of("scores", result.providerScores().get(source)) : Map.of("reason", result.sourceStatuses().getOrDefault(source, "Refresh required")));
        }
        emit(progress, "aggregation-complete", result);
    }
    private static void sourceEvent(BiConsumer<String, Object> progress, String event, ProviderEmotionResult result) {
        emit(progress, event + (result.output() == null ? "-skipped" : "-complete"), result.output() == null
                ? Map.of("reason", result.status()) : Map.of("scores", EmotionProfiles.named(result.output().emotionScores())));
    }
    private static void emit(BiConsumer<String, Object> progress, String event, Object data) {
        try { progress.accept(event, data); } catch (RuntimeException ignored) { /* Client disconnect must not cancel persistence. */ }
    }
    @PreDestroy public void shutdown() { executor.shutdownNow(); }
}
