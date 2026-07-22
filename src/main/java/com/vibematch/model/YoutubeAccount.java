package com.vibematch.model;

import com.vibematch.model.enums.Platform;
import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;
import jakarta.persistence.Column;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.ColumnDefault;

import java.math.BigDecimal;

/**
 * JPA entity representing a creator's YouTube account.
 *
 * <p>Extends {@link SocialMediaAccount} with no additional attributes in this iteration.
 * All fields needed for campaign matching ({@code followerCount}, {@code engagementRate},
 * {@code verified}) are inherited from the parent class.</p>
 *
 * <p>YouTube differs from Instagram and TikTok in audience terminology: YouTube uses
 * "subscribers" rather than "followers". This difference is surfaced by
 * {@link #getFollowerTerm()} for UI display, but the count itself is stored in the
 * parent's {@code followerCount} field so that
 * {@code PlatformRequirement.meetsRequirement()} can compare against
 * {@code minFollowersOrSubscribers} uniformly across all platforms.</p>
 *
 * <p>If YouTube-specific metrics become relevant to matching in future iterations
 * (e.g., total channel views, uploads per month, average video length), they can be
 * added here without modifying {@link SocialMediaAccount} or any other subclass, in
 * line with the Open/Closed Principle.</p>
 *
 * @author Karabo Motsileng
 * @version 1.0
 * @since 2026-05-12
 */
@Entity
@DiscriminatorValue("YOUTUBE")
@Getter
@Setter
@NoArgsConstructor
public class YoutubeAccount extends SocialMediaAccount {

    @Column(name = "youtube_channel_id", unique = true, length = 32)
    private String channelId;

    @Column(nullable = false)
    @ColumnDefault("false")
    private boolean subscriberCountHidden;

    @Column(nullable = false)
    @ColumnDefault("false")
    private boolean apiManaged;

    /**
     * Creates a YouTube account with the core metrics required for campaign matching.
     *
     * <p>Sets {@code platform} to {@link Platform#YOUTUBE} automatically so callers
     * do not need to supply it explicitly.</p>
     *
     * <p>The {@code followerCount} parameter represents YouTube subscribers. It is stored
     * in the parent's {@code followerCount} field so that
     * {@code PlatformRequirement.meetsRequirement()} can compare against
     * {@code minFollowersOrSubscribers} without platform-specific branching.</p>
     *
     * @param username        the creator's YouTube channel handle (e.g., "@karabo_creates")
     * @param followerCount   the number of YouTube subscribers (stored as followerCount
     *                        in the parent for uniform matching logic)
     * @param engagementRate  the engagement rate as a decimal between {@code 0.0} and
     *                        {@code 1.0} (e.g., {@code 0.05} for 5%)
     * @param verified        whether this channel holds a YouTube verified channel checkmark
     */
    public YoutubeAccount(String username, Long followerCount,
                          BigDecimal engagementRate, boolean verified) {
        setPlatform(Platform.YOUTUBE);
        setUsername(username);
        setFollowerCount(followerCount);
        setEngagementRate(engagementRate);
        setVerified(verified);
    }

    /**
     * Returns {@code "subscribers"}, the YouTube-specific audience terminology.
     *
     * <p>YouTube uses "subscribers" rather than "followers". This is the key behavioural
     * difference between {@code YoutubeAccount} and the other subclasses. The parent class
     * normalises the subscriber count into {@code followerCount} for matching logic, but
     * this method returns the correct terminology so the UI can render
     * "50,000 subscribers" rather than "50,000 followers".</p>
     *
     * @return {@code "subscribers"}
     */
    @Override
    public String getFollowerTerm() {
        return "subscribers";
    }
}
