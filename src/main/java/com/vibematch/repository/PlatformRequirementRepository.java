package com.vibematch.repository;

import com.vibematch.model.PlatformRequirement;
import com.vibematch.model.enums.Platform;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Data access layer for {@link PlatformRequirement} entities.
 *
 * <p>Each {@code PlatformRequirement} defines the minimum follower count and engagement
 * rate a creator must achieve on one platform to qualify for a campaign. A campaign
 * may own multiple requirements — one per target platform — and they are stored in a
 * dedicated {@code platform_requirements} table with a unique constraint on
 * {@code (campaign_id, platform)}.</p>
 *
 * <p>This interface provides both the automatic CRUD operations inherited from
 * {@link JpaRepository} (save, findById, findAll, delete, count, etc.) and custom
 * query methods used during campaign setup and creator matching.</p>
 *
 * @author Karabo Motsileng
 * @version 1.0
 * @since 2026-05-13
 */
@Repository
public interface PlatformRequirementRepository extends JpaRepository<PlatformRequirement, Long> {

    /**
     * Finds all platform requirements belonging to a specific campaign.
     *
     * <p>Used at the start of the matching pipeline to load the full set of thresholds
     * for a campaign before evaluating any creators. Loading them in a single query
     * avoids repeated round-trips inside the matching loop.</p>
     *
     * @param campaignId the UUID of the campaign whose requirements are to be retrieved
     * @return list of all platform requirements for the campaign; empty if none are found
     */
    @Query("SELECT r FROM PlatformRequirement r WHERE r.campaign.id = :campaignId")
    List<PlatformRequirement> findByCampaignId(@Param("campaignId") UUID campaignId);

    /**
     * Finds the platform requirement for a specific campaign and platform combination.
     *
     * <p>The unique constraint on {@code (campaign_id, platform)} guarantees at most one
     * result, so this returns an {@code Optional}. Used when updating or replacing a
     * single requirement without reloading the full campaign.</p>
     *
     * @param campaignId the UUID of the campaign
     * @param platform   the platform whose requirement is to be retrieved
     * @return Optional containing the requirement if found, or empty if not set
     */
    @Query("SELECT r FROM PlatformRequirement r WHERE r.campaign.id = :campaignId AND r.platform = :platform")
    Optional<PlatformRequirement> findByCampaignIdAndPlatform(
            @Param("campaignId") UUID campaignId,
            @Param("platform") Platform platform
    );

    /**
     * Finds all required platform requirements for a specific campaign.
     *
     * <p>Required requirements ({@code required = true}) are evaluated with AND logic:
     * a creator must satisfy all of them. Fetching only the required subset lets the
     * matching engine apply AND checks without filtering in application code.</p>
     *
     * @param campaignId the UUID of the campaign
     * @return list of required platform requirements for the campaign; empty if all are optional
     */
    @Query("SELECT r FROM PlatformRequirement r WHERE r.campaign.id = :campaignId AND r.required = true")
    List<PlatformRequirement> findRequiredByCampaignId(@Param("campaignId") UUID campaignId);

    /**
     * Finds all optional platform requirements for a specific campaign.
     *
     * <p>Optional requirements ({@code required = false}) are evaluated with OR logic:
     * a creator must satisfy at least one of them. Fetching only the optional subset lets
     * the matching engine apply OR checks without filtering in application code.</p>
     *
     * @param campaignId the UUID of the campaign
     * @return list of optional platform requirements for the campaign; empty if all are required
     */
    @Query("SELECT r FROM PlatformRequirement r WHERE r.campaign.id = :campaignId AND r.required = false")
    List<PlatformRequirement> findOptionalByCampaignId(@Param("campaignId") UUID campaignId);
}
