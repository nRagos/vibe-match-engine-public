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
import java.util.concurrent.*;
import java.util.function.BiConsumer;

/**
 * Runs the shared candidate-analysis workflow for REST, batches, and streaming clients.
 * <p>
 * The same claim and persistence path handles cached results and explicit refreshes.
 * Provider work is separated from transactional persistence so progress transport
 * does not change the stored blend, timeline, or creator-profile rebuilding rules.
 * </p>
 * <p>
 * Configured transcripts allow text analysis to finish independently of Gemini.
 * Otherwise text uses Gemini's summary. Saved source input kinds distinguish both
 * paths, and incomplete fallback readings remain excluded from profile evidence.
 * </p>
 *
 * @author Gabriel Chetty
 */
@Service
public class YoutubeCandidateAnalysisService {
    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(YoutubeCandidateAnalysisService.class);
    private final YoutubeAnalysisPersistenceService persistence;
    private final GeminiYoutubeVideoAnalysisService gemini;
    private final YoutubeCreatorAnalysisLockRegistry locks;
    private final ImentivAudioEmotionService audio;
    private final ImentivTextEmotionService text;
    private final YoutubeTranscriptService transcript;
    private final YoutubeCommentPreparationService comments;
    private final ExecutorService executor = new ThreadPoolExecutor(3, 3, 30, TimeUnit.SECONDS, new ArrayBlockingQueue<>(12),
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
            var stopVoicePolling = new java.util.concurrent.atomic.AtomicBoolean();
            CompletableFuture<ProviderEmotionResult> voice = CompletableFuture.completedFuture(ProviderEmotionResult.unavailable("DISABLED"));
            try {
                var settled = new java.util.concurrent.atomic.AtomicBoolean();
                var video = CompletableFuture.supplyAsync(() -> gemini.analyse(id, claim.watchUrl(), claim.durationSeconds()), executor)
                        .handle((result, failure) -> {
                            if (!settled.compareAndSet(false, true)) return new VideoOutcome(null, null);
                            if (failure != null) {
                                RuntimeException cause = unwrap(failure);
                                emit(progress, "gemini-skipped", Map.of("reason", AnalysisFailureDetails.message(cause)));
                                return new VideoOutcome(null, cause);
                            }
                            emit(progress, "gemini-complete", Map.of("scores", EmotionBlend.named(result.aggregateScores())));
                            return new VideoOutcome(result, null);
                        });
                voice = audio == null || !audio.isEnabled() ? CompletableFuture.completedFuture(ProviderEmotionResult.unavailable("DISABLED"))
                        : CompletableFuture.supplyAsync(() -> audio.analyseDetailed(id, claim.watchUrl(), claim.publishedAt(), persistence.existingAudioJobId(id), job -> persistence.recordAudioJobId(id, claim.attemptId(), job), stopVoicePolling::get), executor)
                                .exceptionally(failure -> ProviderEmotionResult.unavailable("FAILED"));
                voice = voice.thenApply(result -> { sourceEvent(progress, "imentiv", result); return result; });
                boolean transcriptEnabled = transcript != null && transcript.isEnabled();
                var language = text == null || !text.isEnabled() ? CompletableFuture.completedFuture(ProviderEmotionResult.unavailable("DISABLED"))
                        : transcriptEnabled ? CompletableFuture.supplyAsync(() -> {
                            var words = transcript.fetchTranscript(id, claim.watchUrl());
                            return words.isEmpty() ? ProviderEmotionResult.unavailable("NO_SPEECH")
                                    : text.analyseDetailed(id, words.get(), claim.publishedAt());
                        }, executor).exceptionally(failure -> ProviderEmotionResult.unavailable("FAILED"))
                        : video.thenApplyAsync(outcome -> outcome.result() == null || outcome.result().contentSummary() == null || outcome.result().contentSummary().isBlank()
                                ? ProviderEmotionResult.unavailable("NO_SUMMARY") : text.analyseDetailed(id, outcome.result().contentSummary(), claim.publishedAt()), executor)
                                .exceptionally(failure -> ProviderEmotionResult.unavailable("FAILED"));
                language = language.thenApply(result -> { sourceEvent(progress, "text", result); return result; });
                var audioResult = voice.join();
                var textResult = language.join();
                boolean hasImentiv = audioResult.output() != null || textResult.output() != null;
                YoutubeVideoEmotionAnalysisResult videoResult;
                if (hasImentiv && settled.compareAndSet(false, true)) {
                    videoResult = null;
                    emit(progress, "gemini-skipped", Map.of("reason", "Gemini had not finished when the Imentiv analyses completed; using the available readings."));
                } else {
                    var outcome = video.join();
                    videoResult = outcome.result();
                    if (videoResult == null && !hasImentiv) throw outcome.failure() == null
                            ? new com.vibematch.service.exception.EmotionAnalysisException("No analysis source produced a reading.") : outcome.failure();
                }
                var result = transcriptEnabled
                        ? persistence.completeDetailed(id, videoResult, audioResult, textResult, claim.attemptId(), "TRANSCRIPT")
                        : persistence.completeDetailed(id, videoResult, audioResult, textResult, claim.attemptId());
                startComments(id);
                emit(progress, "aggregation-complete", result);
                return result;
            } catch (RuntimeException failure) {
                stopVoicePolling.set(true);
                RuntimeException cause = failure instanceof CompletionException && failure.getCause() instanceof RuntimeException runtime ? runtime : failure;
                try { persistence.markFailed(id, claim.attemptId(), cause); }
                catch (RuntimeException saveFailure) { log.warn("Could not record failure for candidate {}: {}", id, saveFailure.getClass().getSimpleName()); }
                voice.thenAccept(result -> {
                    try { persistence.retainVoiceTimeline(id, claim.attemptId(), result); }
                    catch (RuntimeException saveFailure) { log.warn("Could not retain voice timeline for candidate {}: {}", id, saveFailure.getClass().getSimpleName()); }
                });
                emit(progress, "analysis-failed", Map.of("error", AnalysisFailureDetails.message(cause)));
                throw cause;
            }
        });
    }
    private record VideoOutcome(YoutubeVideoEmotionAnalysisResult result, RuntimeException failure) {}
    private static RuntimeException unwrap(Throwable failure) {
        Throwable cause = failure instanceof CompletionException && failure.getCause() != null ? failure.getCause() : failure;
        return cause instanceof RuntimeException runtime ? runtime : new CompletionException(cause);
    }
    private void startComments(UUID id) {
        if (comments == null || !comments.isConfigured()) return;
        try { comments.prepare(id); }
        catch (RuntimeException failure) { log.info("Audience comment preparation could not start for {} ({})", id, failure.getClass().getSimpleName()); }
    }
    private void replay(YoutubeAnalysisResponse result, BiConsumer<String, Object> progress) {
        for (String source : List.of("gemini", "imentivAudio", "imentivText")) {
            String event = source.equals("gemini") ? "gemini" : source.equals("imentivAudio") ? "imentiv" : "text";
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
