package com.vibematch.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.vibematch.model.Creator;
import com.vibematch.dto.CreatorKeywordText;
import jakarta.persistence.LockModeType;

/**
 * Spring Data JPA repository for {@link Creator} entities.
 * <p>
 * Provides lookup methods by name and content category, a profile-ID lookup for
 * reverse navigation from the emotional profile service, and two JOIN FETCH methods
 * that load the lazy emotional profile graph in a single query to avoid N+1 problems
 * in the service and matching layers.
 * </p>
 * <p>
 * Also extends {@link JpaSpecificationExecutor} so filter services can compose
 * dynamic {@code Specification<Creator>} predicates (e.g. campaign-builder
 * discovery filters) without hand-writing JPQL for every combination.
 * </p>
 * <p>
 * Creator-analysis completion uses a pessimistic write lookup to serialise updates to
 * the persisted content count and recency-weighted emotional profile.
 * </p>
 *
 * @author Karabo Motsileng
 * @author Gabriel Chetty
 * @version 2.0
 * @since 2026-08-09
 */
@Repository
public interface CreatorRepository extends JpaRepository<Creator, UUID>, JpaSpecificationExecutor<Creator> {

    /** Reads only saved labels for a bounded batch, without loading the creator profile graph. */
    @Query("SELECT new com.vibematch.dto.CreatorKeywordText(c.id, category) "
            + "FROM Creator c JOIN c.contentCategories category WHERE c.id IN :ids")
    List<CreatorKeywordText> findKeywordCategories(@Param("ids") List<UUID> ids);

    Page<Creator> findByNameContainingIgnoreCase(String name, Pageable pageable);

    /**
     * Returns the creator whose {@code name} exactly matches the given value.
     *
     * @param name the creator's full name or public handle
     * @return the matching creator, or empty if none exists
     */
    @Query("SELECT c FROM Creator c WHERE c.name = :name")
    Optional<Creator> findByName(@Param("name") String name);

    /**
     * Returns all creators who have the given string in their {@code contentCategories}
     * collection.
     * <p>
     * {@code DISTINCT} is used because a single creator row can match multiple times if
     * the collection join produces duplicate rows.
     * </p>
     *
     * @param category the content category to filter by (e.g. {@code "fashion"})
     * @return distinct creators tagged with the given category
     */
    @Query("SELECT DISTINCT c FROM Creator c JOIN c.contentCategories cat WHERE cat = :category")
    List<Creator> findByContentCategory(@Param("category") String category);

    /**
     * Returns the creator whose {@code emotionalProfile.id} matches the given UUID.
     * <p>
     * Used by the emotional profile service to resolve the owning creator from a
     * profile identifier without requiring a bidirectional relationship on the entity.
     * </p>
     *
     * @param emotionalProfileId the UUID of the creator's emotional profile
     * @return the owning creator, or empty if none exists
     */
    @Query("SELECT c FROM Creator c WHERE c.emotionalProfile.id = :emotionalProfileId")
    Optional<Creator> findByEmotionalProfileId(@Param("emotionalProfileId") UUID emotionalProfileId);

    /**
     * Returns a creator with its {@code emotionalProfile} and the profile's
     * {@code emotions} vector fully initialised, loaded in a single query.
     * <p>
     * Both joins are {@code LEFT JOIN FETCH} because {@code emotionalProfile} is nullable
     * — a creator can exist before the AI analysis pipeline has completed. Inner joins
     * would silently exclude such creators.
     * </p>
     *
     * @param id the UUID of the creator to load
     * @return the creator with its emotional profile and emotion vector populated,
     *         or empty if not found
     */
    @Query("SELECT c FROM Creator c " +
           "LEFT JOIN FETCH c.emotionalProfile ep " +
           "LEFT JOIN FETCH ep.emotions " +
           "WHERE c.id = :id")
    Optional<Creator> findByIdWithEmotionalProfile(@Param("id") UUID id);

