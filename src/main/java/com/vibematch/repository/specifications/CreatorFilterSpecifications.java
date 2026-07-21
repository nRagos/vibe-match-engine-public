package com.vibematch.repository.specifications;

import com.vibematch.model.Creator;
import com.vibematch.model.PlatformRequirement;
import com.vibematch.model.SocialMediaAccount;
import com.vibematch.model.enums.Platform;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import org.springframework.data.jpa.domain.Specification;

import java.util.Set;
import java.util.UUID;

/**
 * Reusable {@link Specification} building blocks for filtering {@link Creator}
 * entities during campaign-builder discovery.
 * <p>
 * Every method here is backed by a correlated {@code EXISTS} subquery rather than
 * a direct join. {@code Creator} owns several to-many associations
 * ({@code socialMediaAccounts}, {@code contentCategories}); joining more than one
 * of them directly in the same query multiplies result rows (a cartesian product),
 * which would corrupt pagination and require {@code DISTINCT} deduplication.
 * {@code EXISTS} avoids this entirely — it only tests for the presence of a
 * matching row without pulling it into the result set.
 * </p>
 *
 * @author Karabo Motsileng
 * @version 1.0
 * @since 2026-07-20
 */
public final class CreatorFilterSpecifications {

    private CreatorFilterSpecifications() {
    }

    /**
     * Matches creators with at least one social media account on any of the given
     * platforms.
     * <p>
     * Always applied, regardless of which toggleable filters the Brand Manager has
     * selected — a creator absent from every platform the campaign targets can
     * never qualify.
     * </p>
     *
     * @param requiredPlatforms the platforms the campaign targets
     * @return a specification matching creators present on at least one of them
     */
    public static Specification<Creator> hasPresenceOnAnyRequiredPlatform(Set<Platform> requiredPlatforms) {
        return (root, query, cb) -> {
            if (requiredPlatforms == null || requiredPlatforms.isEmpty()) {
                return cb.conjunction();
            }

            Subquery<UUID> subquery = query.subquery(UUID.class);
            Root<SocialMediaAccount> account = subquery.from(SocialMediaAccount.class);
            subquery.select(account.get("id"))
                    .where(
                            cb.equal(account.get("creator"), root),
                            account.get("platform").in(requiredPlatforms)
                    );

            return cb.exists(subquery);
        };
    }

    /**
     * Matches creators whose {@code contentCategories} overlap with the campaign's
     * required categories.
     * <p>
     * Toggleable filter dimension: {@link com.vibematch.model.enums.FilterDimension#CONTENT_CATEGORY}.
     * </p>
     *
     * @param campaignCategories the campaign's content categories
     * @return a specification matching creators with at least one shared category
     */
    public static Specification<Creator> hasCategoryOverlap(Set<String> campaignCategories) {
        return (root, query, cb) -> {
            if (campaignCategories == null || campaignCategories.isEmpty()) {
                return cb.conjunction();
            }

            Subquery<String> subquery = query.subquery(String.class);
            Root<Creator> correlatedRoot = subquery.correlate(root);
            Join<Creator, String> categories = correlatedRoot.join("contentCategories");
            subquery.select(categories).where(categories.in(campaignCategories));

            return cb.exists(subquery);
        };
    }

    /**
     * Matches creators with at least one account whose {@code followerCount} falls
     * within the {@code [min, max]} range that the campaign's platform requirement
     * defines for that same platform.
     * <p>
     * Toggleable filter dimension: {@link com.vibematch.model.enums.FilterDimension#FOLLOWER_RANGE}.
     * The {@link PlatformRequirement} is joined inside the subquery — not the
     * campaign's requirements as a whole — so each account is checked against its
     * own platform's thresholds (an Instagram account is never compared against a
     * TikTok minimum).
     * </p>
     *
     * @param campaignId the campaign whose platform requirements define the ranges
     * @return a specification matching creators with an in-range account on a
     *         campaign-targeted platform
     */
    public static Specification<Creator> meetsFollowerRangeOnRequiredPlatforms(UUID campaignId) {
        return (root, query, cb) -> {
            Subquery<UUID> subquery = query.subquery(UUID.class);
            Root<SocialMediaAccount> account = subquery.from(SocialMediaAccount.class);
            Root<PlatformRequirement> requirement = subquery.from(PlatformRequirement.class);

            subquery.select(account.get("id"))
                    .where(
                            cb.equal(account.get("creator"), root),
                            cb.equal(requirement.get("campaign").get("id"), campaignId),
                            cb.equal(requirement.get("platform"), account.get("platform")),
                            cb.ge(account.get("followerCount").as(Double.class), requirement.get("minFollowersOrSubscribers")),
                            cb.le(account.get("followerCount").as(Double.class), requirement.get("maxFollowersOrSubscribers"))
                    );

            return cb.exists(subquery);
        };
    }

    /**
     * Matches creators with at least one verified account, on any platform.
     * <p>
     * Toggleable filter dimension: {@link com.vibematch.model.enums.FilterDimension#VERIFICATION_BADGE}.
     * Deliberately platform-agnostic and independent of {@link PlatformRequirement}
     * — verification is a creator-authenticity signal, not a per-platform
     * threshold, so this is a plain {@code EXISTS} on {@code social_media_accounts}
     * with no join to {@code platform_requirements}.
     * </p>
     *
     * @return a specification matching creators with at least one verified account
     */
    public static Specification<Creator> hasAnyVerifiedAccount() {
        return (root, query, cb) -> {
            Subquery<UUID> subquery = query.subquery(UUID.class);
            Root<SocialMediaAccount> account = subquery.from(SocialMediaAccount.class);
            subquery.select(account.get("id"))
                    .where(
                            cb.equal(account.get("creator"), root),
                            cb.isTrue(account.get("verified"))
                    );

            return cb.exists(subquery);
        };
    }
}
