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

import java.util.Set;

/**
 * A value object representing the demographic profile of the audience the campaign 
 * is designed to reach.
 * <p>
 * TargetAudience captures the age range, gender composition, geographic locations, 
 * and interests of the intended audience for a campaign. This object is embedded 
 * directly within the Campaign entity and does not have its own table.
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
public class TargetAudience {

    /**
     * The minimum age of the target audience.
     */
    @Column(nullable = false)
    private Integer minAge;

    /**
     * The maximum age of the target audience.
     */
    @Column(nullable = false)
    private Integer maxAge;

    /**
     * A text description or representation of the gender composition of the target audience
     * (e.g., "50% Male, 50% Female" or "Predominantly Female").
     */
    @Column(length = 500)
    private String genderDistribution;

    /**
     * The geographic regions or countries the campaign is targeting.
     */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "campaign_target_locations")
    @Column(name = "location")
    private Set<String> locations;

    /**
     * The primary interests or passions of the target audience.
     */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "campaign_target_interests")
    @Column(name = "interest")
    private Set<String> interests;

    /**
     * Evaluates whether a given Creator's audience aligns with this TargetAudience.
     * <p>
     * Returns true if ALL of the following conditions are met:
     * - The creator's audience age range overlaps with this target's minAge and maxAge
     * - The creator's audience is located in at least one of the required locations
     * - The creator's audience interests overlap with this target's interests
     * </p>
     * <p>
     * This method is used during creator discovery to filter candidates before vibe 
     * matching begins, ensuring that the creator's existing audience is compatible 
     * with the brand's intended reach.
     * </p>
     *
     * @param creator the Creator whose audience should be evaluated
     * @return true if the creator's audience aligns with all target criteria, false otherwise
     */
    public boolean matchesAudience(Creator creator) {
        if (creator == null) {
            return false;
        }

        // Check age range overlap
        Integer creatorMinAge = creator.getAudienceMinAge();
        Integer creatorMaxAge = creator.getAudienceMaxAge();
        if (creatorMinAge == null || creatorMaxAge == null) {
            return false;
        }
        boolean ageOverlap = creatorMaxAge >= minAge && creatorMinAge <= maxAge;
        if (!ageOverlap) {
            return false;
        }

        // Check location overlap
        boolean hasLocation = creator.getAudienceLocations().stream()
                .anyMatch(locations::contains);
        if (!hasLocation) {
            return false;
        }

        // Check interest overlap
        boolean hasInterest = creator.getAudienceInterests().stream()
                .anyMatch(interests::contains);
        if (!hasInterest) {
            return false;
        }

        return true;
    }
}
