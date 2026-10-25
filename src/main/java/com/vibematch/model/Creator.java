package com.vibematch.model;

import jakarta.persistence.CascadeType;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.BatchSize;

import jakarta.persistence.ElementCollection;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * JPA entity representing a content creator (influencer) on the VibeMatch
 * platform.
 *
 * <p>
 * A {@code Creator} holds one or more {@link SocialMediaAccount} instances
 * (Instagram, TikTok, YouTube) and an {@link EmotionalProfile} derived from
 * their content.
 * These are the two data sources used when evaluating a creator against a brand
 * campaign.
 * </p>
 *
 * <p>
 * During campaign creator discovery,
 * {@code Campaign.creatorMeetsRequirements()} evaluates
 * a {@code Creator} in three stages:
 * </p>
 * <ol>
 * <li><b>Content categories</b> — campaign's {@code contentCategories} is
 * compared against
 * this creator's {@link #contentCategories}. At least one overlap is
 * required.</li>
 * <li><b>Verification badge</b> — if the campaign has
 * {@code verificationBadgeRequired = true},
 * {@link #isVerifiedOnAnyPlatform()} is called to confirm the creator holds a
 * platform
 * verification badge on at least one account.</li>
 * <li><b>Platform-specific requirements</b> — each {@code PlatformRequirement}
 * calls
 * {@code meetsRequirement(creator)}, which reads the creator's
 * {@link #socialMediaAccounts} to compare follower counts and engagement
 * rates.</li>
 * </ol>
 *
 * <p>
 * This class deliberately does NOT aggregate cross-platform metrics such as a
 * total
 * follower count or average engagement rate. Follower and subscriber counts are
 * platform-specific, and {@code PlatformRequirement.meetsRequirement()}
 * evaluates each
 * platform individually. Summing or averaging across platforms serves no
 * business purpose
 * in the current matching model.
 * </p>
 *
 * @author Karabo Motsileng
 * @version 1.0
 * @since 2026-05-12
 */
@Entity
@Table(name = "creators")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Creator {

    /**
     * The unique identifier for this creator.
     */
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    /**
     * The creator's full name or public handle (e.g., "Karabo Motsileng" or
     * "@karabo_creates").
     */
    @Column(nullable = false)
    private String name;

    /**
     * A short biography or description of the creator and their content focus.
     */
    @Column(length = 1000)
    private String bio;

    /**
     * URL to the creator's profile picture.
     */
    private String profileImageUrl;

    /**
     * Platform-agnostic content categories that describe this creator's niches
     * across all
     * their social media accounts.
     *
     * <p>
     * Examples: {@code "fashion"}, {@code "tech"}, {@code "student"},
     * {@code "residence life"}, {@code "fitness"}. These categories are not tied to
     * any
     * specific platform — a creator who makes fashion content on both TikTok and
     * Instagram
     * would have {@code "fashion"} listed once here.
     * </p>
     *
     * <p>
     * During matching, {@code Campaign.creatorMeetsRequirements()} checks whether
     * at least
     * ONE of this creator's categories appears in the campaign's required
     * {@code contentCategories} list. Order in this list may be meaningful for UI
     * display
     * (primary category first), but matching logic treats the list as an unordered
     * set and
     * only tests for any overlap. {@link List} is used over {@link java.util.Set}
     * to preserve
     * insertion order for display purposes.
     * </p>
     */
    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "creator_content_categories", joinColumns = @JoinColumn(name = "creator_id"))
    @Column(name = "category")
    @BatchSize(size = 100)
    @Builder.Default
    private List<String> contentCategories = new ArrayList<>();

    /**
     * Languages the creator commonly uses in content or captions.
     */
    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "creator_languages", joinColumns = @JoinColumn(name = "creator_id"))
    @Column(name = "language")
    @Builder.Default
    private List<String> languages = new ArrayList<>();

    /**
     * Lower bound of the creator's typical audience age range.
     */
    private Integer audienceMinAge;

    /**
     * Upper bound of the creator's typical audience age range.
     */
    private Integer audienceMaxAge;

    /**
     * Primary locations represented in the creator's audience.
     */
    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "creator_audience_locations", joinColumns = @JoinColumn(name = "creator_id"))
    @Column(name = "location")
    @Builder.Default
    private List<String> audienceLocations = new ArrayList<>();

    /**
     * Interests inferred or supplied for the creator's audience.
     */
    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "creator_audience_interests", joinColumns = @JoinColumn(name = "creator_id"))
    @Column(name = "interest")
    @Builder.Default
    private List<String> audienceInterests = new ArrayList<>();

    /**
     * All social media accounts (Instagram, TikTok, YouTube) owned by this creator.
     *
     * <p>
     * This is a polymorphic collection: at runtime it may contain a mix of
     * {@code InstagramAccount}, {@code TiktokAccount}, and {@code YoutubeAccount}
     * instances,
     * made possible by {@code SocialMediaAccount}'s {@code SINGLE_TABLE}
     * inheritance.
     * </p>
     *
     * <p>
     * Relationship details:
     * </p>
     * <ul>
     * <li><b>Bidirectional</b>: {@code SocialMediaAccount} has a {@code @ManyToOne}
     * back
     * to {@code Creator}. Use {@link #addSocialMediaAccount(SocialMediaAccount)}
     * and
     * {@link #removeSocialMediaAccount(SocialMediaAccount)} to keep both sides in
     * sync.</li>
     * <li><b>{@code CascadeType.ALL}</b>: saving, updating, or deleting a
     * {@code Creator}
     * cascades to all their accounts.</li>
     * <li><b>{@code orphanRemoval = true}</b>: removing an account from this list
     * deletes
     * it from the database.</li>
     * <li><b>LAZY fetch with {@code @BatchSize(100)}</b>: accounts are almost
     * always needed when evaluating a creator against campaign requirements, but
     * plain EAGER fetch loads them with a separate query per creator during bulk
     * matching. Batch fetching loads accounts for up to 100 creators in one query
     * instead, avoiding N+1 without forcing eager loading on every access path.</li>
     * <li><b>{@link List} over {@link java.util.Set}</b>: JPA {@code Set}
     * collections
     * require correct {@code equals}/{@code hashCode} on entity instances, which is
     * error-prone with Hibernate proxies and lazy-loaded associations. Using
     * {@code List} is consistent with the project-wide decision to avoid
     * {@code @Data} for the same reason.</li>
     * </ul>
     */
    @OneToMany(mappedBy = "creator", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @BatchSize(size = 100)
    @Builder.Default
    private List<SocialMediaAccount> socialMediaAccounts = new ArrayList<>();

    /**
     * The creator's consolidated emotional profile derived from content analysis
     * across
     * all their platforms.
     *
     * <p>
     * Compared against a campaign's {@code targetEmotionalProfile} during vibe
     * matching
     * to produce a match score. {@code CascadeType.ALL} ensures the profile is
     * persisted
     * and deleted alongside the creator.
     * </p>
     *
     * <p>
     * This field is nullable. Unlike a campaign's emotional profile (which is
     * mandatory
     * at creation time), a creator's profile is built asynchronously by the AI
     * analysis
     * pipeline after the creator registers. A creator can exist in the system
     * without an
     * emotional profile until that pipeline completes.
     * </p>
     */
    @OneToOne(cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    @JoinColumn(name = "emotional_profile_id")
    private EmotionalProfile emotionalProfile;

    /** Read-only pre-cutover result; never used for matching or current aggregation. */
    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.JSON)
    @Column(name = "previous_emotion_profile")
    private java.util.Map<String, Double> previousEmotionProfile;

    @Column(name = "previous_analysed_content_count", nullable = false)
    private int previousAnalysedContentCount;

    /**
     * Number of analysed content items already folded into {@link #emotionalProfile}.
     */
    @Column(name = "uploaded_content_count", nullable = false)
    private int analysedContentCount;

    /**
     * Timestamp when this creator was added to the system.
     */
    private Instant createdAt;

    /**
     * Timestamp when this creator's profile was last updated.
     */
    private Instant updatedAt;

    /**
     * Returns {@code true} if this creator holds a verification badge on at least
     * one
     * social media platform.
     *
     * <p>
     * Called by {@code Campaign.creatorMeetsRequirements()} at Stage 2 when the
     * campaign has {@code verificationBadgeRequired = true}. The check is
     * platform-agnostic:
     * verification on any single account (Instagram blue checkmark, TikTok verified
     * badge,
     * or YouTube verified channel checkmark) satisfies the requirement. Returns
     * {@code false}
     * if {@link #socialMediaAccounts} is {@code null} or empty.
     * </p>
     *
     * @return {@code true} if at least one account has a verification badge,
     *         {@code false} otherwise
     */
    public boolean isVerifiedOnAnyPlatform() {
        if (socialMediaAccounts == null || socialMediaAccounts.isEmpty()) {
            return false;
        }
        return socialMediaAccounts.stream()
                .anyMatch(SocialMediaAccount::isVerified);
    }

    /**
     * Adds a social media account to this creator and establishes the bidirectional
     * relationship.
     *
     * <p>
     * The account is validated via {@link SocialMediaAccount#validateAccount()}
     * before
     * being added, ensuring no account with invalid metrics (e.g., negative
     * follower count
     * or out-of-range engagement rate) enters the system. Invalid data would cause
     * {@code PlatformRequirement.meetsRequirement()} to produce incorrect results.
     * </p>
     *
     * <p>
     * Because {@link #socialMediaAccounts} is mapped with {@code CascadeType.ALL},
     * the
     * new account will be persisted automatically the next time this creator is
     * saved.
     * </p>
     *
     * @param account the account to add; must not be {@code null}
     * @throws IllegalArgumentException if the account fails validation
     */
    public void addSocialMediaAccount(SocialMediaAccount account) {
        account.validateAccount();
        socialMediaAccounts.add(account);
        account.setCreator(this);
    }

    /**
     * Removes a social media account from this creator and clears the bidirectional
     * relationship.
     *
     * <p>
     * Because {@link #socialMediaAccounts} is mapped with
     * {@code orphanRemoval = true},
     * the removed account will be deleted from the database the next time this
     * creator
     * is saved.
     * </p>
     *
     * @param account the account to remove
     */
    public void removeSocialMediaAccount(SocialMediaAccount account) {
        socialMediaAccounts.remove(account);
        account.setCreator(null);
    }
}
