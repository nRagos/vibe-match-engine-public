package com.vibematch.service.youtube;

import com.vibematch.dto.youtube.YoutubeCommentPreparationStatus;
import com.vibematch.dto.youtube.YoutubeCommentPreparationStatus.Dataset;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Persists comment attempts and retained datasets using PostgreSQL transactions.
 * <p>
 * Attempt identifiers and expiring owner leases prevent superseded workers from
 * publishing results. Replacing a dataset and enforcing the shared text budget use
 * the same transaction, preserving the previous dataset if replacement fails.
 * Status queries select metadata only, so polling does not load comment payloads.
 * </p>
 *
 * @author Gabriel Chetty
 */
@Repository
public class YoutubeCommentPreparationStore {
    private static final long BUDGET_LOCK = 834625019L;
    private static final String COLUMNS = "candidate_id, attempt_id, attempt_status, requested_at, finished_at, "
            + "failure_details, dataset_id, collected_at, expires_at, comment_count, text_bytes, sampled, limit_reason";
    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;

    public YoutubeCommentPreparationStore(JdbcTemplate jdbc, PlatformTransactionManager manager) {
        this.jdbc = jdbc;
        this.tx = new TransactionTemplate(manager);
    }

    public record Start(YoutubeCommentPreparationStatus status, boolean created) {}
    public record Job(UUID candidateId, UUID attemptId, String videoId) {}
    public record Payload(UUID candidateId, UUID datasetId, String videoId, Instant collectedAt,
                          Instant expiresAt, boolean sampled, String limitReason, String json) {}

    /** Reuses active work; a replacement attempt retains the previous successful payload. */
    public Start enqueue(UUID candidateId, Instant now) {
        return tx.execute(transaction -> {
            // Keep creator deletion from racing the initial insert.
            requireCandidate(candidateId, true);
            UUID attempt = UUID.randomUUID();
            jdbc.update("""
                    INSERT INTO youtube_comment_preparations(candidate_id, attempt_id, attempt_status, requested_at)
                    VALUES (?, ?, 'QUEUED', ?) ON CONFLICT (candidate_id) DO NOTHING
                    """, candidateId, attempt, ts(now));
            YoutubeCommentPreparationStatus current = findStatus(candidateId, now, true).orElseThrow();
            if (current.status().equals("QUEUED") || current.status().equals("FETCHING")) {
                return new Start(current, current.attemptId().equals(attempt));
            }
            jdbc.update("""
                    UPDATE youtube_comment_preparations SET attempt_id=?, attempt_status='QUEUED',
                    requested_at=?, finished_at=NULL, failure_details=NULL, lease_owner=NULL, lease_until=NULL
                    WHERE candidate_id=?
                    """, attempt, ts(now), candidateId);
            return new Start(findStatus(candidateId, now, false).orElseThrow(), true);
        });
    }

    public YoutubeCommentPreparationStatus status(UUID candidateId, Instant now) {
        requireCandidate(candidateId, false);
        return findStatus(candidateId, now, false).orElseGet(() -> YoutubeCommentPreparationStatus.empty(candidateId));
    }

    private Optional<YoutubeCommentPreparationStatus> findStatus(UUID candidateId, Instant now, boolean lock) {
        return jdbc.query("SELECT " + COLUMNS + " FROM youtube_comment_preparations WHERE candidate_id=?"
                        + (lock ? " FOR UPDATE" : ""), (rs, row) -> {
                    Instant expiry = instant(rs, "expires_at");
                    Dataset dataset = rs.getObject("dataset_id") != null && expiry != null && expiry.isAfter(now)
                            ? new Dataset(rs.getObject("dataset_id", UUID.class), rs.getInt("comment_count"),
                            rs.getLong("text_bytes"), rs.getBoolean("sampled"), rs.getString("limit_reason"),
                            instant(rs, "collected_at"), expiry) : null;
                    String state = rs.getString("attempt_status");
                    if (dataset == null && state.equals("READY")) state = "EXPIRED";
                    return new YoutubeCommentPreparationStatus(candidateId, rs.getObject("attempt_id", UUID.class),
                            state, instant(rs, "requested_at"), instant(rs, "finished_at"),
                            rs.getString("failure_details"), dataset);
                }, candidateId).stream().findFirst();
    }

    public List<Job> recoverable(Instant now) {
        return jdbc.query("""
                SELECT p.candidate_id, p.attempt_id, c.youtube_video_id
                FROM youtube_comment_preparations p JOIN youtube_short_candidates c ON c.id=p.candidate_id
                WHERE p.attempt_status='QUEUED' OR (p.attempt_status='FETCHING' AND p.lease_until<=?)
                ORDER BY p.requested_at LIMIT 11
                """, (rs, row) -> new Job(rs.getObject(1, UUID.class), rs.getObject(2, UUID.class), rs.getString(3)), ts(now));
    }

    public Optional<Job> claim(UUID candidateId, UUID attemptId, UUID owner, Instant now) {
        return tx.execute(transaction -> {
            int changed = jdbc.update("""
                    UPDATE youtube_comment_preparations SET attempt_status='FETCHING', lease_owner=?, lease_until=?
                    WHERE candidate_id=? AND attempt_id=? AND
                    (attempt_status='QUEUED' OR (attempt_status='FETCHING' AND lease_until<=?))
                    """, owner, ts(now.plus(Duration.ofMinutes(2))), candidateId, attemptId, ts(now));
            if (changed == 0) return Optional.empty();
            return Optional.of(new Job(candidateId, attemptId, requireCandidate(candidateId, false)));
        });
    }

