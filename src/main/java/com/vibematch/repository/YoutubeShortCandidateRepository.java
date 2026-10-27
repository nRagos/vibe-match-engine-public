package com.vibematch.repository;

import com.vibematch.model.YoutubeShortCandidate;
import com.vibematch.dto.CreatorKeywordText;
import com.vibematch.dto.CreatorKeywordVideo;
import com.vibematch.model.enums.YoutubeAnalysisState;
import com.vibematch.model.enums.YoutubeShortConfidence;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Persistence contracts for discovered YouTube Shorts and their analysis lifecycle.
 * <p>
 * Query methods make ordering explicit wherever it affects recency-weighted creator
 * profiles. Batch-loading methods intentionally make no ordering guarantee; the service
 * layer validates and sorts those results before analysis. The atomic claim update prevents
 * two workers from starting the same retryable candidate concurrently.
 * </p>
 *
 * @author Gabriel Chetty
 * @version 2.0
 * @since 2026-08-09
 */
public interface YoutubeShortCandidateRepository extends JpaRepository<YoutubeShortCandidate, UUID> {

    /** Discovery metadata is searchable before analysis, including pending or failed videos. */
    @Query("SELECT new com.vibematch.dto.CreatorKeywordVideo(c.youtubeAccount.creator.id, c.title, c.description) "
            + "FROM YoutubeShortCandidate c WHERE c.youtubeAccount.creator.id IN :ids")
    List<CreatorKeywordVideo> findKeywordVideos(@Param("ids") List<UUID> ids);

    /** Separate tag projection avoids repeating every description once per tag. */
    @Query("SELECT new com.vibematch.dto.CreatorKeywordText(c.youtubeAccount.creator.id, tag) "
            + "FROM YoutubeShortCandidate c JOIN c.tags tag WHERE c.youtubeAccount.creator.id IN :ids")
    List<CreatorKeywordText> findKeywordTags(@Param("ids") List<UUID> ids);

    /**
     * Finds the candidate associated with a stable YouTube video identifier.
     *
     * @param youtubeVideoId provider-assigned video identifier
     * @return the candidate, or empty when the upload has not been discovered
     */
    Optional<YoutubeShortCandidate> findByYoutubeVideoId(String youtubeVideoId);

    @Query("SELECT COUNT(c) FROM YoutubeShortCandidate c WHERE c.youtubeAccount.creator.id = :creatorId AND c.analysedAt IS NOT NULL AND (c.mappingVersion IS NULL OR c.mappingVersion <> :version)")
    long countAwaitingRefresh(@Param("creatorId") UUID creatorId, @Param("version") String version);

    /**
     * Resolves the owning creator without loading the full candidate graph.
     *
     * @param id candidate identifier
     * @return owning creator identifier, or empty when the candidate does not exist
     */
    @Query("SELECT c.youtubeAccount.creator.id FROM YoutubeShortCandidate c WHERE c.id = :id")
    Optional<UUID> findCreatorIdByCandidateId(@Param("id") UUID id);

    /**
     * Finds already-persisted candidates during a channel synchronisation pass.
     *
     * @param youtubeVideoIds provider identifiers returned by the current scan
     * @return matching candidates in unspecified order
     */
    List<YoutubeShortCandidate> findAllByYoutubeVideoIdIn(Collection<String> youtubeVideoIds);

    /**
     * Pages one account's candidates whose confidence belongs to the accepted set.
     *
     * @param youtubeAccountId owning account identifier
     * @param confidences accepted classification confidence values
     * @param pageable page bounds and caller-selected ordering
     * @return matching page of candidates
     */
    Page<YoutubeShortCandidate> findByYoutubeAccountIdAndConfidenceIn(
            UUID youtubeAccountId,
            Collection<YoutubeShortConfidence> confidences,
            Pageable pageable);

    /**
     * Loads one candidate with the creator emotional graph required by response mapping.
     * <p>
     * The graph includes nullable profile associations so pre-analysis candidates remain
     * visible instead of being removed by inner joins.
     * </p>
     *
     * @param id candidate identifier
     * @return detailed candidate, or empty when absent
     */
    @EntityGraph(attributePaths = {
            "youtubeAccount",
            "youtubeAccount.creator",
            "youtubeAccount.creator.emotionalProfile",
            "youtubeAccount.creator.emotionalProfile.emotions"
    })
    @Query("SELECT c FROM YoutubeShortCandidate c WHERE c.id = :id")
    Optional<YoutubeShortCandidate> findDetailedById(@Param("id") UUID id);

    /**
     * Loads candidates and their account/creator ownership for batch validation.
     *
     * @param ids requested candidate identifiers
     * @return matching candidates in unspecified order; missing identifiers are omitted
     */
    @EntityGraph(attributePaths = {"youtubeAccount", "youtubeAccount.creator"})
    @Query("SELECT c FROM YoutubeShortCandidate c WHERE c.id IN :ids")
    List<YoutubeShortCandidate> findForBatchAnalysis(@Param("ids") Collection<UUID> ids);

