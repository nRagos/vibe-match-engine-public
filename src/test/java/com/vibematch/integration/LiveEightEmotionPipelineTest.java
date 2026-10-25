package com.vibematch.integration;

import com.vibematch.model.*;
import com.vibematch.model.enums.*;
import com.vibematch.repository.*;
import com.vibematch.service.youtube.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

/** One opt-in real-provider smoke test on a fixed disposable local database. Reuses completed results. */
@EnabledIfEnvironmentVariable(named="VIBEMATCH_LIVE_VIDEO",matches="true")
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.NONE,properties={
        "spring.datasource.url=jdbc:postgresql://127.0.0.1:55432/emotion_live",
        "spring.datasource.username=postgres","spring.datasource.password=local-test-only"})
class LiveEightEmotionPipelineTest {
    @Autowired YoutubeCandidateAnalysisService analysis;
    @Autowired YoutubeAnalysisPersistenceService persistence;
    @Autowired YoutubeShortCandidateRepository candidates;
    @Autowired CreatorRepository creators;
    @Autowired com.vibematch.service.ImentivTextEmotionService textService;

    @Test @EnabledIfEnvironmentVariable(named="VIBEMATCH_LIVE_TEXT_JOB",matches="[a-f0-9-]{36}")
    void readsAnExistingCompletedTextJobWithoutSubmittingAnother() {
        var result=textService.analyseDetailed(UUID.randomUUID(),"Public smoke fixture summary",Instant.now(),System.getenv("VIBEMATCH_LIVE_TEXT_JOB"));
        assertEquals(8,result.output().emotionScores().size());assertFalse(result.nativeObservations().isEmpty());
        System.out.println("Live Imentiv text mapping: eight canonical dimensions, native labels="+result.nativeObservations().getFirst().size());
    }

    @Test void liveAndCachedResultsRetainAllThreeSourcesAndTheSameVideoBlend() {
        UUID id;
        var existing=candidates.findByYoutubeVideoId("jNQXAC9IVRw");
        if (existing.isEmpty()) {
            var creator=Creator.builder().name("Local provider smoke test").build();
            var account=new YoutubeAccount("@local-provider-test",0L,BigDecimal.ZERO,false);
            creator.addSocialMediaAccount(account);creators.saveAndFlush(creator);
            var candidate=new YoutubeShortCandidate();candidate.setYoutubeAccount(account);
            candidate.setYoutubeVideoId("jNQXAC9IVRw");candidate.setWatchUrl("https://www.youtube.com/watch?v=jNQXAC9IVRw");
            candidate.setTitle("Public provider smoke fixture");candidate.setDurationSeconds(19);candidate.setPublishedAt(Instant.parse("2026-01-01T00:00:00Z"));
            candidate.setFetchedAt(Instant.now());candidate.setConfidence(YoutubeShortConfidence.HIGH);
            candidate.setClassificationReason("Public 19-second integration fixture");candidate.setAnalysisState(YoutubeAnalysisState.PENDING);
            id=candidates.saveAndFlush(candidate).getId();
        } else id=existing.orElseThrow().getId();
        if (System.getenv("VIBEMATCH_REUSE_AUDIO_JOB") != null) {
            var candidate=candidates.findById(id).orElseThrow();candidate.setImentivAudioJobId(System.getenv("VIBEMATCH_REUSE_AUDIO_JOB"));candidates.saveAndFlush(candidate);
        }
        var live=analysis.analyse(id, Boolean.parseBoolean(System.getenv("VIBEMATCH_LIVE_REFRESH")));var cached=analysis.analyse(id);
        assertEquals("READY",live.sourceStatuses().get("gemini"));
        assertEquals("READY",live.sourceStatuses().get("imentivAudio"));
        assertEquals("READY",live.sourceStatuses().get("imentivText"));
        assertEquals(8,live.contentScores().size());assertEquals(1,live.analysedContentCount());
        assertEquals(live.providerScores(),cached.providerScores());assertEquals(live.contentScores(),cached.contentScores());
        assertEquals(live.effectiveWeights(),cached.effectiveWeights());assertNull(live.providerScores().get("imentivAudio").get("trust"));
        var timeline=persistence.timeline(id);assertEquals("READY",timeline.status());assertEquals(10,timeline.intervals().size());
        System.out.println("Live provider statuses: "+live.sourceStatuses()+"; timeline intervals: "+timeline.intervals().size());
    }
}
