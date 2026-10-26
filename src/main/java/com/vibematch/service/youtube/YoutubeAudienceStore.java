package com.vibematch.service.youtube;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** PostgreSQL persistence for audience (comment) emotion. Stores aggregate scores only, never comment text. */
@Repository
public class YoutubeAudienceStore {
    private static final TypeReference<Map<String, Double>> SCORES = new TypeReference<>() {};
    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate named;
    private final ObjectMapper mapper;

    public YoutubeAudienceStore(JdbcTemplate jdbc, ObjectMapper mapper) {
        this.jdbc = jdbc;
        this.named = new NamedParameterJdbcTemplate(jdbc);
        this.mapper = mapper;
    }

    /** One Short's audience reading, or the creator rollup of several. */
    public record Scores(int commentCount, Map<String, Double> plutchik, Map<String, Double> raw) {}

    public record CreatorProfile(UUID creatorId, int shortsAnalysed, int commentCount,
                                 Map<String, Double> plutchik, Map<String, Double> raw, Instant updatedAt) {}

    public Optional<UUID> creatorIdForCandidate(UUID candidateId) {
        return jdbc.query("""
                SELECT a.creator_id FROM youtube_short_candidates c
                JOIN social_media_accounts a ON a.id=c.youtube_account_id WHERE c.id=?
                """, (rs, row) -> rs.getObject(1, UUID.class), candidateId).stream().findFirst();
    }

    /** Replaces the Short's reading, so re-analysing a Short never double counts it. */
    public void saveShort(UUID candidateId, Scores scores, boolean truncated, Instant now) {
        jdbc.update("""
                INSERT INTO youtube_audience_analyses(candidate_id, comment_count, truncated,
                plutchik_scores, raw_emotions, analysed_at)
                VALUES (?, ?, ?, CAST(? AS jsonb), CAST(? AS jsonb), ?)
                ON CONFLICT (candidate_id) DO UPDATE SET comment_count=EXCLUDED.comment_count,
                truncated=EXCLUDED.truncated, plutchik_scores=EXCLUDED.plutchik_scores,
                raw_emotions=EXCLUDED.raw_emotions, analysed_at=EXCLUDED.analysed_at
                """, candidateId, scores.commentCount(), truncated, json(scores.plutchik()), json(scores.raw()), ts(now));
    }

    public List<Scores> shortsForCreator(UUID creatorId) {
        return jdbc.query("""
                SELECT au.comment_count, au.plutchik_scores::text, au.raw_emotions::text
                FROM youtube_audience_analyses au
                JOIN youtube_short_candidates c ON c.id=au.candidate_id
                JOIN social_media_accounts a ON a.id=c.youtube_account_id
                WHERE a.creator_id=?
                """, (rs, row) -> new Scores(rs.getInt(1), scores(rs.getString(2)), scores(rs.getString(3))), creatorId);
    }

    public void saveCreator(UUID creatorId, int shortsAnalysed, Scores rollup, Instant now) {
        jdbc.update("""
                INSERT INTO creator_audience_profiles(creator_id, shorts_analysed, comment_count,
                plutchik_scores, raw_emotions, updated_at)
                VALUES (?, ?, ?, CAST(? AS jsonb), CAST(? AS jsonb), ?)
                ON CONFLICT (creator_id) DO UPDATE SET shorts_analysed=EXCLUDED.shorts_analysed,
                comment_count=EXCLUDED.comment_count, plutchik_scores=EXCLUDED.plutchik_scores,
                raw_emotions=EXCLUDED.raw_emotions, updated_at=EXCLUDED.updated_at
                """, creatorId, shortsAnalysed, rollup.commentCount(), json(rollup.plutchik()), json(rollup.raw()), ts(now));
    }

    /** One query for a whole page of creators; creators without an audience profile are absent. */
    public Map<UUID, CreatorProfile> findByCreatorIds(Collection<UUID> creatorIds) {
        Map<UUID, CreatorProfile> profiles = new HashMap<>();
        if (creatorIds.isEmpty()) return profiles;
        named.query("""
                SELECT creator_id, shorts_analysed, comment_count, plutchik_scores::text, raw_emotions::text, updated_at
                FROM creator_audience_profiles WHERE creator_id IN (:ids)
                """, new MapSqlParameterSource("ids", creatorIds), rs -> {
            UUID id = rs.getObject(1, UUID.class);
            profiles.put(id, new CreatorProfile(id, rs.getInt(2), rs.getInt(3), scores(rs.getString(4)),
                    scores(rs.getString(5)), rs.getTimestamp(6).toInstant()));
        });
        return profiles;
    }

    private String json(Map<String, Double> scores) {
        try { return mapper.writeValueAsString(scores); }
        catch (JsonProcessingException ex) { throw new IllegalStateException("Could not serialise audience scores", ex); }
    }

    private Map<String, Double> scores(String json) {
        try { return mapper.readValue(json, SCORES); }
        catch (JsonProcessingException ex) { throw new IllegalStateException("Could not read audience scores", ex); }
    }

    private static Timestamp ts(Instant value) { return Timestamp.from(value); }
}
