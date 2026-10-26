package com.vibematch.repository;

import com.vibematch.model.Campaign;
import com.vibematch.model.enums.CampaignStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Spring Data JPA repository for {@link Campaign} entities.
 * <p>
 * Provides filtered lookups by brand, status, and creator, as well as a
 * JOIN FETCH method that loads the full emotional profile graph in a single
 * query to avoid lazy-loading N+1 problems in the service layer.
 * </p>
 *
 * @author Karabo Motsileng
 * @version 1.0
 * @since 2026-05-15
 */
@Repository
public interface CampaignRepository extends JpaRepository<Campaign, UUID> {

    /** Lock the root before loading its lazy emotion graph; shared by editing and matching. */
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM Campaign c WHERE c.id = :id")
    Optional<Campaign> findByIdForUpdate(@Param("id") UUID id);

    /**
     * Returns all campaigns owned by the given brand, ordered from newest to
     * oldest.
     *
     * @param brandId the UUID of the owning brand
     * @return campaigns belonging to the brand, sorted by {@code createdAt}
     *         descending
     */
    @Query("SELECT c FROM Campaign c WHERE c.brand.id = :brandId ORDER BY c.createdAt DESC")
    List<Campaign> findByBrandId(@Param("brandId") UUID brandId);

    /**
     * Returns all campaigns in the given lifecycle status, ordered from newest to
     * oldest.
     *
     * @param status the campaign lifecycle status to filter by
     * @return campaigns matching the given status, sorted by {@code createdAt}
     *         descending
     */
    @Query("SELECT c FROM Campaign c WHERE c.status = :status ORDER BY c.createdAt DESC")
    List<Campaign> findByStatus(@Param("status") CampaignStatus status);

    /**
     * Returns all campaigns owned by the given brand that are in the given
     * lifecycle status.
     *
     * @param brandId the UUID of the owning brand
     * @param status  the campaign lifecycle status to filter by
     * @return campaigns matching both the brand and status constraints
     */
    @Query("SELECT c FROM Campaign c WHERE c.brand.id = :brandId AND c.status = :status")
    List<Campaign> findByBrandIdAndStatus(@Param("brandId") UUID brandId,
            @Param("status") CampaignStatus status);

    /**
     * Returns all campaigns created by the given user identifier, ordered from
     * newest to oldest.
     *
     * @param createdBy the identifier of the Brand Manager who created the
     *                  campaigns
     * @return campaigns created by the specified user, sorted by {@code createdAt}
     *         descending
     */
    @Query("SELECT c FROM Campaign c WHERE c.createdBy = :createdBy ORDER BY c.createdAt DESC")
    List<Campaign> findByCreatedBy(@Param("createdBy") String createdBy);

    /**
     * Returns all campaigns that are not in the given status, ordered from newest
     * to oldest.
     * <p>
     * Intended to be called with {@code CampaignStatus.ARCHIVED} so that the
     * service layer
     * retrieves only campaigns that are still part of the active lifecycle. The
     * status value
     * is passed as a parameter rather than inlined so that Hibernate version
     * differences
     * cannot affect enum resolution.
     * </p>
     *
     * @param archivedStatus the status to exclude; callers should pass
     *                       {@code CampaignStatus.ARCHIVED}
     * @return campaigns whose status is not equal to {@code archivedStatus}, sorted
     *         by
     *         {@code createdAt} descending
     */
    @Query("SELECT c FROM Campaign c WHERE c.status <> :archivedStatus ORDER BY c.createdAt DESC")
    List<Campaign> findActiveCampaigns(@Param("archivedStatus") CampaignStatus archivedStatus);

    /**
     * Returns a campaign with its {@code targetEmotionalProfile} and the profile's
     * {@code emotions} vector fully initialised, loaded in a single query.
     * <p>
     * Both joins are {@code LEFT JOIN FETCH} because
     * {@code targetEmotionalProfile.emotions}
     * is a separate lazy association that must be fetched explicitly; using inner
     * joins would
     * risk excluding valid data if any association were null.
     * </p>
     *
     * @param id the UUID of the campaign to load
     * @return the campaign with its emotional profile graph populated, or empty if
     *         not found
     */
    @Query("SELECT c FROM Campaign c " +
            "LEFT JOIN FETCH c.targetEmotionalProfile ep " +
            "LEFT JOIN FETCH ep.emotions " +
            "WHERE c.id = :id")
    Optional<Campaign> findByIdWithEmotionalProfile(@Param("id") UUID id);

    /**
     * Page of campaigns with the brand and target profile already attached.
     * <p>
     * Only to-one associations are fetched here - joining a collection alongside
     * {@code Pageable} makes Hibernate drop the SQL LIMIT and paginate in memory
     * instead, which defeats the whole point. {@code brand} ({@code @ManyToOne}),
     * {@code targetEmotionalProfile}, and {@code emotions} (both {@code @OneToOne})
     * don't multiply rows, so LIMIT still means what it says.
     * </p>
     */
    @EntityGraph(attributePaths = { "brand", "targetEmotionalProfile", "targetEmotionalProfile.emotions" })
    Page<Campaign> findAllBy(Pageable pageable);

    /**
     * Same page as {@link #findAllBy}, narrowed to campaigns whose name contains the
     * given text, case-insensitively.
     * <p>
     * The {@code @EntityGraph} is repeated here on purpose - it does not carry over
     * from {@code findAllBy}, and without it the search path quietly falls back to a
     * lookup per campaign, which is the exact N+1 the list path was fixed to avoid.
     * </p>
     */
    @EntityGraph(attributePaths = { "brand", "targetEmotionalProfile", "targetEmotionalProfile.emotions" })
    Page<Campaign> findByNameContainingIgnoreCase(String name, Pageable pageable);

    /**
     * Counts campaigns whose status is NOT any of the given values.
     * <p>
     * Used by the dashboard stats endpoint with {@code FINALISED, ARCHIVED} to
     * get the "still in flight" count without pulling every row into memory.
     * </p>
     *
     * @param statuses lifecycle statuses to exclude from the count
     * @return how many campaigns fall outside the excluded statuses
     */
    long countByStatusNotIn(Collection<CampaignStatus> statuses);
}
