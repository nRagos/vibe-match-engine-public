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
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.MOCK,properties={
        "spring.datasource.url=jdbc:postgresql://127.0.0.1:55432/emotion_live",
        "spring.datasource.username=postgres","spring.datasource.password=local-test-only",
        "youtube.api-key=","imentiv.audience.enabled=false","logging.level.root=WARN"})
@org.junit.jupiter.api.TestMethodOrder(org.junit.jupiter.api.MethodOrderer.OrderAnnotation.class)
class LiveEightEmotionPipelineTest {
    @Autowired YoutubeCandidateAnalysisService analysis;
    @Autowired YoutubeAnalysisPersistenceService persistence;
    @Autowired YoutubeShortCandidateRepository candidates;
    @Autowired CreatorRepository creators;
    @Autowired com.vibematch.service.ImentivTextEmotionService textService;
    @Autowired com.vibematch.service.ImentivAudioEmotionService audioService;
    @Autowired com.vibematch.service.GeminiCampaignVibeSuggestionService suggestions;
    @Autowired YoutubeAudienceStore audienceStore;
    @Autowired YoutubeCommentPreparationStore commentStore;

    @Test void livePublicCommentsCreateAudienceInsightWithoutChangingTheCreatorProfile() throws Exception {
        var candidate=candidates.findByYoutubeVideoId("jNQXAC9IVRw").orElseThrow();
        var creatorId=audienceStore.creatorIdForCandidate(candidate.getId()).orElseThrow();
        var before=persistence.getCompletedResult(candidate.getId());
        if (!audienceStore.findByCreatorIds(java.util.List.of(creatorId)).containsKey(creatorId)) {
            var dotenv=io.github.cdimascio.dotenv.Dotenv.configure().ignoreIfMissing().load();
            var api=new com.vibematch.config.YoutubeApiProperties();
            api.setApiKey(java.util.Optional.ofNullable(System.getenv("YOUTUBE_API_KEY")).orElse(dotenv.get("YOUTUBE_API_KEY")));
            var limits=new com.vibematch.config.YoutubeCommentPreparationProperties();
            limits.setMaxComments(10);limits.setMaxPages(1);limits.setMaxTextBytes(5000);
            var collector=new YoutubeCommentCollector(new YoutubeDataApiClient(org.springframework.web.client.RestClient.builder(),api),limits);
            var audience=new YoutubeAudienceAnalysisService(textService,audienceStore,true,5,5000);
            var preparation=new YoutubeCommentPreparationService(commentStore,collector,
                    new com.fasterxml.jackson.databind.ObjectMapper().findAndRegisterModules(),api,limits,audience);
            try {
                preparation.prepare(candidate.getId());
                long deadline=System.nanoTime()+java.util.concurrent.TimeUnit.MINUTES.toNanos(5);
                while (System.nanoTime()<deadline && !audienceStore.findByCreatorIds(java.util.List.of(creatorId)).containsKey(creatorId)) {
                    assertNotEquals("FAILED",preparation.status(candidate.getId()).status());
                    Thread.sleep(500);
                }
                assertEquals("READY",preparation.status(candidate.getId()).status());
            } finally { preparation.shutdown(); }
        }
        var audience=audienceStore.findByCreatorIds(java.util.List.of(creatorId)).get(creatorId);
        assertNotNull(audience);assertEquals(1,audience.shortsAnalysed());assertTrue(audience.commentCount()>=5);
        assertEquals(8,audience.plutchik().size());
        var after=persistence.getCompletedResult(candidate.getId());
        assertEquals(before.contentScores(),after.contentScores());assertEquals(before.creatorEmotionalProfile(),after.creatorEmotionalProfile());
        new com.fasterxml.jackson.databind.ObjectMapper().findAndRegisterModules().writerWithDefaultPrettyPrinter()
                .writeValue(java.nio.file.Path.of("target/final-qa/live-audience.json").toFile(),audience);
    }

    @Test void liveCampaignSuggestionHasCompleteRationaleAndIsCached() throws Exception {
        String brief="A joyful and reassuring travel campaign building anticipation for a weekend getaway.";
        var result=suggestions.suggest(brief);
        assertTrue(result.isUsable());
        var saved=new com.vibematch.dto.CampaignSuggestion("AI",result.getBrief(),result.getEmotionalProfile().values(),
                result.getSummary(),result.getRationales(),result.getModel(),result.getPromptVersion(),result.getGeneratedAt());
        assertTrue(saved.isValid());
        assertSame(result,suggestions.suggest(brief));
        new com.fasterxml.jackson.databind.ObjectMapper().findAndRegisterModules().writerWithDefaultPrettyPrinter()
                .writeValue(java.nio.file.Path.of("target/final-qa/live-campaign-suggestion.json").toFile(),result);
    }

    @Test @EnabledIfEnvironmentVariable(named="VIBEMATCH_LIVE_TEXT_JOB",matches="[a-f0-9-]{36}")
    void readsAnExistingCompletedTextJobWithoutSubmittingAnother() {
        var result=textService.analyseDetailed(UUID.randomUUID(),"Public smoke fixture summary",Instant.now(),System.getenv("VIBEMATCH_LIVE_TEXT_JOB"));
        assertEquals(8,result.output().emotionScores().size());assertFalse(result.nativeObservations().isEmpty());
        System.out.println("Live Imentiv text mapping: eight canonical dimensions, native labels="+result.nativeObservations().getFirst().size());
    }

