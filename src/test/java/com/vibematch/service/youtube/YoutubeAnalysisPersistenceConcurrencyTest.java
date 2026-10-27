package com.vibematch.service.youtube;

import com.vibematch.dto.gemini.PlutchikScores;
import com.vibematch.dto.gemini.YoutubeVideoEmotionAnalysisResult;
import com.vibematch.model.Creator;
import com.vibematch.model.YoutubeAccount;
import com.vibematch.model.YoutubeShortCandidate;
import com.vibematch.model.enums.YoutubeAnalysisState;
import com.vibematch.model.enums.YoutubeShortConfidence;
import com.vibematch.repository.CreatorRepository;
import com.vibematch.repository.YoutubeShortCandidateRepository;
import com.vibematch.service.EmotionalProfileHandler;
import com.vibematch.service.exception.EmotionAnalysisException;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.orm.jpa.EntityManagerHolder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

@DataJpaTest(properties = {"spring.flyway.enabled=false", "spring.jpa.hibernate.ddl-auto=create-drop"})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.ANY)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class YoutubeAnalysisPersistenceConcurrencyTest {
    @Autowired private YoutubeShortCandidateRepository candidates;
    @Autowired private CreatorRepository creators;
    @Autowired private EntityManagerFactory factory;
    @Autowired private PlatformTransactionManager transactionManager;
    @PersistenceContext private EntityManager sharedManager;
    private TransactionTemplate transactions;
    private YoutubeAnalysisPersistenceService service;

    @BeforeEach void setUp() {
        transactions = new TransactionTemplate(transactionManager);
        service = new YoutubeAnalysisPersistenceService(candidates, creators, mock(EmotionalProfileHandler.class), null, Clock.systemUTC());
        ReflectionTestUtils.setField(service, "entityManager", sharedManager);
    }

    @Test void failureUsesCurrentVersionAndRetainsTheWorkersAudioJob() {
        UUID id = fixture();
        withOpenRequest(request -> {
            var claim = transactions.execute(tx -> service.claim(id));
            independent(() -> service.recordAudioJobId(id, claim.attemptId(), "retained-audio-job"));
            assertNull(request.find(YoutubeShortCandidate.class, id).getImentivAudioJobId(), "request cache must be stale to reproduce the bug");
            transactions.executeWithoutResult(tx -> service.markFailed(id, claim.attemptId(), new EmotionAnalysisException("Gemini unavailable (HTTP 503).")));
            independent(() -> {
                var saved = candidates.findById(id).orElseThrow();
                assertEquals(YoutubeAnalysisState.FAILED, saved.getAnalysisState());
                assertEquals("retained-audio-job", saved.getImentivAudioJobId());
                assertTrue(saved.getFailureDetails().contains("503"));
            });
        });
    }

    @Test void successfulCompletionAlsoRefreshesAfterTheWorkerWrites() {
        UUID id = fixture();
        withOpenRequest(request -> {
            var claim = transactions.execute(tx -> service.claim(id));
            independent(() -> service.recordAudioJobId(id, claim.attemptId(), "completed-audio-job"));
            assertNull(request.find(YoutubeShortCandidate.class, id).getImentivAudioJobId());
            var result = new YoutubeVideoEmotionAnalysisResult(id, "test-model", "test-prompt",
                    new PlutchikScores(.6,.2,.1,.1,.1,.1,.1,.2), "joy", .8, List.of(), List.of(), "Summary");
            transactions.execute(tx -> service.completeDetailed(id, result, null, null, claim.attemptId()));
            independent(() -> {
                var saved = candidates.findById(id).orElseThrow();
                assertEquals(YoutubeAnalysisState.ANALYSED, saved.getAnalysisState());
                assertEquals("completed-audio-job", saved.getImentivAudioJobId());
                assertNotNull(saved.getSourceSnapshot());
            });
        });
    }

    @Test void aStaleRequestCannotMarkANewerAttemptFailed() {
        UUID id = fixture();
        withOpenRequest(request -> {
            var original = transactions.execute(tx -> service.claim(id));
            independent(() -> service.markFailed(id, original.attemptId(), new RuntimeException()));
            UUID replacement = CompletableFuture.supplyAsync(() -> transactions.execute(tx -> service.claim(id).attemptId())).join();
            assertEquals(original.attemptId(), request.find(YoutubeShortCandidate.class, id).getAttemptId());
            transactions.executeWithoutResult(tx -> service.markFailed(id, original.attemptId(), new RuntimeException()));
            independent(() -> {
                var saved = candidates.findById(id).orElseThrow();
                assertEquals(YoutubeAnalysisState.ANALYSING, saved.getAnalysisState());
                assertEquals(replacement, saved.getAttemptId());
            });
        });
    }

    @Test void videoSubmissionMetadataSurvivesAStaleRequestAndRejectsAnExpiredWorker() {
        UUID id = fixture();
        withOpenRequest(request -> {
            var original = transactions.execute(tx -> service.claim(id));
            var job = new com.vibematch.dto.imentiv.ImentivVideoJob("retained-video", "linked-audio", "linked-text",
                    "PROCESSING", Instant.now(), Instant.now());
            independent(() -> service.recordVideoJob(id, original.attemptId(), job));
            assertNull(request.find(YoutubeShortCandidate.class, id).getImentivVideoJobId());
            transactions.executeWithoutResult(tx -> service.markFailed(id, original.attemptId(), new RuntimeException("Disconnected")));
            var next = CompletableFuture.supplyAsync(() -> transactions.execute(tx -> service.claim(id))).join();
            assertThrows(com.vibematch.service.youtube.YoutubeConflictException.class,
                    () -> transactions.executeWithoutResult(tx -> service.recordVideoJob(id, original.attemptId(),
                            new com.vibematch.dto.imentiv.ImentivVideoJob("obsolete", null, null, "SUBMITTED", null, null))));
            independent(() -> {
                assertEquals(job, service.existingVideoJob(id));
                assertEquals(next.attemptId(), candidates.findById(id).orElseThrow().getAttemptId());
            });
        });
    }

    @Test void concurrentClaimsAllowOnlyOneWorkerToReachPaidSubmission() throws Exception {
        UUID id = fixture();
        var claimed = new java.util.concurrent.CountDownLatch(1);
        var release = new java.util.concurrent.CountDownLatch(1);
        var first = CompletableFuture.supplyAsync(() -> transactions.execute(tx -> {
            var claim = service.claim(id);claimed.countDown();
            try { assertTrue(release.await(5, java.util.concurrent.TimeUnit.SECONDS)); }
            catch (InterruptedException interrupted) { Thread.currentThread().interrupt();throw new RuntimeException(interrupted); }
            return claim;
        }));
        try {
            assertTrue(claimed.await(5, java.util.concurrent.TimeUnit.SECONDS));
            var second = CompletableFuture.supplyAsync(() -> transactions.execute(tx -> service.claim(id)));
            release.countDown();first.get(5, java.util.concurrent.TimeUnit.SECONDS);
            var conflict = assertThrows(java.util.concurrent.ExecutionException.class,
                    () -> second.get(5, java.util.concurrent.TimeUnit.SECONDS));
            assertInstanceOf(YoutubeConflictException.class, conflict.getCause());
        } finally { release.countDown(); }
    }

    private void independent(Runnable work) {
        CompletableFuture.runAsync(() -> transactions.executeWithoutResult(tx -> work.run())).join();
    }
    private void withOpenRequest(Consumer<EntityManager> work) {
        EntityManager request = factory.createEntityManager();
        TransactionSynchronizationManager.bindResource(factory, new EntityManagerHolder(request));
        try { work.accept(request); }
        finally { TransactionSynchronizationManager.unbindResource(factory); request.close(); }
    }
    private UUID fixture() {
        return transactions.execute(tx -> {
            Instant now = Instant.now();
            var creator = Creator.builder().name("Concurrency fixture").createdAt(now).updatedAt(now).build();
            var account = new YoutubeAccount("@fixture-" + UUID.randomUUID(), 100L, BigDecimal.ZERO, false);
            creator.addSocialMediaAccount(account); creators.saveAndFlush(creator);
            var video = new YoutubeShortCandidate();
            video.setYoutubeAccount(account); video.setYoutubeVideoId(UUID.randomUUID().toString().substring(0, 20));
            video.setTitle("Fixture"); video.setWatchUrl("https://www.youtube.com/watch?v=fixture");
            video.setPublishedAt(now); video.setFetchedAt(now); video.setDurationSeconds(4);
            video.setConfidence(YoutubeShortConfidence.HIGH); video.setClassificationReason("Fixture");
            return candidates.saveAndFlush(video).getId();
        });
    }
}
