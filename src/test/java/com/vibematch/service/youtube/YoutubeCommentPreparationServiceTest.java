package com.vibematch.service.youtube;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.vibematch.config.YoutubeApiProperties;
import com.vibematch.config.YoutubeCommentPreparationProperties;
import com.vibematch.dto.youtube.YoutubeCommentPreparationStatus;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class YoutubeCommentPreparationServiceTest {
    private final YoutubeCommentPreparationStore store = mock(YoutubeCommentPreparationStore.class);
    private final YoutubeCommentCollector collector = mock(YoutubeCommentCollector.class);
    private final YoutubeApiProperties api = new YoutubeApiProperties();
    private final Instant now = Instant.parse("2026-10-24T00:00:00Z");
    private final UUID candidate = UUID.randomUUID();
    private final UUID attempt = UUID.randomUUID();
    private final YoutubeCommentPreparationStatus queued = new YoutubeCommentPreparationStatus(
            candidate, attempt, "QUEUED", now, null, null, null);

    private YoutubeCommentPreparationService service(ThreadPoolExecutor executor) {
        api.setApiKey("test");
        return new YoutubeCommentPreparationService(store, collector, new ObjectMapper(), api,
                new YoutubeCommentPreparationProperties(), Clock.fixed(now, ZoneOffset.UTC), executor);
    }

    @Test
    void preparesWithoutAnyEmotionProviderOrProfileDependencies() throws Exception {
        var executor = YoutubeCommentPreparationService.newExecutor();
        var service = service(executor);
        try {
            var job = new YoutubeCommentPreparationStore.Job(candidate, attempt, "video");
            when(store.enqueue(candidate, now)).thenReturn(new YoutubeCommentPreparationStore.Start(queued, true));
            when(store.claim(eq(candidate), eq(attempt), any(), eq(now))).thenReturn(Optional.of(job));
            when(collector.collect(eq("video"), any())).thenReturn(new YoutubeCommentCollector.Collection(List.of(), 0, null));
            var completed = new CountDownLatch(1);
            doAnswer(call -> { completed.countDown(); return null; }).when(store).complete(eq(job), any(), any(),
                    eq("[]"), eq(now), eq(now), eq(29), eq(16777216L));
            assertEquals("QUEUED", service.prepare(candidate).status());
            assertTrue(completed.await(5, TimeUnit.SECONDS));
            verify(store, never()).fail(any(), any(), any(), any(), any());
        } finally { service.shutdown(); }
    }

    @Test
    void audienceAnalysisFailureLeavesTheDatasetReady() throws Exception {
        var audience = mock(YoutubeAudienceAnalysisService.class);
        api.setApiKey("test");
        // comments carry Instants, which need the java.time module Spring's own mapper registers
        var service = new YoutubeCommentPreparationService(store, collector, new ObjectMapper().findAndRegisterModules(), api,
                new YoutubeCommentPreparationProperties(), Clock.fixed(now, ZoneOffset.UTC),
                YoutubeCommentPreparationService.newExecutor(), audience);
        try {
            var job = new YoutubeCommentPreparationStore.Job(candidate, attempt, "video");
            var comments = List.of(new StoredYoutubeComment("c1", "Love this!", now, now));
            when(store.enqueue(candidate, now)).thenReturn(new YoutubeCommentPreparationStore.Start(queued, true));
            when(store.claim(eq(candidate), eq(attempt), any(), eq(now))).thenReturn(Optional.of(job));
            when(collector.collect(eq("video"), any())).thenReturn(new YoutubeCommentCollector.Collection(comments, 10, null));
            var analysed = new CountDownLatch(1);
            doAnswer(call -> { analysed.countDown(); throw new IllegalStateException("imentiv down"); })
                    .when(audience).analyse(candidate, comments);

            service.prepare(candidate);

            assertTrue(analysed.await(5, TimeUnit.SECONDS));
            verify(store).complete(eq(job), any(), any(), any(), eq(now), eq(now), eq(29), eq(16777216L));
            verify(store, after(500).never()).fail(any(), any(), any(), any(), any());
        } finally { service.shutdown(); }
    }

    @Test
    void rejectsSaturationAndLeavesAPersistedRetryableFailure() throws Exception {
        var executor = YoutubeCommentPreparationService.newExecutor();
        var release = new CountDownLatch(1);
        var running = new CountDownLatch(1);
        executor.execute(() -> {
            running.countDown();
            try { release.await(); } catch (InterruptedException ex) { Thread.currentThread().interrupt(); }
        });
        assertTrue(running.await(5, TimeUnit.SECONDS));
        for (int i = 0; i < 10; i++) executor.execute(() -> {});
        var service = service(executor);
        try {
            when(store.enqueue(candidate, now)).thenReturn(new YoutubeCommentPreparationStore.Start(queued, true));
            assertThrows(YoutubeCommentPreparationBusyException.class, () -> service.prepare(candidate));
            verify(store).fail(eq(candidate), eq(attempt), isNull(), contains("busy"), eq(now));
            verifyNoInteractions(collector);
        } finally { release.countDown(); service.shutdown(); }
    }

    @Test
    void startupRecoversPersistedWorkAndStatusDoesNotCreateANewAttempt() throws Exception {
        var service = service(YoutubeCommentPreparationService.newExecutor());
        try {
            var job = new YoutubeCommentPreparationStore.Job(candidate, attempt, "video");
            when(store.recoverable(now)).thenReturn(List.of(job), List.of());
            var claimed = new CountDownLatch(1);
            when(store.claim(eq(candidate), eq(attempt), any(), eq(now))).thenAnswer(call -> {
                claimed.countDown(); return Optional.empty();
            });
            service.startup();
            assertTrue(claimed.await(5, TimeUnit.SECONDS));
            when(store.status(candidate, now)).thenReturn(queued);
            assertEquals(queued, service.status(candidate));
            verify(store, never()).enqueue(any(), any());
        } finally { service.shutdown(); }
    }

    @Test
    void missingKeyDoesNotCreateAQueuedJob() {
        var service = service(YoutubeCommentPreparationService.newExecutor());
        try {
            api.setApiKey("");
            assertThrows(YoutubeConfigurationException.class, () -> service.prepare(candidate));
            verifyNoInteractions(store, collector);
        } finally { service.shutdown(); }
    }
}
