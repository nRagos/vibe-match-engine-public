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

/**
 * Offline contracts for the analysis flow: Gemini, Imentiv audio and Imentiv text run together,
 * cover for one another, and Gemini is not waited on once the Imentiv analyses have finished.
 */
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

    @Test void geminiAndImentivRunAtTheSameTime() throws Exception {
        var audioStarted=new CountDownLatch(1);var geminiDone=new CountDownLatch(1);
        try (var close = new Close(service())) {
            when(audio.isEnabled()).thenReturn(true);
            var voice=reading(Map.of(ProfileEmotions.JOY,.8));
            // Imentiv audio finishes only after Gemini has reported, and Gemini reports only after
            // audio has started, so the two calls must be in flight together.
            when(audio.analyseDetailed(eq(id),anyString(),eq(published),any(),any(),any())).thenAnswer(invocation -> {
                audioStarted.countDown();assertTrue(geminiDone.await(3,TimeUnit.SECONDS));return voice;
            });
            when(gemini.analyse(eq(id),anyString(),anyLong())).thenAnswer(invocation -> {
                assertTrue(audioStarted.await(3,TimeUnit.SECONDS));
                return new YoutubeVideoEmotionAnalysisResult(id,"model","prompt",new PlutchikScores(.8,.5,0,.1,0,0,0,.3),"joy",.9,List.of(),List.of(),"Summary");
            });
            var events=new CopyOnWriteArrayList<String>();
            close.service.analyse(id,false,(event,data)->{ events.add(event); if (event.equals("gemini-complete")) geminiDone.countDown(); });
            verify(persistence).completeDetailed(eq(id),isNotNull(),eq(voice),any(),eq(attempt),eq("TRANSCRIPT"));
            assertTrue(events.contains("gemini-complete"));assertFalse(events.contains("gemini-skipped"));
        } finally {geminiDone.countDown();}
    }

    @Test void doesNotWaitForGeminiOnceImentivHasFinished() throws Exception {
        var hang=new CountDownLatch(1);
        try (var close = new Close(service())) {
            when(audio.isEnabled()).thenReturn(true);
            var voice=reading(Map.of(ProfileEmotions.JOY,.8));
            when(audio.analyseDetailed(eq(id),anyString(),eq(published),any(),any(),any())).thenReturn(voice);
            when(gemini.analyse(eq(id),anyString(),anyLong())).thenAnswer(invocation -> { hang.await(10,TimeUnit.SECONDS); return null; });
            var events=new CopyOnWriteArrayList<String>();
            assertTimeoutPreemptively(Duration.ofSeconds(5),()->close.service.analyse(id,false,(event,data)->events.add(event)));
            verify(persistence).completeDetailed(eq(id),isNull(),eq(voice),any(),eq(attempt),eq("TRANSCRIPT"));
            assertTrue(events.contains("gemini-skipped"));assertFalse(events.contains("gemini-complete"));
        } finally {hang.countDown();}
    }

    @Test void imentivAudioCoversAFailedGemini() {
        try (var close = new Close(service())) {
            when(audio.isEnabled()).thenReturn(true);
            var voice=reading(Map.of(ProfileEmotions.JOY,.8));
            when(audio.analyseDetailed(eq(id),anyString(),eq(published),any(),any(),any())).thenReturn(voice);
            when(gemini.analyse(eq(id),anyString(),anyLong())).thenThrow(new IllegalStateException("HTTP 503"));
            close.service.analyse(id);
            verify(persistence).completeDetailed(eq(id),isNull(),eq(voice),any(),eq(attempt),eq("TRANSCRIPT"));
            verify(persistence,never()).markFailed(eq(id),any(),any());
        }
    }

    @Test void textNeverFallsBackToGeminisSummary() {
        try (var close = new Close(service())) {
            when(text.isEnabled()).thenReturn(true);when(transcript.isEnabled()).thenReturn(false);
            when(gemini.analyse(eq(id),anyString(),anyLong())).thenReturn(new YoutubeVideoEmotionAnalysisResult(id,"model","prompt",
                    new PlutchikScores(.8,.5,0,.1,0,0,0,.3),"joy",.9,List.of(),List.of(),"A summary that must not be analysed"));
            var events=new CopyOnWriteArrayList<Object>();
            close.service.analyse(id,false,(event,data)->{ if (event.equals("text-skipped")) events.add(data); });
            verify(text,never()).analyseDetailed(any(),anyString(),any());
            assertTrue(events.getFirst().toString().contains("NO_TRANSCRIPT_SERVICE"));
        }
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
