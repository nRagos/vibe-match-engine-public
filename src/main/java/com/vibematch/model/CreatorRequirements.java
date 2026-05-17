package com.vibematch.model;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embeddable;
import jakarta.persistence.FetchType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

/**
 * A value object representing the quantitative filtering criteria for creator discovery.
 * <p>
 * CreatorRequirements defines the minimum metrics and capabilities a creator must have
 * to be considered for vibe matching. It serves as the "quantitative gate" that filters
 * creators before matching begins. This object is embedded directly within the Campaign
 * entity and does not have its own table.
 * </p>
 *
 * @author Karabo Motsileng
 * @version 1.0
 * @since 2026-05-05
 */
@Embeddable
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CreatorRequirements {

    /**
     * The minimum number of followers required.
     */
    @Column(nullable = false)
    private Long minFollowerCount;

    /**
     * The minimum engagement rate as a decimal between 0.0 and 1.0 (e.g., 0.05 for 5%).
     */
    @Column(precision = 5, scale = 4, nullable = false)
    private BigDecimal minEngagementRate;

    /**
     * The social media platforms the creator must have a presence on (e.g., "INSTAGRAM", "TIKTOK").
     */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "campaign_required_platforms")
    @Column(name = "platform")
    private Set<String> requiredPlatforms;

    /**
     * The content categories the creator should specialise in (e.g., "FASHION", "TECH", "BEAUTY").
     */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "campaign_content_categories")
    @Column(name = "category")
    private Set<String> contentCategories;

    /**
     * The languages the creator's content must be available in (ISO 639-1 codes, e.g., "en", "es", "fr").
     */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "campaign_languages")
    @Column(name = "language")
    private Set<String> languages;

    /**
     * Validates that this CreatorRequirements object is internally consistent.
     * <p>
     * This method checks that all fields meet their constraints:
     * - minFollowerCount >= 0
     * - minEngagementRate is between 0.0 and 1.0 (inclusive)
     * - requiredPlatforms is not null and not empty
     * - contentCategories is not null and not empty
     * - languages is not null and not empty
     * </p>
     *
     * @throws IllegalArgumentException if any validation constraint is violated
     */
    public void validateRequirements() {
        if (minFollowerCount == null || minFollowerCount < 0) {
            throw new IllegalArgumentException("minFollowerCount must be greater than or equal to zero");
        }

        if (minEngagementRate == null ||
                minEngagementRate.compareTo(BigDecimal.ZERO) < 0 ||
                minEngagementRate.compareTo(BigDecimal.ONE) > 0) {
            throw new IllegalArgumentException("minEngagementRate must be between 0.0 and 1.0 (inclusive)");
        }

        if (requiredPlatforms == null || requiredPlatforms.isEmpty()) {
            throw new IllegalArgumentException("requiredPlatforms must not be null and must not be empty");
        }

        if (contentCategories == null || contentCategories.isEmpty()) {
            throw new IllegalArgumentException("contentCategories must not be null and must not be empty");
        }

        if (languages == null || languages.isEmpty()) {
            throw new IllegalArgumentException("languages must not be null and must not be empty");
        }
    }

    /**
     * Evaluates whether a given Creator meets these requirements.
     * <p>
     * Returns true if ALL of the following conditions are met:
     * - creator has at least one SocialMediaAccount on a platform in requiredPlatforms
     * - that account meets minFollowerCount and minEngagementRate
     * - creator's content categories overlap with contentCategories
     * - creator's content is available in at least one required language
     * </p>
     *
     * @param creator the Creator to evaluate against these requirements
     * @return true if the creator meets all requirements, false otherwise
     */
    public boolean meetsRequirements(Creator creator) {
        if (creator == null) {
            return false;
        }

        List<SocialMediaAccount> accounts = creator.getSocialMediaAccounts() == null
                ? List.of()
                : creator.getSocialMediaAccounts();

        boolean hasQualifiedPlatformAccount = accounts.stream()
                .anyMatch(account -> requiredPlatforms.contains(account.getPlatform())
                        && account.getFollowerCount() >= minFollowerCount
                        && account.getEngagementRate().compareTo(minEngagementRate) >= 0);
        if (!hasQualifiedPlatformAccount) {
            return false;
        }

        // Check content categories overlap
        boolean hasCategoryOverlap = creator.getContentCategories() != null
                && creator.getContentCategories().stream()
                .anyMatch(contentCategories::contains);
        if (!hasCategoryOverlap) {
            return false;
        }

        // Check language availability
        boolean hasLanguage = creator.getLanguages() != null
                && creator.getLanguages().stream()
                .anyMatch(languages::contains);
        if (!hasLanguage) {
            return false;
        }

        return true;
    }
}
