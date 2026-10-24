package com.vibematch.service.youtube;

import com.vibematch.dto.*;
import com.vibematch.dto.gemini.*;
import com.vibematch.dto.youtube.*;
import com.vibematch.model.*;
import com.vibematch.model.enums.*;
import com.vibematch.repository.*;
import com.vibematch.service.*;
import com.vibematch.service.support.EmotionBlend;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class YoutubeAnalysisPersistenceServiceTest {
    private final YoutubeShortCandidateRepository candidates=mock(YoutubeShortCandidateRepository.class);
    private final CreatorRepository creators=mock(CreatorRepository.class);
    private final EmotionalProfileHandler handler=mock(EmotionalProfileHandler.class);
    private final Creator creator=Creator.builder().id(UUID.randomUUID()).name("Creator").build();
    private final YoutubeAnalysisPersistenceService service=new YoutubeAnalysisPersistenceService(candidates,creators,handler,null,Clock.fixed(Instant.parse("2026-10-24T00:00:00Z"),ZoneOffset.UTC));
    private YoutubeShortCandidate candidate(String video, String date) {
        var account=new YoutubeAccount("@creator",1000L,BigDecimal.ZERO,false);account.setCreator(creator);
        var candidate=new YoutubeShortCandidate();candidate.setId(UUID.randomUUID());candidate.setYoutubeAccount(account);candidate.setYoutubeVideoId(video);
        candidate.setPublishedAt(Instant.parse(date));candidate.setDurationSeconds(4);candidate.setAnalysisState(YoutubeAnalysisState.ANALYSING);candidate.setAttemptId(UUID.randomUUID());
        when(candidates.findCreatorIdByCandidateId(candidate.getId())).thenReturn(Optional.of(creator.getId()));
        when(creators.findByIdForUpdate(creator.getId())).thenReturn(Optional.of(creator));
        when(candidates.findDetailedById(candidate.getId())).thenReturn(Optional.of(candidate));
        return candidate;
    }
    private YoutubeVideoEmotionAnalysisResult gemini(YoutubeShortCandidate candidate) {
        return new YoutubeVideoEmotionAnalysisResult(candidate.getId(),"test-model","test-prompt",new PlutchikScores(.8,.8,0,0,0,0,0,0),"joy",1,List.of(),List.of(),"Summary");
    }
    @Test void persistsAllSourcesReplaysBlendsOnceAndReturnsIdenticalCachedViews() {
        var current=candidate("current","2026-10-02T00:00:00Z");
        var legacy=candidate("legacy","2026-10-01T00:00:00Z");legacy.setAnalysisState(YoutubeAnalysisState.ANALYSED);
        when(candidates.findAnalysedForProfileRebuild(creator.getId(),YoutubeAnalysisState.ANALYSED)).thenReturn(List.of(current,legacy,current));
        var audio=new ProviderEmotionResult(new ContentEmotionOutput("audio",ContentSignalType.AUDIO_ANALYSIS,current.getPublishedAt(),Map.of(ProfileEmotions.JOY,.2),1),"audio-job",List.of(Map.of("happy",.2)),List.of());
        var text=new ProviderEmotionResult(new ContentEmotionOutput("text",ContentSignalType.CAPTION_TEXT,current.getPublishedAt(),Map.of(ProfileEmotions.JOY,.5),1),"text-job",List.of(Map.of("joy",.5)),List.of());
        var result=service.completeDetailed(current.getId(),gemini(current),audio,text,current.getAttemptId());
        assertEquals(.55,result.contentScores().get("joy"),1e-9);
        assertEquals(.2,result.providerScores().get("imentivAudio").get("joy"));
        assertNull(result.providerScores().get("imentivAudio").get("trust"));
        assertEquals("audio-job",current.getSourceSnapshot().sources().get("imentivAudio").providerId());
        assertEquals(EmotionBlend.VERSION,current.getMappingVersion());
        var readings=ArgumentCaptor.forClass(List.class);verify(handler).rebuildCreatorProfile(eq(creator),readings.capture());
        assertEquals(1,readings.getValue().size());assertEquals(.55,((ContentEmotionOutput)readings.getValue().getFirst()).emotionScores().get(ProfileEmotions.JOY),1e-9);
        var cached=service.getCompletedResult(current.getId());
        assertEquals(result.providerScores(),cached.providerScores());assertEquals(result.contentScores(),cached.contentScores());assertEquals(result.effectiveWeights(),cached.effectiveWeights());
    }
    @Test void obsoleteAttemptCannotOverwriteOrFailANewerClaim() {
        var current=candidate("video","2026-10-02T00:00:00Z");var obsolete=UUID.randomUUID();
        assertThrows(YoutubeConflictException.class,()->service.completeDetailed(current.getId(),gemini(current),null,null,obsolete));
        when(candidates.findById(current.getId())).thenReturn(Optional.of(current));
        service.markFailed(current.getId(),obsolete,new RuntimeException());
        assertEquals(YoutubeAnalysisState.ANALYSING,current.getAnalysisState());verifyNoInteractions(handler);
    }
    @Test void interruptedClaimsExpireAndFreshClaimsCoalesce() {
        var current=candidate("video","2026-10-02T00:00:00Z");
        when(candidates.findById(current.getId())).thenReturn(Optional.of(current));
        current.setAnalysisStartedAt(Instant.parse("2026-10-23T23:59:00Z"));
        assertThrows(YoutubeConflictException.class,()->service.claim(current.getId()));
        current.setAnalysisStartedAt(Instant.parse("2026-10-23T23:00:00Z"));
        var token=current.getAttemptId();assertFalse(service.claim(current.getId()).alreadyAnalysed());assertNotEquals(token,current.getAttemptId());
    }
}
