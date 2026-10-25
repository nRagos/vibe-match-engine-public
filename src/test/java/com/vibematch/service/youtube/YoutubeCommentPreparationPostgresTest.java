package com.vibematch.service.youtube;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/** Uses a random isolated schema on an explicitly supplied LOCAL disposable database, never .env/Neon. */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@EnabledIfEnvironmentVariable(named = "COMMENT_TEST_POSTGRES_URL", matches = "jdbc:postgresql://(localhost|127\\.0\\.0\\.1):.*")
class YoutubeCommentPreparationPostgresTest {
    private final Instant now = Instant.parse("2026-10-24T00:00:00Z");
    private final UUID candidate = UUID.randomUUID();
    private final UUID otherCandidate = UUID.randomUUID();
    private final String schema = "comment_test_" + UUID.randomUUID().toString().replace("-", "");
    private JdbcTemplate admin;
    private JdbcTemplate jdbc;
    private YoutubeCommentPreparationStore store;

    @BeforeAll
    void migrate() throws Exception {
        var source = new DriverManagerDataSource(System.getenv("COMMENT_TEST_POSTGRES_URL"),
                System.getenv().getOrDefault("COMMENT_TEST_POSTGRES_USER", "postgres"),
                System.getenv().getOrDefault("COMMENT_TEST_POSTGRES_PASSWORD", "postgres"));
        admin = new JdbcTemplate(source);
        admin.execute("CREATE SCHEMA " + schema);
        var connectionProperties = new Properties();
        connectionProperties.setProperty("currentSchema", schema);
        source.setConnectionProperties(connectionProperties);
        jdbc = new JdbcTemplate(source);
        jdbc.execute("CREATE TABLE youtube_short_candidates(id uuid PRIMARY KEY, youtube_video_id varchar(32) NOT NULL)");
        String migration = Files.readString(Path.of("src/main/resources/db/migration/V10__create_youtube_comment_preparations.sql"))
                .replace("public.", schema + ".");
        new ResourceDatabasePopulator(new ByteArrayResource(migration.getBytes(StandardCharsets.UTF_8))).execute(source);
        store = new YoutubeCommentPreparationStore(jdbc, new DataSourceTransactionManager(source));
    }

    @AfterAll
    void dropSchema() {
        if (admin != null) admin.execute("DROP SCHEMA " + schema + " CASCADE");
    }

    @BeforeEach
    void seed() {
        jdbc.execute("TRUNCATE youtube_short_candidates CASCADE");
        jdbc.update("INSERT INTO youtube_short_candidates VALUES (?, ?), (?, ?)", candidate, "video-one", otherCandidate, "video-two");
    }

    private record Work(YoutubeCommentPreparationStore.Job job, UUID owner) {}
    private Work start(UUID id, Instant at) {
        var queued = store.enqueue(id, at);
        UUID owner = UUID.randomUUID();
        return new Work(store.claim(id, queued.status().attemptId(), owner, at).orElseThrow(), owner);
    }

    private void publish(Work work, String text, Instant at, long budget) throws Exception {
        var comment = new StoredYoutubeComment("comment", text, at, at);
        var mapper = new ObjectMapper().findAndRegisterModules();
        store.complete(work.job(), work.owner(), new YoutubeCommentCollector.Collection(List.of(comment),
                text.getBytes(StandardCharsets.UTF_8).length, null), mapper.writeValueAsString(List.of(comment)), at, at, 29, budget);
    }

    @Test
    void refreshReplacesOneRowAndFailureKeepsPreviousPayload() throws Exception {
        var first = start(candidate, now);
        publish(first, "old 💛", now, 100);
        var old = store.status(candidate, now).dataset();
        var refresh = start(candidate, now.plusSeconds(1));
        assertThrows(YoutubeCommentPreparationStore.StorageFullException.class,
                () -> publish(refresh, "too large", now.plusSeconds(1), 1));
        store.fail(candidate, refresh.job().attemptId(), refresh.owner(), "Storage is full", now.plusSeconds(1));
        assertEquals(old.datasetId(), store.status(candidate, now.plusSeconds(1)).dataset().datasetId());
        assertTrue(store.read(old.datasetId(), now).orElseThrow().json().contains("old 💛"));
        var next = start(candidate, now.plusSeconds(2));
        publish(next, "new", now.plusSeconds(2), 100);
        assertTrue(store.read(old.datasetId(), now).isEmpty());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM youtube_comment_preparations", Integer.class));
        assertEquals(3L, store.status(candidate, now.plusSeconds(2)).dataset().textBytes());
    }

