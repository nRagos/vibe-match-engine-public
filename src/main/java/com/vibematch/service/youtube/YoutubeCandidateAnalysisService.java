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
    private final ExecutorService executor = new ThreadPoolExecutor(3, 3, 30, TimeUnit.SECONDS, new ArrayBlockingQueue<>(12),
            task -> { var thread = new Thread(task, "emotion-provider"); thread.setDaemon(true); return thread; }, new ThreadPoolExecutor.AbortPolicy());
    @Autowired
    public YoutubeCandidateAnalysisService(YoutubeAnalysisPersistenceService persistence, GeminiYoutubeVideoAnalysisService gemini,
            YoutubeCreatorAnalysisLockRegistry locks, @Nullable ImentivAudioEmotionService audio, @Nullable ImentivTextEmotionService text) {
        this.persistence = persistence; this.gemini = gemini; this.locks = locks; this.audio = audio; this.text = text;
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
                var video = CompletableFuture.supplyAsync(() -> gemini.analyse(id, claim.watchUrl(), claim.durationSeconds()), executor)
                        .thenApply(result -> { emit(progress, "gemini-complete", Map.of("scores", EmotionBlend.named(result.aggregateScores()))); return result; });
                voice = audio == null || !audio.isEnabled() ? CompletableFuture.completedFuture(ProviderEmotionResult.unavailable("DISABLED"))
                        : CompletableFuture.supplyAsync(() -> audio.analyseDetailed(id, claim.watchUrl(), claim.publishedAt(), persistence.existingAudioJobId(id), job -> persistence.recordAudioJobId(id, claim.attemptId(), job), stopVoicePolling::get), executor)
                                .exceptionally(failure -> ProviderEmotionResult.unavailable("FAILED"));
                voice = voice.thenApply(result -> { sourceEvent(progress, "imentiv", result); return result; });
                var language = text == null || !text.isEnabled() ? CompletableFuture.completedFuture(ProviderEmotionResult.unavailable("DISABLED"))
                        : video.thenApplyAsync(result -> result.contentSummary() == null || result.contentSummary().isBlank()
                                ? ProviderEmotionResult.unavailable("NO_SUMMARY") : text.analyseDetailed(id, result.contentSummary(), claim.publishedAt()), executor)
                                .exceptionally(failure -> ProviderEmotionResult.unavailable("FAILED"));
                language = language.thenApply(result -> { sourceEvent(progress, "text", result); return result; });
                var result = persistence.completeDetailed(id, video.join(), voice.join(), language.join(), claim.attemptId());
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
