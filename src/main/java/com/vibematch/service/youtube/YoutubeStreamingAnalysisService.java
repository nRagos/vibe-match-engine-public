package com.vibematch.service.youtube;

import jakarta.annotation.PreDestroy;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Streams shared analysis progress with keepalives. Analysis and persistence
 * continue after the client disconnects; the client can poll the saved result.
 *
 * @author Gabriel Chetty
 */
@Service
public class YoutubeStreamingAnalysisService {
    private final YoutubeCandidateAnalysisService analysis;
    private final ScheduledExecutorService heartbeats;

    @org.springframework.beans.factory.annotation.Autowired
    public YoutubeStreamingAnalysisService(YoutubeCandidateAnalysisService analysis) {
        this(analysis, Executors.newSingleThreadScheduledExecutor(task -> {
            var thread = new Thread(task, "analysis-heartbeat");
            thread.setDaemon(true);
            return thread;
        }));
    }
    YoutubeStreamingAnalysisService(YoutubeCandidateAnalysisService analysis, ScheduledExecutorService heartbeats) {
        this.analysis = analysis;
        this.heartbeats = heartbeats;
    }
    public void start(UUID id, SseEmitter emitter, boolean refresh) {
        var connected = new AtomicBoolean(true);
        var heartbeat = heartbeats.scheduleAtFixedRate(() -> send(emitter, connected,
                SseEmitter.event().comment("keepalive")), 15, 15, TimeUnit.SECONDS);
        Runnable cleanup = () -> { connected.set(false); heartbeat.cancel(false); };
        emitter.onCompletion(cleanup);
        emitter.onTimeout(cleanup);
        emitter.onError(failure -> cleanup.run());
        Instant requestedAt = Instant.now();
        Thread.startVirtualThread(() -> {
            try {
                send(emitter, connected, SseEmitter.event().name("analysis-started").data(Map.of(
                        "candidateId", id.toString(), "requestedAt", requestedAt.toString(),
                        "models", List.of("gemini", "imentiv"))));
                // Failure of the initial send must not prevent provider work from starting.
                analysis.analyse(id, refresh, (event, data) ->
                        send(emitter, connected, SseEmitter.event().name(event).data(data)));
            } catch (Exception failure) {
                send(emitter, connected, SseEmitter.event().name("analysis-failed")
                        .data(Map.of("error", AnalysisFailureDetails.message(failure))));
            } finally {
                cleanup.run();
                emitter.complete();
            }
        });
    }
    private static void send(SseEmitter emitter, AtomicBoolean connected, SseEmitter.SseEventBuilder event) {
        if (!connected.get()) return;
        try { emitter.send(event); }
        catch (IOException | IllegalStateException disconnected) { connected.set(false); }
    }
    public void analyseWithProgress(UUID id, SseEmitter emitter) { analyseWithProgress(id, emitter, false); }
    public void analyseWithProgress(UUID id, SseEmitter emitter, boolean refresh) {
        analysis.analyse(id, refresh, (event, data) -> {
            try { emitter.send(SseEmitter.event().name(event).data(data)); }
            catch (IOException | IllegalStateException ignored) { /* Analysis continues after disconnect. */ }
        });
    }
    @PreDestroy public void shutdown() { heartbeats.shutdownNow(); }
}
