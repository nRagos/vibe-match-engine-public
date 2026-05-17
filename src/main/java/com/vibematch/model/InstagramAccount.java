package com.vibematch.model;

import com.vibematch.model.enums.Platform;
import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

/**
 * JPA entity representing a creator's Instagram account.
 *
 * <p>Extends {@link SocialMediaAccount} with no additional attributes in this iteration.
 * All fields needed for campaign matching ({@code followerCount}, {@code engagementRate},
 * {@code verified}) are inherited from the parent class.</p>
 *
 * <p>Instagram uses "followers" terminology for its audience metric, which is returned
 * by {@link #getFollowerTerm()} for UI display purposes.</p>
 *
 * <p>If Instagram-specific metrics become relevant to matching in future iterations
 * (e.g., Reels performance, Story views), they can be added here without modifying
 * {@link SocialMediaAccount} or any other subclass, in line with the Open/Closed
 * Principle.</p>
 *
 * @author Karabo Motsileng
 * @version 1.0
 * @since 2026-05-12
 */
@Entity
@DiscriminatorValue("INSTAGRAM")
@Getter
@Setter
@NoArgsConstructor
public class InstagramAccount extends SocialMediaAccount {

    /**
     * Creates an Instagram account with the core metrics required for campaign matching.
     *
     * <p>Sets {@code platform} to {@link Platform#INSTAGRAM} automatically so callers
     * do not need to supply it explicitly.</p>
     *
     * @param username        the creator's Instagram handle (e.g., "@fashionista_za")
     * @param followerCount   the number of Instagram followers
     * @param engagementRate  the engagement rate as a decimal between {@code 0.0} and
     *                        {@code 1.0} (e.g., {@code 0.05} for 5%)
     * @param verified        whether this account holds an Instagram verification badge
     */
    public InstagramAccount(String username, Long followerCount,
                            BigDecimal engagementRate, boolean verified) {
        setPlatform(Platform.INSTAGRAM);
        setUsername(username);
        setFollowerCount(followerCount);
        setEngagementRate(engagementRate);
        setVerified(verified);
    }

    /**
     * Returns {@code "followers"}, the Instagram-specific audience terminology.
     *
     * @return {@code "followers"}
     */
    @Override
    public String getFollowerTerm() {
        return "followers";
    }
}
