package com.vibematch.service.youtube;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.vibematch.config.YoutubeApiProperties;
import com.vibematch.config.YoutubeCommentPreparationProperties;
import com.vibematch.dto.youtube.YoutubeCommentPreparationStatus;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.lang.Nullable;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * Coordinates on-demand background preparation of public YouTube comments.
 * <p>
 * One worker and a bounded local queue limit concurrent collection. Database leases
 * coordinate ownership across application instances and make interrupted attempts
 * recoverable on startup, status reads, and task completion. A successful collection
 * is published before optional audience analysis; audience failures do not change
 * preparation success or the creator's own emotional profile.
 * </p>
 *
 * @author Gabriel Chetty
 */
@Service
public class YoutubeCommentPreparationService {
    private static final Logger log = LoggerFactory.getLogger(YoutubeCommentPreparationService.class);
    private final YoutubeCommentPreparationStore store;
    private final YoutubeCommentCollector collector;
    private final ObjectMapper mapper;
    private final YoutubeApiProperties api;
    private final YoutubeCommentPreparationProperties limits;
    private final Clock clock;
    private final ThreadPoolExecutor executor;
    private final Set<UUID> scheduled = ConcurrentHashMap.newKeySet();
    // Optional complementary insight run on a READY dataset; never affects the preparation outcome.
    @Nullable
    private final YoutubeAudienceAnalysisService audienceAnalysis;

    @Autowired
    public YoutubeCommentPreparationService(YoutubeCommentPreparationStore store, YoutubeCommentCollector collector,
                                           ObjectMapper mapper, YoutubeApiProperties api,
                                           YoutubeCommentPreparationProperties limits,
                                           @Nullable YoutubeAudienceAnalysisService audienceAnalysis) {
        this(store, collector, mapper, api, limits, Clock.systemUTC(), newExecutor(), audienceAnalysis);
    }

    YoutubeCommentPreparationService(YoutubeCommentPreparationStore store, YoutubeCommentCollector collector,
                                    ObjectMapper mapper, YoutubeApiProperties api,
                                    YoutubeCommentPreparationProperties limits, Clock clock, ThreadPoolExecutor executor) {
        this(store, collector, mapper, api, limits, clock, executor, null);
    }

    YoutubeCommentPreparationService(YoutubeCommentPreparationStore store, YoutubeCommentCollector collector,
                                    ObjectMapper mapper, YoutubeApiProperties api,
                                    YoutubeCommentPreparationProperties limits, Clock clock, ThreadPoolExecutor executor,
                                    @Nullable YoutubeAudienceAnalysisService audienceAnalysis) {
        this.store = store;
        this.collector = collector;
        this.mapper = mapper;
        this.api = api;
        this.limits = limits;
        this.clock = clock;
        this.executor = executor;
        this.audienceAnalysis = audienceAnalysis;
    }

    /** Whether comments can be collected at all, so callers can skip a prepare that would only throw. */
    public boolean isConfigured() {
        return api.isConfigured();
    }

    static ThreadPoolExecutor newExecutor() {
        ThreadPoolExecutor executor = new ThreadPoolExecutor(1, 1, 30, TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(10), runnable -> {
                    Thread thread = new Thread(runnable, "youtube-comment-preparation");
                    thread.setDaemon(true);
                    return thread;
                }, new ThreadPoolExecutor.AbortPolicy());
        executor.allowCoreThreadTimeOut(true);
        return executor;
    }

    public YoutubeCommentPreparationStatus prepare(UUID candidateId) {
        if (!api.isConfigured()) throw new YoutubeConfigurationException("YOUTUBE_API_KEY must be configured to prepare comments.");
        store.purge(clock.instant());
        YoutubeCommentPreparationStore.Start start = store.enqueue(candidateId, clock.instant());
        try {
            dispatch(candidateId, start.status().attemptId());
        } catch (RejectedExecutionException ex) {
            if (start.created()) {
                store.fail(candidateId, start.status().attemptId(), null,
                        "Comment preparation is busy. Please retry shortly.", clock.instant());
                throw new YoutubeCommentPreparationBusyException();
            }
            // Another instance may already own this existing attempt. Leave it recoverable.
        }
        return start.status();
    }

