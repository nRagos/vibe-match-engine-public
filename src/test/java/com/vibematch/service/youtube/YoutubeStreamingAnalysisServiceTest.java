package com.vibematch.service.youtube;

import java.io.IOException;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class YoutubeStreamingAnalysisServiceTest {
    @Test void sendsKeepalivesWhileProvidersAreSilentAndStopsThemAfterCompletion() throws Exception {
        var analysis = mock(YoutubeCandidateAnalysisService.class);
        var scheduler = mock(ScheduledExecutorService.class);
        var heartbeat = mock(ScheduledFuture.class);
        doReturn(heartbeat).when(scheduler).scheduleAtFixedRate(any(Runnable.class), eq(15L), eq(15L), eq(TimeUnit.SECONDS));
        var emitter = mock(SseEmitter.class);
        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        UUID id = UUID.randomUUID();
        when(analysis.analyse(eq(id), eq(false), any())).thenAnswer(call -> {
            entered.countDown();
            assertTrue(release.await(3, TimeUnit.SECONDS));
            return null;
        });
        var service = new YoutubeStreamingAnalysisService(analysis, scheduler);
        try {
            service.start(id, emitter, false);
            assertTrue(entered.await(3, TimeUnit.SECONDS));
            var task = ArgumentCaptor.forClass(Runnable.class);
            verify(scheduler).scheduleAtFixedRate(task.capture(), eq(15L), eq(15L), eq(TimeUnit.SECONDS));
            task.getValue().run();
            var events = ArgumentCaptor.forClass(SseEmitter.SseEventBuilder.class);
            verify(emitter, times(2)).send(events.capture());
            assertTrue(events.getAllValues().get(1).build().stream()
                    .anyMatch(data -> data.getData().toString().contains(":keepalive")));
            release.countDown();
            verify(emitter, timeout(3000)).complete();
            verify(heartbeat).cancel(false);
        } finally { release.countDown(); service.shutdown(); }
    }
    @Test void initialDisconnectStillRunsTheAnalysisAndPersistsItsResult() throws Exception {
        var analysis = mock(YoutubeCandidateAnalysisService.class);
        var scheduler = mock(ScheduledExecutorService.class);
        var heartbeat = mock(ScheduledFuture.class);
        doReturn(heartbeat).when(scheduler).scheduleAtFixedRate(any(Runnable.class), anyLong(), anyLong(), any());
        var emitter = mock(SseEmitter.class);
        doThrow(new IOException("client disconnected")).when(emitter).send(any(SseEmitter.SseEventBuilder.class));
        var service = new YoutubeStreamingAnalysisService(analysis, scheduler);
        UUID id = UUID.randomUUID();
        try {
            service.start(id, emitter, true);
            verify(emitter, timeout(3000)).complete();
            verify(analysis).analyse(eq(id), eq(true), any());
            verify(heartbeat).cancel(false);
        } finally { service.shutdown(); }
    }
    @Test void timeoutOnlyClosesTransportAndDoesNotCancelProviderWork() throws Exception {
        var analysis = mock(YoutubeCandidateAnalysisService.class);
        var scheduler = mock(ScheduledExecutorService.class);
        var heartbeat = mock(ScheduledFuture.class);
        doReturn(heartbeat).when(scheduler).scheduleAtFixedRate(any(Runnable.class), anyLong(), anyLong(), any());
        var emitter = mock(SseEmitter.class);
        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        when(analysis.analyse(any(), eq(false), any())).thenAnswer(call -> {
            entered.countDown(); assertTrue(release.await(3, TimeUnit.SECONDS)); return null;
        });
        var service = new YoutubeStreamingAnalysisService(analysis, scheduler);
        try {
            service.start(UUID.randomUUID(), emitter, false);
            assertTrue(entered.await(3, TimeUnit.SECONDS));
            var callback = ArgumentCaptor.forClass(Runnable.class);
            verify(emitter).onTimeout(callback.capture());
            callback.getValue().run();
            verify(heartbeat).cancel(false);
            verify(emitter, never()).complete();
            release.countDown();
            verify(emitter, timeout(3000)).complete();
        } finally { release.countDown(); service.shutdown(); }
    }
}
