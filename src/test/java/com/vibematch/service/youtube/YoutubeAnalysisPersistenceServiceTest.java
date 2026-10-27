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
    @Test void recoveryStatusDoesNotClaimOrMutateRunningOrFailedWork() {
        var current = candidate("running", "2026-10-02T00:00:00Z");
        current.setAnalysisStartedAt(Instant.parse("2026-10-23T23:59:00Z"));
        assertEquals("ANALYSING", service.analysisStatus(current.getId()).analysisState());
        assertNull(service.analysisStatus(current.getId()).result());
        current.setAnalysisState(YoutubeAnalysisState.FAILED);
        current.setFailureDetails("Provider quota exhausted");
        var failed = service.analysisStatus(current.getId());
        assertEquals("FAILED", failed.analysisState());
        assertEquals("Provider quota exhausted", failed.failureDetails());
        assertNull(failed.result());
        verify(candidates, never()).saveAndFlush(any());
    }
    @Test void recoveryStatusMarksAnExpiredWorkerInterruptedWithoutStartingAnotherAttempt() {
        var current = candidate("expired", "2026-10-02T00:00:00Z");
        current.setAnalysisStartedAt(Instant.parse("2026-10-23T23:50:00Z"));
        assertEquals("INTERRUPTED", service.analysisStatus(current.getId()).analysisState());
        assertEquals(YoutubeAnalysisState.ANALYSING, current.getAnalysisState());
        verify(candidates, never()).saveAndFlush(any());
    }
    @Test void recoveryReturnsTheSameAuthoritativeSnapshotAsCompletedAnalysis() {
        var current = candidate("completed", "2026-10-02T00:00:00Z");
        current.setAnalysisState(YoutubeAnalysisState.ANALYSED);
        current.setAnalysedAt(Instant.parse("2026-10-23T23:59:00Z"));
        var status = service.analysisStatus(current.getId());
        assertEquals("ANALYSED", status.analysisState());
        assertEquals(service.getCompletedResult(current.getId()), status.result());
        verify(candidates, never()).saveAndFlush(any());
    }
    @Test void partialReadingUpdatesTheProfileOnlyForTheEmotionsItMeasured() {
        var current=candidate("partial","2026-10-02T00:00:00Z");
        var voice=new ProviderEmotionResult(new ContentEmotionOutput("voice",ContentSignalType.AUDIO_ANALYSIS,current.getPublishedAt(),Map.of(ProfileEmotions.JOY,.7),1),"voice-job",List.of(),List.of());
        var result=service.completeDetailed(current.getId(),null,voice,null,current.getAttemptId(),"TRANSCRIPT");
        assertEquals(.7,result.contentScores().get("joy"),1e-12);
        assertNull(result.contentScores().get("trust"));
        @SuppressWarnings("unchecked") ArgumentCaptor<List<ContentEmotionOutput>> readings=ArgumentCaptor.forClass(List.class);
        verify(handler).rebuildCreatorProfile(eq(creator),readings.capture());
        var measured=readings.getValue().getFirst().emotionScores();
        assertEquals(Set.of(ProfileEmotions.JOY),measured.keySet());
        assertEquals(.7,measured.get(ProfileEmotions.JOY),1e-9);
    }
    @Test void partialRefreshPreservesTheCompleteProfileAndItsOriginalEvidenceTime() {
        var current=candidate("retained","2026-10-02T00:00:00Z");
        var previousTime=Instant.parse("2026-10-03T00:00:00Z");
        var original=com.vibematch.service.support.EmotionBlend.snapshot(gemini(current),null,null);
        current.setAnalysisState(YoutubeAnalysisState.ANALYSED);current.setSourceSnapshot(original);
        current.setMappingVersion(EmotionBlend.VERSION);current.setAnalysedAt(previousTime);
        when(candidates.findById(current.getId())).thenReturn(Optional.of(current));
        creator.setEmotionalProfile(EmotionalProfile.builder().emotionalModel(CreatorEmotionalProfileBuilder.EMOTIONAL_MODEL_VERSION)
                .emotions(new EmotionVector(.8,.8,0,0,0,0,0,0)).build());
        var coverage=com.vibematch.service.support.ProfileEvidence.coverage(List.of(current));
        creator.getEmotionalProfile().setEvidenceCoverage(coverage);
        var scores=mock(VibeMatchScoreRepository.class);
        org.springframework.test.util.ReflectionTestUtils.setField(service,"scoreRepository",scores);
        var claim=service.claim(current.getId(),true);
        when(candidates.findAnalysedForProfileRebuild(creator.getId(),YoutubeAnalysisState.ANALYSED)).thenReturn(List.of(current));
        var partial=new ProviderEmotionResult(new ContentEmotionOutput("voice",ContentSignalType.AUDIO_ANALYSIS,current.getPublishedAt(),Map.of(ProfileEmotions.JOY,.2),1),"voice",List.of(),List.of());
        service.completeDetailed(current.getId(),null,partial,null,claim.attemptId());
        assertSame(original,current.getPreviousAnalysis());assertEquals(previousTime,current.getPreviousAnalysedAt());
        // The profile is rebuilt from the retained complete reading, not the partial refresh.
        @SuppressWarnings("unchecked") ArgumentCaptor<List<ContentEmotionOutput>> readings=ArgumentCaptor.forClass(List.class);
        verify(handler).rebuildCreatorProfile(eq(creator),readings.capture());
        assertEquals(.8,readings.getValue().getFirst().emotionScores().get(ProfileEmotions.JOY),1e-12);
        assertEquals(coverage,creator.getEmotionalProfile().getEvidenceCoverage());
        assertEquals(previousTime,creator.getEmotionalProfile().getEvidenceCoverage().lastAnalysedAt());
        assertEquals(.2,current.getSourceSnapshot().contentScores().get("joy"),1e-12);
    }
    @Test void videoJobUpdatesAreFencedAndResumeMetadataSurvivesAProviderFailure() {
        var current=candidate("job","2026-10-02T00:00:00Z");
        when(candidates.findById(current.getId())).thenReturn(Optional.of(current));
        var job=new com.vibematch.dto.imentiv.ImentivVideoJob("video-job","audio-job","text-job","PROCESSING",Instant.now(),Instant.now());
        assertThrows(YoutubeConflictException.class,()->service.recordVideoJob(current.getId(),UUID.randomUUID(),job));
        assertNull(current.getImentivVideoJobId());
        service.recordVideoJob(current.getId(),current.getAttemptId(),job);
        service.markFailed(current.getId(),current.getAttemptId(),new RuntimeException());
        assertEquals("video-job",current.getImentivVideoJobId());assertSame(job,service.existingVideoJob(current.getId()));
        assertThrows(YoutubeConflictException.class,()->service.recordVideoJob(current.getId(),current.getAttemptId(),job));
    }

    @Test void untimedFacialReadingsDoNotClaimVisualTimelineCoverage() {
        var current=candidate("untimed-faces","2026-10-02T00:00:00Z");
        var visual=new ProviderEmotionResult(new ContentEmotionOutput("visual",ContentSignalType.VISUAL_ANALYSIS,
                current.getPublishedAt(),Map.of(ProfileEmotions.JOY,.7),1),"video-job",List.of(),List.of());
        var result=service.completeDetailed(current.getId(),null,visual,null,null,List.of(),current.getAttemptId(),"IMENTIV_TRANSCRIPT");
        assertEquals("READY",result.sourceStatuses().get("imentivVisual"));
        assertNull(current.getTimelineSnapshot().visualProvider());
        assertTrue(current.getTimelineSnapshot().intervals().stream().allMatch(interval->interval.visualCoverage()==0));
        assertTrue(result.warnings().stream().anyMatch(warning->warning.contains("verified facial timestamps are unavailable")));
    }
    @Test void persistsAllSourcesReplaysBlendsOnceAndReturnsIdenticalCachedViews() {
        creator.setEmotionalProfile(EmotionalProfile.builder().emotionalModel(CreatorEmotionalProfileBuilder.EMOTIONAL_MODEL_VERSION)
                .emotions(new EmotionVector(.5,.5,0,0,0,0,0,0)).build());
        var scores=mock(VibeMatchScoreRepository.class);
        org.springframework.test.util.ReflectionTestUtils.setField(service,"scoreRepository",scores);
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
        var coverage=creator.getEmotionalProfile().getEvidenceCoverage();
        assertEquals(1,coverage.contributingVideoCount());
        assertEquals(current.getAnalysedAt(),coverage.lastAnalysedAt());
        assertEquals(Map.of("gemini",1,"imentivAudio",1,"imentivText",1),coverage.sourceVideoCounts());
        verify(scores).deleteByCreatorId(creator.getId());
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
    @Test void failedRefreshExposesItsReasonWithoutReplacingThePreviousTimeline() throws Exception {
        var current=candidate("video","2026-10-02T00:00:00Z");
        // Persisted timelines from before the status fields were added remain readable.
        var stored=new com.fasterxml.jackson.databind.ObjectMapper().readValue(
                "{\"status\":\"READY\",\"mappingVersion\":\""+EmotionBlend.VERSION+"\",\"durationSeconds\":4,\"intervalSeconds\":2,\"intervals\":[]}", VideoTimeline.class);
        current.setTimelineSnapshot(stored);current.setMappingVersion(EmotionBlend.VERSION);
        current.setAnalysisState(YoutubeAnalysisState.FAILED);current.setFailureDetails("Gemini unavailable (HTTP 503).");
        var result=service.timeline(current.getId());
        assertEquals("READY",result.status());assertEquals("FAILED",result.analysisState());assertTrue(result.failureDetails().contains("503"));
        assertSame(stored.intervals(),result.intervals());assertNull(current.getTimelineSnapshot().failureDetails());
    }
    @Test void expiredTimelineClaimsAreShownAsInterruptedRatherThanRunningForever() {
        var current=candidate("video","2026-10-02T00:00:00Z");
        current.setAnalysisStartedAt(Instant.parse("2026-10-23T23:00:00Z"));
        assertEquals("INTERRUPTED",service.timeline(current.getId()).analysisState());
    }
    @Test void usableVoiceCanProduceAPartialTimelineWithoutChangingAnyScoringInputs() {
        var current=candidate("voice-only","2026-10-02T00:00:00Z");
        current.setAnalysisState(YoutubeAnalysisState.FAILED);current.setMappingVersion("legacy");current.setJoy(.4);
        current.setFailureDetails("Gemini unavailable (HTTP 503).");
        when(candidates.findById(current.getId())).thenReturn(Optional.of(current));
        service.retainVoiceTimeline(current.getId(),current.getAttemptId(),voice(current));
        var result=service.timeline(current.getId());
        assertEquals("PARTIAL",result.status());assertEquals("FAILED",result.analysisState());
        assertEquals(.8,result.intervals().getFirst().scores().get("joy"));
        assertNull(result.intervals().getFirst().scores().get("trust"));assertNull(result.intervals().getFirst().scores().get("anticipation"));
        assertTrue(result.intervals().get(1).scores().values().stream().allMatch(Objects::isNull));
        assertEquals(.4,current.getJoy());assertEquals("legacy",current.getMappingVersion());assertNull(current.getSourceSnapshot());
        verifyNoInteractions(handler,creators);
    }
    @Test void voiceFallbackNeverReplacesAPreviousCompleteTimeline() {
        var current=candidate("complete-timeline","2026-10-02T00:00:00Z");
        current.setAnalysisState(YoutubeAnalysisState.FAILED);
        var full=new VideoTimeline("READY",EmotionBlend.VERSION,4,2,List.of());current.setTimelineSnapshot(full);
        when(candidates.findById(current.getId())).thenReturn(Optional.of(current));
        service.retainVoiceTimeline(current.getId(),current.getAttemptId(),voice(current));
        assertSame(full,current.getTimelineSnapshot());
    }
    private ProviderEmotionResult voice(YoutubeShortCandidate candidate) {
        var output=new ContentEmotionOutput("voice",ContentSignalType.AUDIO_ANALYSIS,candidate.getPublishedAt(),Map.of(ProfileEmotions.JOY,.8),1);
        var segment=new com.vibematch.dto.imentiv.ImentivAudioSegment(0.0,2000.0,1,null,
                new com.vibematch.dto.imentiv.ImentivAudioEmotions(.8,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0));
        return new ProviderEmotionResult(output,"retained-job",List.of(),List.of(segment));
    }
}
