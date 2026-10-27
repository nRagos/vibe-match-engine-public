package com.vibematch.service.youtube;

import com.vibematch.dto.*;
import com.vibematch.dto.gemini.*;
import com.vibematch.dto.imentiv.*;
import com.vibematch.dto.youtube.*;
import com.vibematch.model.enums.*;
import com.vibematch.service.*;
import com.vibematch.service.exception.EmotionAnalysisException;
import org.junit.jupiter.api.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Verifies scheduling and paid-job boundaries without calling either provider. */
class ImentivFallbackWorkflowTest {
    private final UUID id = UUID.randomUUID(), creator = UUID.randomUUID(), attempt = UUID.randomUUID();
    private final YoutubeAnalysisPersistenceService persistence = mock(YoutubeAnalysisPersistenceService.class);
    private final GeminiYoutubeVideoAnalysisService gemini = mock(GeminiYoutubeVideoAnalysisService.class);
    private final ImentivAudioEmotionService audio = mock(ImentivAudioEmotionService.class);
    private final ImentivTextEmotionService text = mock(ImentivTextEmotionService.class);
    private final ImentivVideoEmotionService video = mock(ImentivVideoEmotionService.class);
    private final YoutubeCandidateAnalysisService service = new YoutubeCandidateAnalysisService(persistence, gemini,
            new YoutubeCreatorAnalysisLockRegistry(), audio, text, null, null, video);
    private final Instant published = Instant.parse("2026-01-01T00:00:00Z");

    @BeforeEach void fixture() {
        when(persistence.getCreatorId(id)).thenReturn(creator);
        when(persistence.claim(eq(id), anyBoolean(), any())).thenReturn(new YoutubeAnalysisClaim(id,
                "https://youtu.be/jNQXAC9IVRw", published, false, 19, attempt));
        when(video.isEnabled()).thenReturn(true);
    }
    @AfterEach void close() { service.shutdown(); }

    private YoutubeVideoEmotionAnalysisResult geminiResult() {
        return new YoutubeVideoEmotionAnalysisResult(id, "fixture", "fixture", new PlutchikScores(.8,.5,.1,.1,.1,.1,.1,.4),
                "joy", .8, List.of(), List.of(), "A joyful spoken clip");
    }
    private ProviderEmotionResult reading() {
        return new ProviderEmotionResult(new ContentEmotionOutput(id.toString(), ContentSignalType.AUDIO_ANALYSIS,
                published, Map.of(ProfileEmotions.JOY,.8), 1), "fixture-job", List.of(), List.of());
    }

    @Test void healthyGeminiCompletesBeforeAnyImentivCallAndNeverBuysAVideoJob() throws Exception {
        var entered = new CountDownLatch(1); var release = new CountDownLatch(1);
        when(gemini.analyse(eq(id),anyString(),anyLong())).thenAnswer(call -> {
            entered.countDown(); assertTrue(release.await(3,TimeUnit.SECONDS)); return geminiResult();
        });
        when(audio.isEnabled()).thenReturn(true);
        when(audio.analyseDetailed(eq(id),anyString(),any(),any(),any(),any())).thenReturn(reading());
        var caller = Executors.newSingleThreadExecutor();
        try {
            var result = caller.submit(() -> service.analyse(id));
            assertTrue(entered.await(3,TimeUnit.SECONDS));
            verifyNoInteractions(video,audio,text);
            release.countDown(); result.get(3,TimeUnit.SECONDS);
            verify(audio).analyseDetailed(eq(id),anyString(),any(),any(),any(),any());
            verifyNoInteractions(video);
            verify(persistence).completeDetailed(eq(id),any(),any(),any(),eq(attempt));
        } finally { release.countDown(); caller.shutdownNow(); }
    }

    @Test void failedGeminiUsesOneMultimodalJobAndReplaysProviderAwareProgress() {
        when(gemini.analyse(eq(id),anyString(),anyLong())).thenThrow(new EmotionAnalysisException("Gemini unavailable"));
        var saved = new ImentivVideoJob("saved-video", "saved-audio", "saved-text", "SUBMITTED", published, published);
        when(persistence.existingVideoJob(id)).thenReturn(saved);
        when(video.analyse(eq(id),anyString(),eq(published),any(),eq(saved),any(),any())).thenAnswer(call -> {
            Instant deadline = call.getArgument(3);
            assertTrue(deadline.isAfter(Instant.now().plusSeconds(530)));
            @SuppressWarnings("unchecked") var record = (java.util.function.Consumer<ImentivVideoJob>) call.getArgument(5);
            record.accept(saved);
            @SuppressWarnings("unchecked") var progress = (java.util.function.BiConsumer<String,ProviderEmotionResult>) call.getArgument(6);
            progress.accept("imentiv-visual",reading()); progress.accept("imentiv",reading()); progress.accept("text",reading());
            return new ImentivVideoResult(reading(),reading(),reading(),List.of(),saved);
        });
        var events = new ArrayList<String>();
        service.analyse(id,false,(name,data)->events.add(name));
        assertTrue(events.containsAll(List.of("gemini-skipped","imentiv-fallback-started","imentiv-visual-complete","imentiv-complete","text-complete","aggregation-complete")));
        verify(persistence).recordVideoJob(id,attempt,saved);
        verify(persistence).completeDetailed(eq(id),isNull(),any(),any(),any(),eq(List.of()),eq(attempt),eq("IMENTIV_TRANSCRIPT"));
        verifyNoInteractions(audio,text);
    }

    @Test void invalidInputAndCancellationNeverStartPaidFallback() {
        when(gemini.analyse(eq(id),anyString(),anyLong())).thenThrow(new IllegalArgumentException("Invalid URL"));
        assertThrows(IllegalArgumentException.class,()->service.analyse(id));
        verifyNoInteractions(video,audio,text);
        reset(gemini);
        when(gemini.analyse(eq(id),anyString(),anyLong())).thenThrow(new CancellationException());
        assertThrows(CancellationException.class,()->service.analyse(id));
        verifyNoInteractions(video,audio,text);
    }

    @Test void unusableGeminiPayloadSelectsFullFallback() {
        when(gemini.analyse(eq(id),anyString(),anyLong())).thenReturn(new YoutubeVideoEmotionAnalysisResult(id,
                "fixture","fixture",new PlutchikScores(Double.NaN,.5,.1,.1,.1,.1,.1,.4),"joy",.8,List.of(),List.of(),"Summary"));
        when(video.analyse(eq(id),anyString(),any(),any(),any(),any(),any()))
                .thenReturn(new ImentivVideoResult(reading(),reading(),reading(),List.of(),null));
        service.analyse(id);
        verify(video).analyse(eq(id),anyString(),any(),any(),any(),any(),any());
        verifyNoInteractions(audio,text);
    }

    @Test void disabledFullFallbackRetainsTheExistingAudioOnlyPath() {
        when(video.isEnabled()).thenReturn(false);
        when(gemini.analyse(eq(id),anyString(),anyLong())).thenThrow(new EmotionAnalysisException("Gemini unavailable"));
        when(audio.isEnabled()).thenReturn(true);
        when(audio.analyseDetailed(eq(id),anyString(),any(),any(),any(),any())).thenReturn(reading());
        service.analyse(id);
        verify(video,never()).analyse(any(),anyString(),any(),any(),any(),any(),any());
        verify(persistence).completeDetailed(eq(id),isNull(),any(),any(),eq(attempt));
    }
}