    @Test @org.junit.jupiter.api.Order(1) void liveAndCachedResultsRetainAllThreeSourcesAndTheSameVideoBlend() throws Exception {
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
        new com.fasterxml.jackson.databind.ObjectMapper().findAndRegisterModules().writerWithDefaultPrettyPrinter()
                .writeValue(java.nio.file.Path.of("target/final-qa/live-pipeline.json").toFile(),live);
        assertEquals("READY",live.sourceStatuses().get("gemini"));
        assertEquals("READY",live.sourceStatuses().get("imentivAudio"));
        assertEquals("READY",live.sourceStatuses().get("imentivText"));
        assertEquals(8,live.contentScores().size());assertEquals(1,live.analysedContentCount());
        assertEquals(live.providerScores(),cached.providerScores());assertEquals(live.contentScores(),cached.contentScores());
        assertEquals(live.effectiveWeights(),cached.effectiveWeights());assertNull(live.providerScores().get("imentivAudio").get("trust"));
        var timeline=persistence.timeline(id);assertEquals("READY",timeline.status());assertEquals(10,timeline.intervals().size());
        System.out.println("Live provider statuses: "+live.sourceStatuses()+"; timeline intervals: "+timeline.intervals().size());
    }

    @Test @org.junit.jupiter.api.Order(2) void threeControlledGeminiFailuresFallBackToTheRealCompletedImentivJob() throws Exception {
        var candidate=candidates.findByYoutubeVideoId("jNQXAC9IVRw").orElseThrow();
        org.junit.jupiter.api.Assumptions.assumeTrue(candidate.getSourceSnapshot()!=null
                && "READY".equals(candidate.getSourceSnapshot().sourceStatuses().get("imentivAudio")),
                "A completed live Imentiv job is required before testing its fallback.");
        var attempts=new java.util.concurrent.CopyOnWriteArrayList<String>();
        var allModelsAttempted=new java.util.concurrent.CountDownLatch(1);
        var builder=org.springframework.web.client.RestClient.builder().requestInterceptor((request,body,execution)->{
            attempts.add(request.getURI().getPath());
            if(attempts.size()==3) allModelsAttempted.countDown();
            return new org.springframework.mock.http.client.MockClientHttpResponse(
                    "{\"error\":{\"code\":503,\"status\":\"UNAVAILABLE\"}}".getBytes(java.nio.charset.StandardCharsets.UTF_8),
                    org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE);
        });
        var client=new com.vibematch.service.GeminiGenerateContentClient(builder,"controlled-fault-no-network", "gemini-3.8-flash",
                "gemini-3.6-flash,gemini-3.5-flash-lite",0,60);
        var mapper=new com.fasterxml.jackson.databind.ObjectMapper().findAndRegisterModules();
        var gemini=new com.vibematch.service.GeminiYoutubeVideoAnalysisService(mapper,client);
        // The provider remains real; only release timing is controlled so the test
        // can observe all three Gemini failures before the faster cached audio wins.
        var gatedAudio=org.mockito.Mockito.mock(com.vibematch.service.ImentivAudioEmotionService.class);
        org.mockito.Mockito.when(gatedAudio.isEnabled()).thenReturn(audioService.isEnabled());
        org.mockito.Mockito.when(gatedAudio.analyseDetailed(org.mockito.ArgumentMatchers.eq(candidate.getId()),
                org.mockito.ArgumentMatchers.anyString(),org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any())).thenAnswer(invocation->{
            var result=audioService.analyseDetailed(invocation.getArgument(0),invocation.getArgument(1),invocation.getArgument(2),
                    invocation.getArgument(3),invocation.getArgument(4),invocation.getArgument(5));
            assertTrue(allModelsAttempted.await(5,java.util.concurrent.TimeUnit.SECONDS));return result;
        });
        var fallback=new YoutubeCandidateAnalysisService(persistence,gemini,new YoutubeCreatorAnalysisLockRegistry(),gatedAudio,null);
        try {
            var result=fallback.analyse(candidate.getId(),true);
            assertEquals(3,attempts.size());
            assertEquals("UNAVAILABLE",result.sourceStatuses().get("gemini"));
            assertEquals("READY",result.sourceStatuses().get("imentivAudio"));
            assertNull(result.contentScores().get("trust"));assertNull(result.contentScores().get("anticipation"));
            assertTrue(result.contentScores().values().stream().anyMatch(java.util.Objects::nonNull));
            mapper.writerWithDefaultPrettyPrinter().writeValue(java.nio.file.Path.of("target/final-qa/live-imentiv-fallback.json").toFile(),
                    java.util.Map.of("geminiFailuresInjected",true,"geminiAttempts",attempts,"imentivJobReused",true,
                            "sourceStatuses",result.sourceStatuses(),"contentScores",result.contentScores()));
        } finally { fallback.shutdown(); }
    }
}
