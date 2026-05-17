package com.vibematch.model;

import com.vibematch.model.enums.Platform;
import jakarta.persistence.Column;
import jakarta.persistence.DiscriminatorColumn;
import jakarta.persistence.DiscriminatorType;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Inheritance;
import jakarta.persistence.InheritanceType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Abstract JPA entity representing a creator's account on any supported social
 * media platform.
 *
 * <p>
 * This is the parent class for all platform-specific account entities
 * ({@code InstagramAccount}, {@code TiktokAccount}, {@code YoutubeAccount}).
 * Subclasses provide platform-specific behaviour via
 * {@link #getFollowerTerm()};
 * no additional columns are defined in the subclasses, which is why
 * {@link InheritanceType#SINGLE_TABLE} is used. A joined-table strategy would
 * add
 * a cross-join to every account query for no benefit when the discriminator
 * column
 * already identifies the platform.
 * </p>
 *
 * <p>
 * The design principle behind this class is that every stored attribute is
 * consumed
 * by at least one piece of business logic:
 * </p>
 * <ul>
 * <li>{@link #followerCount} →
 * {@code PlatformRequirement.minFollowersOrSubscribers}
 * comparison in {@code PlatformRequirement.meetsRequirement()}</li>
 * <li>{@link #engagementRate} → {@code PlatformRequirement.minEngagementRate}
 * comparison in {@code PlatformRequirement.meetsRequirement()}</li>
 * <li>{@link #verified} → {@code Campaign.verificationBadgeRequired} check in
 * {@code Creator.isVerifiedOnAnyPlatform()}</li>
 * </ul>
 * <p>
 * No metrics are stored speculatively.
 * </p>
 *
 * @author Karabo Motsileng
 * @version 1.0
 * @since 2026-05-12
 */
@Entity
@Table(name = "social_media_accounts")
@Inheritance(strategy = InheritanceType.SINGLE_TABLE)
@DiscriminatorColumn(name = "platform_type", discriminatorType = DiscriminatorType.STRING)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public abstract class SocialMediaAccount {

    /**
     * The unique identifier for this social media account.
     */
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    /**
     * The social media platform this account belongs to (e.g., INSTAGRAM, TIKTOK,
     * YOUTUBE).
     *
     * <p>
     * Stored as a {@code STRING} so that adding new platforms to the
     * {@link Platform}
     * enum does not silently corrupt existing rows the way ordinal storage would.
     * </p>
     */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Platform platform;

    /**
     * The creator's handle on this platform (e.g., "@fashionista_za").
     */
    @Column(nullable = false)
    private String username;

    /**
     * The number of followers (Instagram/TikTok) or subscribers (YouTube) this
     * account has.
     *
     * <p>
     * All platforms normalise audience size into this single field so that
     * {@code PlatformRequirement.meetsRequirement()} can compare against
     * {@code minFollowersOrSubscribers} without platform-specific branching.
     * YouTube's
     * subscriber count is stored here despite the terminology difference; the
     * {@link #getFollowerTerm()} method surfaces the correct label for UI display.
     * </p>
     */
    @Column(nullable = false)
    private Long followerCount;

    /**
     * The account's engagement rate, expressed as a decimal between {@code 0.0} and
     * {@code 1.0} inclusive (e.g., {@code 0.0523} represents 5.23%).
     *
     * <p>
     * Precision 5, scale 4 supports values up to {@code 0.9999} (99.99%).
     * {@link BigDecimal} is used to avoid floating-point rounding errors during the
     * comparisons performed by {@code PlatformRequirement.meetsRequirement()}
     * against
     * {@code minEngagementRate}.
     * </p>
     */
    @Column(precision = 5, scale = 4, nullable = false)
    private BigDecimal engagementRate;

    /**
     * Whether this account holds a platform-issued verification badge.
     *
     * <p>
     * Represents the blue checkmark on Instagram, the verified badge on TikTok, and
     * the verified channel checkmark on YouTube. Used by
     * {@code Creator.isVerifiedOnAnyPlatform()}, which is called during
     * campaign-wide
     * {@code verificationBadgeRequired} checks. A creator passes the check if at
     * least
     * one of their accounts has this flag set to {@code true}.
     * </p>
     */
    @Column(nullable = false)
    private boolean verified;

    /**
     * Full URL to this account's profile page (e.g.,
     * {@code "https://www.instagram.com/fashionista_za"}).
     */
    private String accountUrl;

    /**
     * The {@link Creator} who owns this account.
     *
     * <p>
     * Loaded with {@link FetchType#LAZY} because when accounts are fetched in bulk
     * during matching, the full {@code Creator} object graph is not always needed.
     * Eager loading here would trigger a query per row (N+1). The bidirectional
     * relationship allows navigation from an account back to its creator when the
     * context requires it.
     * </p>
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "creator_id", nullable = false)
    private Creator creator;

    /**
     * Timestamp of when this account's metrics were last synchronised from the
     * platform's API.
     *
     * <p>
     * Needed to assess data freshness during matching. A {@code followerCount}
     * that was last synced six months ago may not reflect the creator's current
     * reach,
     * which could produce misleading comparison results against campaign
     * thresholds.
     * </p>
     */
    private Instant lastSyncedAt;

    /**
     * Returns the platform-specific terminology used for the audience metric.
     *
     * <p>
     * Returns {@code "followers"} for Instagram and TikTok, and
     * {@code "subscribers"} for YouTube. Used by the view layer to render labels
     * such
     * as "50,000 followers" or "50,000 subscribers" without requiring switch
     * statements
     * in the UI.
     * </p>
     *
     * @return the audience terminology string appropriate for this platform
     */
    public abstract String getFollowerTerm();

    /**
     * Validates that this account's attributes satisfy the business rules required
     * for matching to work correctly.
     *
     * <p>
     * Called by {@code Creator.addSocialMediaAccount()} to ensure no invalid
     * account
     * enters the system. Only fields that participate in
     * {@code PlatformRequirement.meetsRequirement()} comparisons are validated
     * here:
     * an invalid {@code followerCount} or {@code engagementRate} would silently
     * produce incorrect matching results.
     * </p>
     *
     * <p>
     * The following rules are enforced:
     * </p>
     * <ul>
     * <li>{@code platform} must not be {@code null}.</li>
     * <li>{@code username} must not be {@code null} or blank.</li>
     * <li>{@code followerCount} must not be {@code null} and must be {@code >= 0}
     * ({@code 0} is valid for a brand-new account with no audience yet).</li>
     * <li>{@code engagementRate} must not be {@code null} and must be between
     * {@code 0.0} and {@code 1.0} inclusive.</li>
     * </ul>
     *
     * @throws IllegalArgumentException if any validation rule is violated
     */
    public void validateAccount() {
        if (platform == null) {
            throw new IllegalArgumentException("platform must not be null");
        }

        if (username == null || username.isBlank()) {
            throw new IllegalArgumentException("username must not be null or blank");
        }

        if (followerCount == null || followerCount < 0) {
            throw new IllegalArgumentException(
                    "followerCount must be non-negative (0 means new account with no followers yet)");
        }

        if (engagementRate == null
                || engagementRate.compareTo(BigDecimal.ZERO) < 0
                || engagementRate.compareTo(BigDecimal.ONE) > 0) {
            throw new IllegalArgumentException(
                    "engagementRate must be between 0.0 and 1.0 (e.g., 0.05 for 5%)");
        }
    }
}
