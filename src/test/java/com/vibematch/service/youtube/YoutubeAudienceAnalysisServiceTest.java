package com.vibematch.service.youtube;

import com.vibematch.dto.ContentEmotionOutput;
import com.vibematch.model.enums.ContentSignalType;
import com.vibematch.model.enums.ProfileEmotions;
import com.vibematch.service.ImentivTextEmotionService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class YoutubeAudienceAnalysisServiceTest {

    private static final Instant NOW = Instant.parse("2026-10-26T00:00:00Z");

    private final ImentivTextEmotionService imentiv = mock(ImentivTextEmotionService.class);
    private final YoutubeAudienceStore store = mock(YoutubeAudienceStore.class);

    private YoutubeAudienceAnalysisService service(int minComments) {
        when(imentiv.isEnabled()).thenReturn(true);
        return new YoutubeAudienceAnalysisService(imentiv, store, true, minComments, 20_000,
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private static StoredYoutubeComment comment(String text) {
        return new StoredYoutubeComment(UUID.randomUUID().toString(), text, NOW, NOW);
    }

    @Test
    void buildsOnePunctuatedLinePerCommentAndDropsEmojiOnlyOnes() {
        var text = YoutubeAudienceAnalysisService.buildText(List.of(
                comment("love this"),
                comment("🔥🔥🔥"),
                comment("  so\nhelpful!  "),
                comment("what camera is that?")), 20_000);

        assertEquals("love this.\nso helpful!\nwhat camera is that?", text.text());
        assertEquals(3, text.commentCount());
        assertFalse(text.truncated());
    }

    @Test
    void stopsAtTheCharacterCapAndFlagsTruncation() {
        var text = YoutubeAudienceAnalysisService.buildText(List.of(
                // "first comment.\n" is 15 chars and "second comment." 15 more, so 31 fits two
                comment("first comment"), comment("second comment"), comment("third comment")), 31);

        assertEquals("first comment.\nsecond comment.", text.text());
        assertEquals(2, text.commentCount());
        assertTrue(text.truncated());
    }

    @Test
    void rollupWeightsEachShortByItsCommentCount() {
        var rollup = YoutubeAudienceAnalysisService.rollup(List.of(
                new YoutubeAudienceStore.Scores(30, Map.of("joy", 0.9), Map.of("admiration", 0.6)),
                new YoutubeAudienceStore.Scores(10, Map.of("joy", 0.1), Map.of("admiration", 0.2))));

        assertEquals(40, rollup.commentCount());
        assertEquals(0.7, rollup.plutchik().get("joy"), 1e-9); // (0.9*30 + 0.1*10) / 40
        assertEquals(0.5, rollup.raw().get("admiration"), 1e-9);
    }

    @Test
    void skipsShortsWithTooFewUsableComments() {
        service(5).analyse(UUID.randomUUID(), List.of(comment("nice"), comment("😂"), comment("cool")));

        verify(imentiv, never()).analyseTextDetailed(any(), any(), any());
        verifyNoInteractions(store);
    }

    @Test
    void storesTheShortReadingAndRefreshesTheCreatorRollup() {
        UUID candidateId = UUID.randomUUID();
        UUID creatorId = UUID.randomUUID();
        List<StoredYoutubeComment> comments = IntStream.range(0, 6).mapToObj(i -> comment("great video " + i)).toList();
        when(store.creatorIdForCandidate(candidateId)).thenReturn(Optional.of(creatorId));
        ContentEmotionOutput mapped = ContentEmotionOutput.defaultImportance(candidateId.toString(),
                ContentSignalType.CAPTION_TEXT, NOW, Map.of(ProfileEmotions.JOY, 0.8));
        when(imentiv.analyseTextDetailed(eq(candidateId), any(), isNull()))
                .thenReturn(new ImentivTextEmotionService.DetailedTextAnalysis(mapped, Map.of("admiration", 0.4)));
        var stored = new YoutubeAudienceStore.Scores(6, Map.of("joy", 0.8), Map.of("admiration", 0.4));
        when(store.shortsForCreator(creatorId)).thenReturn(List.of(stored));

        service(5).analyse(candidateId, comments);

        ArgumentCaptor<YoutubeAudienceStore.Scores> shortScores = ArgumentCaptor.forClass(YoutubeAudienceStore.Scores.class);
        verify(store).saveShort(eq(candidateId), shortScores.capture(), eq(false), eq(NOW));
        assertEquals(6, shortScores.getValue().commentCount());
        assertEquals(0.8, shortScores.getValue().plutchik().get("joy"));
        assertEquals(0.4, shortScores.getValue().raw().get("admiration"));
        verify(store).saveCreator(eq(creatorId), eq(1), any(), eq(NOW));
    }

    @Test
    void doesNothingWhenDisabled() {
        var disabled = new YoutubeAudienceAnalysisService(imentiv, store, false, 1, 20_000, Clock.systemUTC());

        disabled.analyse(UUID.randomUUID(), List.of(comment("great")));

        verifyNoInteractions(store);
        verify(imentiv, never()).analyseTextDetailed(any(), any(), any());
        verify(store, never()).saveCreator(any(), anyInt(), any(), any());
        verify(store, never()).saveShort(any(), any(), anyBoolean(), any());
    }
}
