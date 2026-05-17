package com.vibematch.repository;

import com.vibematch.model.EmotionalProfile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Spring Data JPA repository for {@link EmotionalProfile} entities.
 * <p>
 * Provides a model-based lookup and two JOIN FETCH methods that load lazy
 * associations in a single query. The lightweight fetch loads only the emotion
 * vector for quick score comparisons; the full-graph fetch loads the complete
 * arc and segment hierarchy for vibe timeline and deep matching operations.
 * </p>
 *
 * @author Karabo Motsileng
 * @version 1.0
 * @since 2026-05-15
 */
@Repository
public interface EmotionalProfileRepository extends JpaRepository<EmotionalProfile, UUID> {

    /**
     * Returns all emotional profiles that use the given emotional model or framework.
     *
     * @param emotionalModel the name of the emotional model (e.g. {@code "plutchik"})
     * @return profiles configured with the given emotional model
     */
    @Query("SELECT ep FROM EmotionalProfile ep WHERE ep.emotionalModel = :emotionalModel")
    List<EmotionalProfile> findByEmotionalModel(@Param("emotionalModel") String emotionalModel);

    /**
     * Returns an emotional profile with its {@code emotions} vector fully initialised,
     * loaded in a single query.
     * <p>
     * Intended for lightweight operations such as vibe score comparisons that only
     * require the emotion weights and do not need the full arc or segment graph.
     * {@code LEFT JOIN FETCH} is used so that a profile whose emotions association is
     * unexpectedly absent is still returned rather than silently excluded.
     * </p>
     *
     * @param id the UUID of the emotional profile to load
     * @return the profile with its emotions vector populated, or empty if not found
     */
    @Query("SELECT ep FROM EmotionalProfile ep " +
           "LEFT JOIN FETCH ep.emotions " +
           "WHERE ep.id = :id")
    Optional<EmotionalProfile> findByIdWithEmotionsOnly(@Param("id") UUID id);

    /**
     * Returns an emotional profile with its complete object graph fully initialised,
     * loaded in a single query.
     * <p>
     * The graph includes: the {@code emotions} vector, the {@code shift} arc, the arc's
     * ordered {@code segments}, and each segment's {@code emotionVector}. All four joins
     * are {@code LEFT JOIN FETCH} because {@code shift} is nullable and {@code segments}
     * may be empty — inner joins would silently exclude valid profiles and produce
     * incorrect scoring results.
     * </p>
     *
     * @param id the UUID of the emotional profile to load
     * @return the profile with its full emotional graph populated, or empty if not found
     */
    @Query("SELECT ep FROM EmotionalProfile ep " +
           "LEFT JOIN FETCH ep.emotions " +
           "LEFT JOIN FETCH ep.shift s " +
           "LEFT JOIN FETCH s.segments seg " +
           "LEFT JOIN FETCH seg.emotionVector " +
           "WHERE ep.id = :id")
    Optional<EmotionalProfile> findByIdWithFullGraph(@Param("id") UUID id);
}