    /**
     * Loads a creator while holding a pessimistic database write lock.
     * <p>
     * YouTube analysis completion reads and updates both the analysed-content count and
     * emotional profile. Retaining this lock for the surrounding transaction prevents two
     * completions from blending against the same stale profile snapshot.
     * </p>
     *
     * @param id creator identifier
     * @return the locked creator, or empty when absent
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM Creator c WHERE c.id = :id")
    Optional<Creator> findByIdForUpdate(@Param("id") UUID id);

    /**
     * Returns a creator with its complete emotional object graph fully initialised,
     * loaded in a single query.
     * <p>
     * The graph includes: {@code emotionalProfile}, its {@code emotions} vector,
     * its {@code shift} arc, the arc's ordered {@code segments}, and each segment's
     * {@code emotionVector}. All five joins are {@code LEFT JOIN FETCH} because
     * {@code emotionalProfile} and {@code shift} are nullable and {@code segments}
     * may be empty — inner joins would silently exclude creators or profiles with
     * incomplete data.
     * </p>
     *
     * @param id the UUID of the creator to load
     * @return the creator with its full emotional graph populated, or empty if not found
     */
    @Query("SELECT c FROM Creator c " +
           "LEFT JOIN FETCH c.emotionalProfile ep " +
           "LEFT JOIN FETCH ep.emotions " +
           "LEFT JOIN FETCH ep.shift s " +
           "LEFT JOIN FETCH s.segments seg " +
           "LEFT JOIN FETCH seg.emotionVector " +
           "WHERE c.id = :id")
    Optional<Creator> findByIdWithFullGraph(@Param("id") UUID id);

    /**
     * Returns the given creators with their {@code emotionalProfile} and its
     * {@code emotions} vector initialised, for use by the bulk matching/scoring
     * pipeline. Both are needed together: {@code VibeMatchService} reads
     * {@code creator.getEmotionalProfile().getEmotions()} when computing emotional
     * alignment, so the graph fetches the nested {@code emotions} association up
     * front rather than leaving it lazy.
     * <p>
     * {@code socialMediaAccounts} and {@code contentCategories} are intentionally
     * left out of this graph: both are {@code List}-typed ({@code @ElementCollection}
     * / {@code @OneToMany}) associations, and JPA cannot {@code JOIN FETCH} more than
     * one such collection in a single query without throwing
     * {@code MultipleBagFetchException}. They are loaded instead via
     * {@code @BatchSize(100)} on {@link Creator}, which batches their queries across
     * up to 100 creators at a time when the matching loop touches them.
     * </p>
     *
     * @param ids the UUIDs of the creators to load
     * @return the matching creators with their emotional profile and emotions populated
     */
    @EntityGraph(attributePaths = {"emotionalProfile", "emotionalProfile.emotions"})
    List<Creator> findWithEmotionalProfileByIdIn(List<UUID> ids);

    /**
     * Page of creators with their emotional profile already attached.
     * <p>
     * Only to-one associations here. {@code socialMediaAccounts} is deliberately
     * left out: joining a collection alongside {@code Pageable} makes Hibernate
     * drop the SQL LIMIT and paginate in memory. It's already {@code @BatchSize(100)},
     * so it costs one batched query per hundred creators, not one per creator.
     * </p>
     */
    @EntityGraph(attributePaths = { "emotionalProfile", "emotionalProfile.emotions" })
    Page<Creator> findAllBy(Pageable pageable);

    /**
     * Search counterpart to {@link #findAllBy}, with the same fetch graph. Kept
     * separate from {@link #findByNameContainingIgnoreCase} above, which the
     * analyse-page picker uses and doesn't need the profile joined.
     */
    @EntityGraph(attributePaths = { "emotionalProfile", "emotionalProfile.emotions" })
    Page<Creator> searchByNameContainingIgnoreCase(String name, Pageable pageable);
}
