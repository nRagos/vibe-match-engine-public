package com.vibematch.model;

import com.vibematch.model.enums.Platform;
import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

/**
 * JPA entity representing a creator's TikTok account.
 *
 * <p>Extends {@link SocialMediaAccount} with no additional attributes in this iteration.
 * All fields needed for campaign matching ({@code followerCount}, {@code engagementRate},
 * {@code verified}) are inherited from the parent class.</p>
 *
 * <p>TikTok uses "followers" terminology for its audience metric, which is returned
 * by {@link #getFollowerTerm()} for UI display purposes.</p>
 *
 * <p>If TikTok-specific metrics become relevant to matching in future iterations
 * (e.g., average views per video, duet/stitch rates), they can be added here without
 * modifying {@link SocialMediaAccount} or any other subclass, in line with the
 * Open/Closed Principle.</p>
 *
 * @author Karabo Motsileng
 * @version 1.0
 * @since 2026-05-12
 */
@Entity
@DiscriminatorValue("TIKTOK")
@Getter
@Setter
@NoArgsConstructor
public class TiktokAccount extends SocialMediaAccount {

    /**
     * Creates a TikTok account with the core metrics required for campaign matching.
     *
     * <p>Sets {@code platform} to {@link Platform#TIKTOK} automatically so callers
     * do not need to supply it explicitly.</p>
     *
     * @param username        the creator's TikTok handle (e.g., "@karabo_creates")
     * @param followerCount   the number of TikTok followers
     * @param engagementRate  the engagement rate as a decimal between {@code 0.0} and
     *                        {@code 1.0} (e.g., {@code 0.05} for 5%)
     * @param verified        whether this account holds a TikTok verified badge
     */
    public TiktokAccount(String username, Long followerCount,
                         BigDecimal engagementRate, boolean verified) {
        setPlatform(Platform.TIKTOK);
        setUsername(username);
        setFollowerCount(followerCount);
        setEngagementRate(engagementRate);
        setVerified(verified);
    }

    /**
     * Returns {@code "followers"}, the TikTok-specific audience terminology.
     *
     * @return {@code "followers"}
     */
    @Override
    public String getFollowerTerm() {
        return "followers";
    }
}
