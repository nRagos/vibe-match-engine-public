package com.vibematch.model;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

import com.vibematch.model.enums.CampaignStatus;

/**
 * The aggregate root representing a company or label on the VibeMatch platform.
 * <p>
 * A Brand owns one or more Campaigns and manages the marketing initiatives it runs
 * through the VibeMatch creator matching system. Active campaigns are defined as any
 * campaign not in the ARCHIVED state.
 * </p>
 *
 * @author Karabo Motsileng
 * @version 1.0
 * @since 2026-05-05
 */
@Entity
@Table(name = "brands")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Brand {

    /**
     * The unique identifier for this brand.
     */
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    /**
     * The brand's trading name (e.g., "Red Bull").
     */
    @Column(nullable = false)
    private String name;

    /**
     * The sector the brand operates in (e.g., "Energy Drinks").
     */
    @Column(nullable = false)
    private String industry;

    /**
     * A short freetext overview of the brand.
     */
    private String description;

    /**
     * The campaigns belonging to this brand.
     */
    @OneToMany(mappedBy = "brand", cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    private List<Campaign> campaigns;

    /**
     * Returns a list of all campaigns belonging to this brand that are not archived.
     * <p>
     * An active campaign is any campaign whose status is not ARCHIVED, regardless
     * of what stage it is currently at.
     * </p>
     *
     * @return a List of active campaigns
     */
    public List<Campaign> getActiveCampaigns() {
        return campaigns.stream()
                .filter(campaign -> campaign.getStatus() != CampaignStatus.ARCHIVED)
                .collect(Collectors.toList());
    }

    /**
     * Checks whether this brand has at least one active campaign.
     * <p>
     * Returns true if the campaigns list contains at least one campaign whose
     * status is not ARCHIVED, and false otherwise.
     * </p>
     *
     * @return true if there is at least one active campaign, false otherwise
     */
    public boolean hasActiveCampaigns() {
        return campaigns.stream()
                .anyMatch(campaign -> campaign.getStatus() != CampaignStatus.ARCHIVED);
    }
}
