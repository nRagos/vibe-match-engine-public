package com.vibematch.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.vibematch.model.*;
import com.vibematch.model.enums.*;
import com.vibematch.repository.*;
import com.vibematch.service.*;
import com.vibematch.service.youtube.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.client.MockClientHttpResponse;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * Opt-in paid smoke check: one short public video, one new submission at most.
 * All later invocations reuse the job persisted in this disposable local database.
 * Gemini faults are local fixtures; companion services must never be called.
 *
 * @author Gabriel Chetty
 */
@EnabledIfEnvironmentVariable(named="VIBEMATCH_LIVE_FULL_FALLBACK",matches="true")
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.MOCK,properties={
        "spring.datasource.url=jdbc:postgresql://127.0.0.1:55432/emotion_fallback_live",
        "spring.datasource.username=postgres","spring.datasource.password=local-test-only",
        "spring.jpa.hibernate.ddl-auto=validate","spring.flyway.enabled=true",
        "gemini.api-key=","youtube.api-key=","imentiv.audience.enabled=false","logging.level.root=WARN"})
class LiveImentivVideoFallbackTest {
    @Autowired YoutubeAnalysisPersistenceService persistence;
    @Autowired YoutubeShortCandidateRepository candidates;
    @Autowired CreatorRepository creators;
    @Autowired Environment environment;
    @Autowired ObjectMapper mapper;

    @Test void threeGeminiFailuresUseOneVideoJobAndItsLinkedModalities() throws Exception {
        var candidate = fixture();
        var priorJob = persistence.existingVideoJob(candidate.getId());
        if (priorJob != null && priorJob.videoId() == null)
            fail("An uncertain saved submission requires provider reconciliation; this test will not submit again");
        var requests = new AtomicInteger();
        var submitted = new AtomicInteger();
        var geminiAttempts = new ArrayList<String>();
        var geminiTransport = RestClient.builder().requestInterceptor((request,body,execution)->{
            geminiAttempts.add(request.getURI().getPath());
            return new MockClientHttpResponse("{\"error\":{\"code\":503,\"status\":\"UNAVAILABLE\"}}"
                    .getBytes(StandardCharsets.UTF_8),HttpStatus.SERVICE_UNAVAILABLE);
        });
        var gemini = new GeminiYoutubeVideoAnalysisService(mapper,new GeminiGenerateContentClient(geminiTransport,
                "offline-fault-injection","qa-primary","qa-secondary,qa-tertiary",0,60));
        var transport = RestClient.builder().requestInterceptor((request,body,execution)->{
            requests.incrementAndGet();
            if (request.getMethod() == org.springframework.http.HttpMethod.POST) {
                assertNull(priorJob,"A saved fixture must never purchase another video job");
                assertEquals("/v2/videos",request.getURI().getPath(),"No additional audio/text purchases are allowed");
                assertTrue(submitted.incrementAndGet() <= 1,"Only one new video submission is allowed");
            }
            return execution.execute(request,body);
        });
        var video = new ImentivVideoEmotionService(transport,mapper,environment.getProperty("imentiv.api-key"),
                "https://api.imentiv.ai",true,1,3000,300);
        assertTrue(video.isEnabled(),"Configure Imentiv credentials before opting into this paid check");
        var audio = mock(ImentivAudioEmotionService.class);
        var text = mock(ImentivTextEmotionService.class);
        var pipeline = new YoutubeCandidateAnalysisService(persistence,gemini,new YoutubeCreatorAnalysisLockRegistry(),
                audio,text,null,null,video);
        var events = new ArrayList<String>();
        try {
            var result = pipeline.analyse(candidate.getId(),false,(name,data)->events.add(name));
            var job = persistence.existingVideoJob(candidate.getId());
            assertNotNull(job);assertNotNull(job.videoId());
            assertEquals("READY",result.sourceStatuses().get("imentivVisual"));
            assertEquals("READY",result.sourceStatuses().get("imentivAudio"));
            assertEquals("READY",result.sourceStatuses().get("imentivText"));
            assertTrue(result.contentScores().values().stream().allMatch(Objects::nonNull));
            assertEquals(1,result.analysedContentCount());
            if (!geminiAttempts.isEmpty()) assertEquals(3,geminiAttempts.size());
            assertEquals(priorJob == null ? 1 : 0,submitted.get());
            verifyNoInteractions(audio,text);
            var cached = pipeline.analyse(candidate.getId());
            assertEquals(result.contentScores(),cached.contentScores());
            assertEquals(result.providerScores(),cached.providerScores());
            // Read the persisted job again through the actual adapter, with paid POST prohibited.
            int paidBeforeReplay = submitted.get();
            var resumed = video.analyse(candidate.getId(),candidate.getWatchUrl(),candidate.getPublishedAt(),
                    Instant.now().plusSeconds(300),job,updated->{},(name,reading)->{});
            assertEquals(job.videoId(),resumed.job().videoId());
            assertEquals(paidBeforeReplay,submitted.get());
            var saved = candidates.findById(candidate.getId()).orElseThrow();
            assertEquals("IMENTIV_TRANSCRIPT",saved.getSourceSnapshot().sources().get("imentivText").inputKind());
            assertFalse(saved.getSourceSnapshot().sources().get("imentivVisual").scores().containsKey("trust")
                    && saved.getSourceSnapshot().sources().get("imentivVisual").scores().get("trust") != null);
            var output = Path.of("target/imentiv-fallback");Files.createDirectories(output);
            mapper.writerWithDefaultPrettyPrinter().writeValue(output.resolve("live-video-fallback.json").toFile(),
                    Map.of("result",result,"job",job,"timeline",persistence.timeline(candidate.getId()),
                            "geminiAttempts",geminiAttempts,"newVideoSubmissions",submitted.get(),
                            "safeReads",requests.get()-submitted.get(),"events",events));
            System.out.println("Full Imentiv fallback verified: new video submissions="+submitted.get()+"; sources="+result.sourceStatuses());
        } finally { pipeline.shutdown(); }
    }

    private YoutubeShortCandidate fixture() {
        return candidates.findByYoutubeVideoId("jNQXAC9IVRw").orElseGet(()->{
            var creator = Creator.builder().name("Full fallback QA — public short video").build();
            var account = new YoutubeAccount("@full-fallback-qa",0L,BigDecimal.ZERO,false);
            creator.addSocialMediaAccount(account);creators.saveAndFlush(creator);
            var candidate = new YoutubeShortCandidate();candidate.setYoutubeAccount(account);
            candidate.setYoutubeVideoId("jNQXAC9IVRw");candidate.setWatchUrl("https://www.youtube.com/watch?v=jNQXAC9IVRw");
            candidate.setTitle("Public 19-second fallback fixture");candidate.setDurationSeconds(19);
            candidate.setPublishedAt(Instant.parse("2026-01-01T00:00:00Z"));candidate.setFetchedAt(Instant.now());
            candidate.setConfidence(YoutubeShortConfidence.HIGH);candidate.setClassificationReason("Opt-in provider integration fixture");
            candidate.setAnalysisState(YoutubeAnalysisState.PENDING);return candidates.saveAndFlush(candidate);
        });
    }
}
