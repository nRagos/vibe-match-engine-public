package com.vibematch.service.youtube;

import com.vibematch.config.YoutubeCommentPreparationProperties;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.http.HttpStatus;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class YoutubeCommentCollectorTest {
    private final YoutubeDataApiClient api = mock(YoutubeDataApiClient.class);
    private final YoutubeCommentPreparationProperties limits = new YoutubeCommentPreparationProperties();
    private final YoutubeCommentCollector collector = new YoutubeCommentCollector(api, limits, millis -> {});
    private final Runnable heartbeat = mock(Runnable.class);

    static YoutubeCommentSnapshot comment(String id, String text) {
        return new YoutubeCommentSnapshot(id, "dQw4w9WgXcQ", null, text, "not retained", "not retained", 10,
                Instant.parse("2026-10-01T00:00:00Z"), Instant.parse("2026-10-02T00:00:00Z"), 25);
    }

    @Test
    void pagesDeduplicatesAndPreservesExactUnicodeAndLinesWithoutFetchingReplies() {
        var one = comment("one", "Happy 💛\nSecond line.");
        when(api.fetchComments("video", 100, null)).thenReturn(new YoutubeCommentPage(List.of(one), "next"));
        when(api.fetchComments("video", 100, "next")).thenReturn(new YoutubeCommentPage(List.of(one, comment("two", "😢")), null));
        var result = collector.collect("video", heartbeat);
        assertEquals(2, result.comments().size());
        assertEquals(one.text(), result.comments().getFirst().text());
        assertEquals((one.text() + "😢").getBytes(java.nio.charset.StandardCharsets.UTF_8).length, result.textBytes());
        assertFalse(result.sampled());
        verify(heartbeat, times(2)).run();
        verify(api, never()).fetchCommentReplies(any(), anyInt(), any());
    }

    @Test
    void textBudgetNeverTruncatesACommentAndUsesUtf8Bytes() {
        limits.setMaxTextBytes(4);
        when(api.fetchComments("video", 100, null)).thenReturn(new YoutubeCommentPage(
                List.of(comment("one", "💛"), comment("two", "a")), null));
        var result = collector.collect("video", heartbeat);
        assertEquals(List.of(new StoredYoutubeComment("one", "💛", comment("one", "").publishedAt(),
                comment("one", "").updatedAt())), result.comments());
        assertEquals(4, result.textBytes());
        assertEquals("TEXT_BUDGET", result.limitReason());
    }

    @Test
    void commentLimitIdentifiesAnUncollectedTailInTheSamePage() {
        limits.setMaxComments(1);
        when(api.fetchComments("video", 100, null)).thenReturn(new YoutubeCommentPage(
                List.of(comment("one", "a"), comment("two", "b")), null));
        assertEquals("COMMENT_LIMIT", collector.collect("video", heartbeat).limitReason());
    }

    @Test
    void exactLimitAtEndIsCompleteButProviderContinuationMeansSample() {
        limits.setMaxComments(1);
        when(api.fetchComments("video", 100, null)).thenReturn(new YoutubeCommentPage(List.of(comment("one", "a")), null));
        assertFalse(collector.collect("video", heartbeat).sampled());
        when(api.fetchComments("video", 100, null)).thenReturn(new YoutubeCommentPage(List.of(comment("one", "a")), "more"));
        assertEquals("COMMENT_LIMIT", collector.collect("video", heartbeat).limitReason());
    }

    @Test
    void pageLimitAndEmptyCollectionsHaveDistinctCoverage() {
        limits.setMaxPages(1);
        when(api.fetchComments("video", 100, null)).thenReturn(new YoutubeCommentPage(List.of(), "next"));
        assertEquals("PAGE_LIMIT", collector.collect("video", heartbeat).limitReason());
        when(api.fetchComments("video", 100, null)).thenReturn(new YoutubeCommentPage(List.of(), null));
        var empty = collector.collect("video", heartbeat);
        assertTrue(empty.comments().isEmpty());
        assertFalse(empty.sampled());
    }

    @Test
    void repeatedTokensFailRatherThanProduceAPartialReadyDataset() {
        when(api.fetchComments("video", 100, null)).thenReturn(new YoutubeCommentPage(List.of(), "repeat"));
        when(api.fetchComments("video", 100, "repeat")).thenReturn(new YoutubeCommentPage(List.of(), "repeat"));
        assertThrows(YoutubeApiException.class, () -> collector.collect("video", heartbeat));
    }

    @Test
    void retriesOnlyTransientFailuresAndRenewsTheLeaseBeforeEveryAttempt() {
        var transientError = new YoutubeApiException("server", new HttpServerErrorException(HttpStatus.BAD_GATEWAY));
        when(api.fetchComments("video", 100, null)).thenThrow(transientError).thenReturn(new YoutubeCommentPage(List.of(), null));
        collector.collect("video", heartbeat);
        verify(heartbeat, times(2)).run();
        reset(api);
        when(api.fetchComments("video", 100, null)).thenThrow(new YoutubeQuotaExceededException("quota", null));
        assertThrows(YoutubeQuotaExceededException.class, () -> collector.collect("video", heartbeat));
        verify(api, times(1)).fetchComments("video", 100, null);
    }

    @Test
    void transientRetriesAreBounded() {
        when(api.fetchComments("video", 100, null)).thenThrow(new YoutubeApiException("server",
                new HttpServerErrorException(HttpStatus.SERVICE_UNAVAILABLE)));
        assertThrows(YoutubeApiException.class, () -> collector.collect("video", heartbeat));
        verify(api, times(4)).fetchComments("video", 100, null);
    }
}