    public void renew(Job job, UUID owner, Instant now) {
        int changed = jdbc.update("""
                UPDATE youtube_comment_preparations SET lease_until=? WHERE candidate_id=? AND attempt_id=?
                AND lease_owner=? AND attempt_status='FETCHING' AND lease_until>?
                """, ts(now.plus(Duration.ofMinutes(2))), job.candidateId(), job.attemptId(), owner, ts(now));
        if (changed == 0) throw new YoutubeConflictException("Comment preparation is no longer owned by this worker.");
    }

    /**
     * Publishes only for the current lease owner, under the shared storage-budget lock.
     * A rejected replacement rolls back without removing the previous usable dataset.
     */
    public void complete(Job job, UUID owner, YoutubeCommentCollector.Collection result, String json,
                         Instant collectedAt, Instant now, int retentionDays, long budget) {
        tx.executeWithoutResult(transaction -> {
            lockBudget();
            purgeWithinTransaction(now);
            // Fence stale workers before considering their replacement payload.
            List<UUID> owned = jdbc.query("""
                    SELECT candidate_id FROM youtube_comment_preparations WHERE candidate_id=? AND attempt_id=?
                    AND lease_owner=? AND attempt_status='FETCHING' AND lease_until>? FOR UPDATE
                    """, (rs, row) -> rs.getObject(1, UUID.class), job.candidateId(), job.attemptId(), owner, ts(now));
            if (owned.isEmpty()) throw new YoutubeConflictException("Comment preparation was superseded or removed.");
            long otherBytes = jdbc.queryForObject("SELECT COALESCE(SUM(text_bytes),0) "
                    + "FROM youtube_comment_preparations WHERE candidate_id<>?", Long.class, job.candidateId());
            if (result.textBytes() > budget - otherBytes) {
                throw new StorageFullException();
            }
            jdbc.update("""
                    UPDATE youtube_comment_preparations SET attempt_status='READY', finished_at=?,
                    lease_owner=NULL, lease_until=NULL, failure_details=NULL, dataset_id=?, collected_at=?,
                    expires_at=?, comment_count=?, text_bytes=?, sampled=?, limit_reason=?, payload=CAST(? AS jsonb)
                    WHERE candidate_id=?
                    """, ts(now), UUID.randomUUID(), ts(collectedAt), ts(collectedAt.plus(Duration.ofDays(retentionDays))),
                    result.comments().size(), result.textBytes(), result.sampled(), result.limitReason(), json, job.candidateId());
        });
    }

    public void fail(UUID candidateId, UUID attemptId, UUID owner, String message, Instant now) {
        // A stale/rejected worker cannot fail a newer or already running attempt.
        jdbc.update("""
                UPDATE youtube_comment_preparations SET attempt_status='FAILED', failure_details=?, finished_at=?,
                lease_owner=NULL, lease_until=NULL WHERE candidate_id=? AND attempt_id=? AND
                ((attempt_status='QUEUED' AND CAST(? AS text) IS NULL) OR (attempt_status='FETCHING' AND lease_owner=?))
                """, message, ts(now), candidateId, attemptId, owner == null ? null : owner.toString(), owner);
    }

    /** Copies an unexpired payload inside the transaction; callers process it after return. */
    public Optional<Payload> read(UUID datasetId, Instant now) {
        // One SQL statement supplies a consistent bounded snapshot even during replacement.
        return jdbc.query("""
                SELECT p.candidate_id, p.dataset_id, c.youtube_video_id, p.collected_at, p.expires_at,
                p.sampled, p.limit_reason, p.payload::text FROM youtube_comment_preparations p
                JOIN youtube_short_candidates c ON c.id=p.candidate_id
                WHERE p.dataset_id=? AND p.expires_at>? AND p.payload IS NOT NULL
                """, (rs, row) -> new Payload(rs.getObject(1, UUID.class), rs.getObject(2, UUID.class),
                rs.getString(3), rs.getTimestamp(4).toInstant(), rs.getTimestamp(5).toInstant(),
                rs.getBoolean(6), rs.getString(7), rs.getString(8)), datasetId, ts(now)).stream().findFirst();
    }

    public void purge(Instant now) {
        tx.executeWithoutResult(transaction -> { lockBudget(); purgeWithinTransaction(now); });
    }

    private void purgeWithinTransaction(Instant now) {
        jdbc.update("""
                UPDATE youtube_comment_preparations SET payload=NULL, dataset_id=NULL, collected_at=NULL,
                expires_at=NULL, comment_count=0, text_bytes=0, sampled=false, limit_reason=NULL,
                attempt_status=CASE WHEN attempt_status='READY' THEN 'EXPIRED' ELSE attempt_status END
                WHERE expires_at<=?
                """, ts(now));
    }

    private void lockBudget() {
        // All payload publishing and expiry use this same transaction-scoped, cluster-wide lock.
        jdbc.execute("SELECT pg_advisory_xact_lock(" + BUDGET_LOCK + ")");
    }

    private String requireCandidate(UUID candidateId, boolean lock) {
        return jdbc.query("SELECT youtube_video_id FROM youtube_short_candidates WHERE id=?"
                        + (lock ? " FOR KEY SHARE" : ""), (rs, row) -> rs.getString(1), candidateId).stream()
                .findFirst().orElseThrow(() -> new YoutubeCandidateNotFoundException("YouTube Short candidate not found: " + candidateId));
    }

    private static Timestamp ts(Instant value) { return Timestamp.from(value); }
    private static Instant instant(ResultSet rs, String column) throws SQLException {
        Timestamp value = rs.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }

    public static class StorageFullException extends RuntimeException {
        public StorageFullException() { super("Comment storage is full. Please try again after older datasets expire."); }
    }
}