    /**
     * Returns completed YouTube analyses for a creator in deterministic chronological order.
     * <p>
     * Oldest-first ordering, with the stable video identifier as a tie-breaker, is required
     * when rebuilding the recency-weighted profile from persisted content history.
     * </p>
     *
     * @param creatorId creator whose YouTube history is being rebuilt
     * @param state analysis state to include, normally {@link YoutubeAnalysisState#ANALYSED}
     * @return matching candidates ordered from oldest to newest
     */
    @EntityGraph(attributePaths = {"youtubeAccount", "youtubeAccount.creator"})
    @Query("""
            SELECT c FROM YoutubeShortCandidate c
            WHERE c.youtubeAccount.creator.id = :creatorId
                AND (c.analysisState = :state OR c.previousAnalysis IS NOT NULL
                     OR (c.sourceSnapshot IS NOT NULL AND c.analysedAt IS NOT NULL))
            ORDER BY c.publishedAt ASC, c.youtubeVideoId ASC
            """)
    List<YoutubeShortCandidate> findAnalysedForProfileRebuild(
            @Param("creatorId") UUID creatorId,
            @Param("state") YoutubeAnalysisState state);

    /**
     * Counts a creator's candidates in one analysis state without loading entity data.
     *
     * @param creatorId creator identifier
     * @param state state to count
     * @return number of matching candidates
     */
    @Query("""
            SELECT COUNT(c) FROM YoutubeShortCandidate c
            WHERE c.youtubeAccount.creator.id = :creatorId
              AND c.analysisState = :state
            """)
    long countByCreatorIdAndAnalysisState(
            @Param("creatorId") UUID creatorId,
            @Param("state") YoutubeAnalysisState state);

    /**
     * Finds the latest candidate for a creator and state using video ID as a stable tie-breaker.
     *
     * @param creatorId creator identifier
     * @param analysisState state to include
     * @return latest matching candidate, or empty when none exists
     */
    Optional<YoutubeShortCandidate>
            findFirstByYoutubeAccount_Creator_IdAndAnalysisStateOrderByPublishedAtDescYoutubeVideoIdDesc(
                    UUID creatorId,
                    YoutubeAnalysisState analysisState);

    /**
     * Returns a creator's completed content for profile-page cards, newest first.
     *
     * @param creatorId creator identifier
     * @param state analysis state to include
     * @param pageable maximum number of records and page bounds
     * @return matching candidates ordered from newest to oldest
     */
    @Query("""
            SELECT c FROM YoutubeShortCandidate c
            WHERE c.youtubeAccount.creator.id = :creatorId
              AND (c.analysisState = :state OR c.analysedAt IS NOT NULL)
            ORDER BY c.publishedAt DESC
            """)
    List<YoutubeShortCandidate> findAnalysedByCreatorId(
            @Param("creatorId") UUID creatorId,
            @Param("state") YoutubeAnalysisState state,
            Pageable pageable);

    /**
     * Atomically transitions an eligible candidate into the analysing state.
     * <p>
     * The state predicate acts as a compare-and-set boundary: concurrent callers can both
     * observe a candidate, but only one updates it. A successful retry also records a fresh
     * start time and clears the previous failure message. Automatic clear and flush prevent
     * the surrounding persistence context from retaining stale state after the bulk update.
     * </p>
     *
     * @param id candidate to claim
     * @param analysing target in-progress state
     * @param eligibleStates states allowed to transition, normally pending and failed
     * @param startedAt claim timestamp
     * @return {@code 1} when claimed, or {@code 0} when no eligible row was updated
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE YoutubeShortCandidate c
            SET c.analysisState = :analysing,
                c.analysisStartedAt = :startedAt,
                c.failureDetails = null
            WHERE c.id = :id
              AND c.analysisState IN :eligibleStates
            """)
    int claimForAnalysis(
            @Param("id") UUID id,
            @Param("analysing") YoutubeAnalysisState analysing,
            @Param("eligibleStates") Collection<YoutubeAnalysisState> eligibleStates,
            @Param("startedAt") Instant startedAt);

    /**
     * Loads every candidate belonging to a creator so they can be deleted before the
     * creator itself is removed.
     * <p>
     * {@code youtube_short_candidates} has a NOT NULL FK to {@code social_media_accounts}
     * with no cascade, and {@code YoutubeAccount} has no mapped collection of its
     * candidates, so a cascaded creator delete would otherwise fail against this FK.
     * </p>
     * <p>
     * Deliberately a find-then-{@code deleteAll(Iterable)} pair rather than one bulk
     * {@code DELETE} query: each candidate's three {@code @ElementCollection} side
     * tables (tags, evidence, warnings) have a plain FK to this table with no
     * {@code ON DELETE CASCADE} at the database level (see
     * {@code V9__create_youtube_short_candidates.sql}). A bulk JPQL delete bypasses
     * Hibernate's entity-level cascade for those collections and would fail with a
     * foreign key violation on any analysed candidate; {@code deleteAll} removes each
     * entity individually, which correctly cascades the owned collections first.
     * </p>
     *
     * @param creatorId owning creator identifier
     * @return the creator's candidates, in no particular order
     */
    List<YoutubeShortCandidate> findAllByYoutubeAccount_Creator_Id(UUID creatorId);
}