    @Test
    void concurrentStartsShareOneAttemptAndStaleWorkersCannotPublish() {
        var first = store.enqueue(candidate, now);
        assertFalse(store.enqueue(candidate, now).created());
        UUID owner = UUID.randomUUID();
        var job = store.claim(candidate, first.status().attemptId(), owner, now).orElseThrow();
        assertTrue(store.claim(candidate, first.status().attemptId(), UUID.randomUUID(), now).isEmpty());
        Instant later = now.plusSeconds(121);
        assertEquals(1, store.recoverable(later).size());
        UUID replacementOwner = UUID.randomUUID();
        assertTrue(store.claim(candidate, first.status().attemptId(), replacementOwner, later).isPresent());
        assertThrows(YoutubeConflictException.class, () -> store.renew(job, owner, later));
        assertThrows(YoutubeConflictException.class, () -> publish(new Work(job, owner), "stale", later, 100));
        store.fail(candidate, first.status().attemptId(), owner, "stale failure", later);
        assertEquals("FETCHING", store.status(candidate, later).status());
    }

    @Test
    void simultaneousStartRequestsCreateOnlyOneAttempt() throws Exception {
        var go = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> { go.await(); return store.enqueue(candidate, now); });
            var second = executor.submit(() -> { go.await(); return store.enqueue(candidate, now); });
            go.countDown();
            var one = first.get(10, TimeUnit.SECONDS);
            var two = second.get(10, TimeUnit.SECONDS);
            assertEquals(one.status().attemptId(), two.status().attemptId());
            assertNotEquals(one.created(), two.created());
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM youtube_comment_preparations", Integer.class));
        }
    }

    @Test
    void budgetCheckIsSerializedAcrossDifferentShorts() throws Exception {
        Work one = start(candidate, now);
        Work two = start(otherCandidate, now);
        var go = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var futures = List.of(one, two).stream().map(work -> executor.submit(() -> {
                assertTrue(go.await(5, TimeUnit.SECONDS));
                try { publish(work, "x", now, 1); return true; }
                catch (YoutubeCommentPreparationStore.StorageFullException full) { return false; }
            })).toList();
            go.countDown();
            int successes = 0;
            for (var future : futures) if (future.get(10, TimeUnit.SECONDS)) successes++;
            assertEquals(1, successes);
        }
        assertEquals(1L, jdbc.queryForObject("SELECT SUM(text_bytes) FROM youtube_comment_preparations", Long.class));
    }

    @Test
    void expiryRejectsReadsBeforeCleanupAndDeletionCascades() throws Exception {
        Work work = start(candidate, now);
        publish(work, "test", now, 100);
        UUID dataset = store.status(candidate, now).dataset().datasetId();
        Instant expired = now.plusSeconds(29 * 86400L);
        assertTrue(store.read(dataset, expired).isEmpty());
        assertEquals("EXPIRED", store.status(candidate, expired).status());
        store.purge(expired);
        assertNull(jdbc.queryForObject("SELECT payload::text FROM youtube_comment_preparations", String.class));
        assertEquals(0L, jdbc.queryForObject("SELECT text_bytes FROM youtube_comment_preparations", Long.class));
        jdbc.update("DELETE FROM youtube_short_candidates WHERE id=?", candidate);
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM youtube_comment_preparations", Integer.class));
    }

    @Test
    void rejectedQueuedWorkIsRetryableAndDoesNotNeedALeaseOwner() {
        var first = store.enqueue(candidate, now);
        store.fail(candidate, first.status().attemptId(), null, "busy", now);
        assertEquals("FAILED", store.status(candidate, now).status());
        assertTrue(store.enqueue(candidate, now).created());
    }
}
