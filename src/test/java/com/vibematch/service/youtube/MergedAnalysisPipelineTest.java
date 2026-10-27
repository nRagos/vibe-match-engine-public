package com.vibematch.service.youtube;

import com.vibematch.dto.*;
import com.vibematch.dto.gemini.*;
import com.vibematch.dto.youtube.*;
import com.vibematch.model.enums.*;
import com.vibematch.service.*;
import com.vibematch.service.support.EmotionBlend;
import org.junit.jupiter.api.Test;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Offline merge contracts: transcript/fallback behaviour must retain canonical provenance. */
class MergedAnalysisPipelineTest {
    private final UUID id = UUID.randomUUID(), creatorId = UUID.randomUUID(), attempt = UUID.randomUUID();
    private final Instant published = Instant.parse("2026-10-26T00:00:00Z");
    private final YoutubeAnalysisPersistenceService persistence = mock(YoutubeAnalysisPersistenceService.class);
    private final GeminiYoutubeVideoAnalysisService gemini = mock(GeminiYoutubeVideoAnalysisService.class);
    private final ImentivAudioEmotionService audio = mock(ImentivAudioEmotionService.class);
    private final ImentivTextEmotionService text = mock(ImentivTextEmotionService.class);
    private final YoutubeTranscriptService transcript = mock(YoutubeTranscriptService.class);
    private final YoutubeCommentPreparationService comments = mock(YoutubeCommentPreparationService.class);
    private final Map<ProfileEmotions, Double> all = Map.of(ProfileEmotions.JOY,.8,ProfileEmotions.TRUST,.5,
            ProfileEmotions.FEAR,0.,ProfileEmotions.SURPRISE,.1,ProfileEmotions.SADNESS,0.,ProfileEmotions.DISGUST,0.,ProfileEmotions.ANGER,0.,ProfileEmotions.ANTICIPATION,.3);

    private YoutubeCandidateAnalysisService service() {
        when(persistence.getCreatorId(id)).thenReturn(creatorId);
        when(persistence.claim(eq(id),eq(false),any())).thenReturn(new YoutubeAnalysisClaim(id,"https://youtu.be/fixture",published,false,30,attempt));
        return new YoutubeCandidateAnalysisService(persistence,gemini,new YoutubeCreatorAnalysisLockRegistry(),audio,text,transcript,comments);
    }
    private ProviderEmotionResult reading(Map<ProfileEmotions,Double> scores) {
        return new ProviderEmotionResult(new ContentEmotionOutput(id.toString(),ContentSignalType.CAPTION_TEXT,published,scores,1),"job",List.of(),List.of());
    }

    @Test void transcriptTextCanCompleteAfterGeminiFailsAndRecordsItsInputKind() {
        try (var close = new Close(service())) {
            when(transcript.isEnabled()).thenReturn(true);when(text.isEnabled()).thenReturn(true);
            when(transcript.fetchTranscript(eq(id),anyString())).thenReturn(Optional.of("Spoken words"));
            var language=reading(all);
            when(text.analyseDetailed(id,"Spoken words",published)).thenReturn(language);
            when(gemini.analyse(eq(id),anyString(),anyLong())).thenThrow(new IllegalStateException("Video unavailable"));
            close.service.analyse(id);
            verify(persistence).completeDetailed(eq(id),isNull(),any(),eq(language),eq(attempt),eq("TRANSCRIPT"));
            verify(persistence,never()).markFailed(eq(id),any(),any());
        }
    }

    @Test void companionSignalsWaitForTheFinalGeminiResult() throws Exception {
        var release=new CountDownLatch(1);var started=new CountDownLatch(1);
        var caller=Executors.newSingleThreadExecutor();
        try (var close = new Close(service())) {
            when(audio.isEnabled()).thenReturn(true);
            when(gemini.analyse(eq(id),anyString(),anyLong())).thenAnswer(invocation -> {
                started.countDown();release.await(5,TimeUnit.SECONDS);
                return new YoutubeVideoEmotionAnalysisResult(id,"model","prompt",new PlutchikScores(.8,.5,0,.1,0,0,0,.3),"joy",.9,List.of(),List.of(),"Summary");
            });
            var voice=reading(Map.of(ProfileEmotions.JOY,.8));
            when(audio.analyseDetailed(eq(id),anyString(),eq(published),any(),any(),any())).thenAnswer(invocation -> {
                assertTrue(started.await(2,TimeUnit.SECONDS));return voice;
            });
            var events=new CopyOnWriteArrayList<String>();
            var result=caller.submit(()->close.service.analyse(id,false,(event,data)->events.add(event)));
            assertTrue(started.await(2,TimeUnit.SECONDS));
            verifyNoInteractions(audio,text,transcript);
            assertFalse(result.isDone());
            release.countDown();result.get(3,TimeUnit.SECONDS);
            verify(persistence).completeDetailed(eq(id),isNotNull(),eq(voice),any(),eq(attempt));
            assertTrue(events.contains("gemini-complete"));assertFalse(events.contains("gemini-skipped"));
        } finally {release.countDown();caller.shutdownNow();}
    }

    @Test void partialFallbackNeverInventsUnmeasuredEmotions() {
        var snapshot=EmotionBlend.snapshot(null,reading(Map.of(ProfileEmotions.JOY,.7)),null,"TRANSCRIPT");
        assertEquals(.7,snapshot.contentScores().get("joy"),1e-12);
        assertNull(snapshot.contentScores().get("trust"));assertNull(snapshot.contentScores().get("anticipation"));
        assertEquals("UNAVAILABLE",snapshot.sources().get("gemini").status());
        assertTrue(snapshot.effectiveWeights().get("trust").isEmpty());
    }

    private record Close(YoutubeCandidateAnalysisService service) implements AutoCloseable {
        @Override public void close() { service.shutdown(); }
    }
}