    public YoutubeCommentPreparationStatus status(UUID candidateId) {
        YoutubeCommentPreparationStatus current = store.status(candidateId, clock.instant());
        if (current.attemptId() != null && (current.status().equals("QUEUED") || current.status().equals("FETCHING"))) {
            try { dispatch(candidateId, current.attemptId()); }
            catch (RejectedExecutionException ignored) { /* Later status/startup recovery will retry. */ }
        }
        return current;
    }

    private void dispatch(UUID candidateId, UUID attemptId) {
        if (!scheduled.add(attemptId)) return;
        try {
            executor.execute(() -> {
                try { run(candidateId, attemptId); }
                finally {
                    scheduled.remove(attemptId);
                    recover();
                }
            });
        } catch (RejectedExecutionException ex) {
            scheduled.remove(attemptId);
            throw ex;
        }
    }

    private void run(UUID candidateId, UUID attemptId) {
        UUID owner = UUID.randomUUID();
        try {
            var claimed = store.claim(candidateId, attemptId, owner, clock.instant());
            if (claimed.isEmpty()) return;
            var job = claimed.get();
            Instant collectedAt = clock.instant();
            var result = collector.collect(job.videoId(), () -> store.renew(job, owner, clock.instant()));
            String json = mapper.writeValueAsString(result.comments());
            store.complete(job, owner, result, json, collectedAt, clock.instant(),
                    limits.getRetentionDays(), limits.getMaxTotalTextBytes());
            analyseAudience(candidateId, result.comments());
        } catch (RuntimeException | JsonProcessingException ex) {
            // Never persist provider response bodies, API keys, or comment text in failure details.
            log.warn("Comment preparation {} failed ({})", attemptId, ex.getClass().getSimpleName());
            try { store.fail(candidateId, attemptId, owner, safeFailure(ex), clock.instant()); }
            catch (RuntimeException persistenceFailure) {
                log.warn("Could not record comment preparation failure for {}", attemptId);
            }
        }
    }

    /** Runs after the dataset is READY; a failure here is logged and leaves the dataset READY. */
    private void analyseAudience(UUID candidateId, java.util.List<StoredYoutubeComment> comments) {
        if (audienceAnalysis == null) return;
        try {
            audienceAnalysis.analyse(candidateId, comments);
        } catch (RuntimeException ex) {
            // Never log comment text or provider bodies here.
            log.warn("Audience analysis for candidate {} failed ({})", candidateId, ex.getClass().getSimpleName());
        }
    }

    private static String safeFailure(Exception ex) {
        if (ex instanceof YoutubeCommentPreparationStore.StorageFullException) return ex.getMessage();
        if (ex instanceof YoutubeCommentsDisabledException) return "Comments are disabled for this YouTube video.";
        if (ex instanceof YoutubeQuotaExceededException) return "YouTube quota is exhausted. Please try again later.";
        if (ex instanceof YoutubeResourceNotFoundException) return "This YouTube video is unavailable.";
        if (ex instanceof YoutubeConfigurationException) return "YouTube comment preparation is not configured.";
        return "Could not prepare comments from YouTube. Please retry.";
    }

    @EventListener(ApplicationReadyEvent.class)
    public void startup() {
        try { cleanup(); }
        catch (RuntimeException ex) { log.warn("Could not expire old comment datasets ({})", ex.getClass().getSimpleName()); }
        recover();
    }

    private void recover() {
        if (executor.isShutdown()) return;
        try {
            for (var job : store.recoverable(clock.instant())) {
                try { dispatch(job.candidateId(), job.attemptId()); }
                catch (RejectedExecutionException full) { break; }
            }
        } catch (RuntimeException ex) {
            log.warn("Could not recover comment preparation work ({})", ex.getClass().getSimpleName());
        }
    }

    // One wake-up daily, rather than a database poll that keeps Neon's compute awake.
    @Scheduled(cron = "0 0 1 * * *", zone = "UTC")
    public void cleanup() { store.purge(clock.instant()); }

    @PreDestroy
    public void shutdown() { executor.shutdownNow(); }
}
