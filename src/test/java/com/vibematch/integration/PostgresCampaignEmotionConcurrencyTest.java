package com.vibematch.integration;

import com.vibematch.dto.EmotionalProfileDTO;
import com.vibematch.model.*;
import com.vibematch.model.enums.CampaignStatus;
import com.vibematch.repository.*;
import com.vibematch.service.*;
import jakarta.persistence.EntityManager;
import javax.sql.DataSource;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import java.math.BigDecimal;
import java.sql.*;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Opt-in, isolated database only; never connects to the application's database. */
@EnabledIfSystemProperty(named="test.postgres.url", matches="jdbc:postgresql://127\\.0\\.0\\.1:55432/emotion_tests")
@DataJpaTest(showSql = false)
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("integration")
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PostgresCampaignEmotionConcurrencyTest {
    private static final String DATABASE = "campaign_edit_" + UUID.randomUUID().toString().replace("-", "");
    private static String databaseUrl;
    @Autowired private CampaignRepository campaigns;
    @Autowired private CreatorRepository creators;
    @Autowired private BrandRepository brands;
    @Autowired private VibeMatchScoreRepository scores;
    @Autowired private PlatformTransactionManager transactionManager;
    @Autowired private EntityManager entityManager;
    @Autowired private DataSource dataSource;
    private final CreatorFilterService filters = mock(CreatorFilterService.class);
    private final EmotionalProfileDTO original = new EmotionalProfileDTO(75.0,25.0,0.0,0.0,0.0,0.0,0.0,0.0);
    private final EmotionalProfileDTO edited = new EmotionalProfileDTO(25.0,75.0,0.0,0.0,0.0,0.0,0.0,0.0);

    @DynamicPropertySource static void database(DynamicPropertyRegistry properties) throws SQLException {
        String base = System.getProperty("test.postgres.url");
        try (var connection = DriverManager.getConnection(base,"postgres","local-test-only"); var sql = connection.createStatement()) {
            sql.execute("CREATE DATABASE " + DATABASE);
        }
        databaseUrl = base.substring(0, base.lastIndexOf('/') + 1) + DATABASE;
        properties.add("spring.datasource.url", () -> databaseUrl);
        properties.add("spring.datasource.username", () -> "postgres");
        properties.add("spring.datasource.password", () -> "local-test-only");
        properties.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
        properties.add("spring.jpa.database-platform", () -> "org.hibernate.dialect.PostgreSQLDialect");
        properties.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        properties.add("spring.flyway.enabled", () -> "true");
    }

    @AfterAll void closeDatabase() throws SQLException {
        dataSource.unwrap(com.zaxxer.hikari.HikariDataSource.class).close();
        try (var connection = DriverManager.getConnection(System.getProperty("test.postgres.url"),"postgres","local-test-only"); var sql = connection.createStatement()) {
            sql.execute("DROP DATABASE " + DATABASE + " WITH (FORCE)");
        }
    }

    private TransactionTemplate transactions() { return new TransactionTemplate(transactionManager); }
    private CampaignService service(VibeMatchService matching) { return new CampaignService(campaigns, brands, creators, scores, matching, filters); }
    private record Fixture(UUID campaignId, UUID creatorId) {}
    private Fixture fixture() {
        return transactions().execute(tx -> {
            String suffix = UUID.randomUUID().toString();
            var brand = brands.save(Brand.builder().name("Brand " + suffix).industry("Lifestyle").build());
            var creator = creators.save(Creator.builder().name("Creator " + suffix).emotionalProfile(profile()).build());
            var campaign = campaigns.save(Campaign.builder().name("Campaign " + suffix).brand(brand).status(CampaignStatus.REVIEWING)
                    .objective("Awareness").proposition("Summer").vibeMatchThreshold(BigDecimal.ZERO).targetEmotionalProfile(profile()).build());
            new VibeMatchService(scores).calculateAndSave(creator,campaign);
            when(filters.getCachedCandidates(campaign.getId())).thenReturn(List.of(creator.getId()));
            return new Fixture(campaign.getId(),creator.getId());
        });
    }
    private EmotionalProfile profile() { return EmotionalProfile.builder().emotionalModel(CreatorEmotionalProfileBuilder.EMOTIONAL_MODEL_VERSION)
            .emotions(original.toVector()).updatedAt(Instant.now()).build(); }
    private void await(CountDownLatch latch) {
        try { assertTrue(latch.await(10,TimeUnit.SECONDS),"Coordinating transaction did not arrive"); }
        catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); throw new AssertionError(interrupted); }
    }
    private int backendPid() { return ((Number) entityManager.createNativeQuery("SELECT pg_backend_pid()").getSingleResult()).intValue(); }
    private void assertWaitingForLock(int pid, Future<?> task) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        try (var connection = DriverManager.getConnection(databaseUrl,"postgres","local-test-only");
             var query = connection.prepareStatement("SELECT wait_event_type FROM pg_stat_activity WHERE pid = ?")) {
            query.setInt(1,pid);
            while (System.nanoTime() < deadline && !task.isDone()) {
                try (var result = query.executeQuery()) { if (result.next() && "Lock".equals(result.getString(1))) return; }
                Thread.sleep(20);
            }
        }
        fail("The competing transaction must wait for the campaign row lock");
    }

    @Test void editingWaitsForMatchingAndThenRemovesItsOldScores() throws Exception {
        var fixture = fixture(); var matchingStarted = new CountDownLatch(1); var releaseMatching = new CountDownLatch(1);
        var editingStarted = new CountDownLatch(1); var editingPid = new AtomicInteger();
        var matching = new VibeMatchService(scores) {
            @Override public VibeMatchScore calculateAndSave(Creator creator, Campaign campaign) {
                matchingStarted.countDown(); await(releaseMatching); return super.calculateAndSave(creator,campaign);
            }
        };
        var service = service(matching);
        try (var executor = Executors.newFixedThreadPool(2)) {
            try {
                var match = executor.submit(() -> transactions().execute(tx -> service.runMatching(fixture.campaignId())));
                await(matchingStarted);
                var edit = executor.submit(() -> transactions().execute(tx -> {
                    editingPid.set(backendPid()); editingStarted.countDown();
                    return service.reviewEmotionalProfile(fixture.campaignId(),edited);
                }));
                await(editingStarted); assertWaitingForLock(editingPid.get(),edit);
                releaseMatching.countDown(); match.get(10,TimeUnit.SECONDS); edit.get(10,TimeUnit.SECONDS);
                transactions().executeWithoutResult(tx -> {
                    assertEquals(0,scores.countByCampaignIdAndMeetsThresholdTrue(fixture.campaignId()));
                    assertEquals(CampaignStatus.APPROVED,campaigns.findById(fixture.campaignId()).orElseThrow().getStatus());
                });
            } finally { releaseMatching.countDown(); }
        }
    }

    @Test void matchingWaitsForAnEditAndUsesTheNewEmotionTargets() throws Exception {
        var fixture = fixture(); var editSaved = new CountDownLatch(1); var releaseEdit = new CountDownLatch(1);
        var matchingStarted = new CountDownLatch(1); var matchingPid = new AtomicInteger();
        var service = service(new VibeMatchService(scores));
        try (var executor = Executors.newFixedThreadPool(2)) {
            try {
                var edit = executor.submit(() -> transactions().execute(tx -> {
                    var result = service.reviewEmotionalProfile(fixture.campaignId(),edited);
                    editSaved.countDown(); await(releaseEdit); return result;
                }));
                await(editSaved);
                var match = executor.submit(() -> transactions().execute(tx -> {
                    matchingPid.set(backendPid()); matchingStarted.countDown(); return service.runMatching(fixture.campaignId());
                }));
                await(matchingStarted); assertWaitingForLock(matchingPid.get(),match);
                releaseEdit.countDown(); edit.get(10,TimeUnit.SECONDS); match.get(10,TimeUnit.SECONDS);
                transactions().executeWithoutResult(tx -> {
                    var score = scores.findByCreatorIdAndCampaignId(fixture.creatorId(),fixture.campaignId()).orElseThrow();
                    assertEquals(.75,score.getOverallScore().doubleValue(),1e-9);
                    assertEquals(25,score.getExplanationSnapshot().campaignStrengths().get("joy"));
                    assertEquals(75,score.getExplanationSnapshot().campaignStrengths().get("trust"));
                });
            } finally { releaseEdit.countDown(); }
        }
    }
}
