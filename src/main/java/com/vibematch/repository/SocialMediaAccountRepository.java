package com.vibematch.repository;

import com.vibematch.model.SocialMediaAccount;
import com.vibematch.model.enums.Platform;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Data access layer for {@link SocialMediaAccount} entities.
 *
 * <p>Because {@code SocialMediaAccount} uses {@code SINGLE_TABLE} inheritance, this
 * repository queries the single {@code social_media_accounts} table and returns the
 * correct concrete subtype ({@code InstagramAccount}, {@code TiktokAccount},
 * {@code YoutubeAccount}) based on the {@code platform_type} discriminator column.
 * No separate repository is needed per subclass.</p>
 *
 * <p>This interface provides both the automatic CRUD operations inherited from
 * {@link JpaRepository} (save, findById, findAll, delete, count, etc.) and custom
 * query methods for account-specific searches used during creator matching.</p>
 *
 * @author Karabo Motsileng
 * @version 1.0
 * @since 2026-05-13
 */
@Repository
public interface SocialMediaAccountRepository extends JpaRepository<SocialMediaAccount, UUID> {

    /**
     * Finds all social media accounts belonging to a specific creator.
     *
     * <p>Used to load a creator's full account portfolio when evaluating platform
     * requirements during campaign matching, avoiding a full table scan by filtering
     * on the indexed {@code creator_id} foreign key.</p>
     *
     * @param creatorId the UUID of the creator whose accounts are to be retrieved
     * @return list of all accounts owned by the creator; empty if none are found
     */
    @Query("SELECT a FROM SocialMediaAccount a WHERE a.creator.id = :creatorId")
    List<SocialMediaAccount> findByCreatorId(@Param("creatorId") UUID creatorId);

    /**
     * Finds all social media accounts on a specific platform.
     *
     * <p>Useful for platform-level analytics and for pre-filtering the account pool
     * before running creator matching against a campaign that targets a single platform.</p>
     *
     * @param platform the platform to filter by (e.g., {@code Platform.INSTAGRAM})
     * @return list of all accounts on the given platform; empty if none are found
     */
    @Query("SELECT a FROM SocialMediaAccount a WHERE a.platform = :platform")
    List<SocialMediaAccount> findByPlatform(@Param("platform") Platform platform);

    /**
     * Finds all accounts owned by a specific creator on a specific platform.
     *
     * <p>A creator may hold more than one account on the same platform (e.g., a personal
     * and a brand Instagram account). This method retrieves all of them so that
     * {@code PlatformRequirement.meetsRequirement()} can evaluate each one and pass if
     * any single account meets both thresholds.</p>
     *
     * @param creatorId the UUID of the creator
     * @param platform  the platform to filter by
     * @return list of matching accounts; empty if the creator has no account on the platform
     */
    @Query("SELECT a FROM SocialMediaAccount a WHERE a.creator.id = :creatorId AND a.platform = :platform")
    List<SocialMediaAccount> findByCreatorIdAndPlatform(
            @Param("creatorId") UUID creatorId,
            @Param("platform") Platform platform
    );

    /**
     * Finds the account with the given username on the given platform.
     *
     * <p>Usernames are unique per platform, so this returns an {@code Optional} rather
     * than a list. Used for duplicate-detection when a creator attempts to register an
     * account that already exists in the system.</p>
     *
     * @param username the platform handle to search for
     * @param platform the platform on which to search
     * @return Optional containing the account if found, or empty if no match exists
     */
    @Query("SELECT a FROM SocialMediaAccount a WHERE a.username = :username AND a.platform = :platform")
    Optional<SocialMediaAccount> findByUsernameAndPlatform(
            @Param("username") String username,
            @Param("platform") Platform platform
    );

    /**
     * Finds all verified accounts on a specific platform.
     *
     * <p>Used when a campaign sets {@code verificationBadgeRequired = true}. Pre-filtering
     * verified accounts per platform reduces the candidate pool before full matching runs,
     * improving throughput for large creator datasets.</p>
     *
     * @param platform the platform to filter by
     * @return list of verified accounts on the given platform; empty if none are found
     */
    @Query("SELECT a FROM SocialMediaAccount a WHERE a.platform = :platform AND a.verified = true")
    List<SocialMediaAccount> findVerifiedByPlatform(@Param("platform") Platform platform);
}
