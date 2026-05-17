package com.vibematch.model;

import jakarta.persistence.CascadeType;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;

import com.vibematch.model.enums.CampaignStatus;

/**
 * The aggregate root representing a brand's marketing campaign for creator discovery 
 * and partnership.
 * <p>
 * A Campaign brings together strategic intent, quantitative filtering criteria 
 * (CreatorRequirements, TargetAudience), qualitative emotional matching targets 
 * (EmotionalProfile), and financial constraints (Budget). It manages the campaign's 
 * lifecycle from initial submission through to archiving, with state transitions 
 * managed by dedicated methods on this class.
 * </p>
 *
 * @author Karabo Motsileng
 * @version 1.0
 * @since 2026-05-06
 */
@Entity
@Table(name = "campaigns")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Campaign {

    /**
     * The unique identifier for this campaign.
     */
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    /**
     * The campaign name (e.g., "Summer 2026 Youth Campaign").
     */
    @Column(nullable = false)
    private String name;

    /**
     * Freetext backstory and challenge statement for the campaign.
     */
    @Column(length = 2000)
    private String description;

    /**
     * The current lifecycle state of the campaign.
     * Campaigns start at PENDING_APPROVAL.
     */
    @Column(nullable = false)
    @Enumerated(EnumType.STRING)
    private CampaignStatus status;

    /**
     * When the campaign was created.
     */
    private Instant createdAt;

    /**
     * When the campaign was last modified.
     */
    private Instant updatedAt;

    /**
     * When the campaign was approved by the Partnership Manager.
     */
    private Instant approvedAt;

    /**
     * The identifier of the Brand Manager who created the campaign.
     */
    private String createdBy;

    /**
     * The identifier of the Partnership Manager who approved the campaign.
     */
    private String approvedBy;

    /**
     * The campaign's business goal in the form "To [verb] [outcome]".
     */
    @Column(nullable = false)
    private String objective;

    /**
     * The key brand promise or emotional hook for this campaign.
     */
    @Column(nullable = false)
    private String proposition;

    /**
     * The Brand aggregate root that owns this campaign.
     */
    @ManyToOne(optional = false)
    @JoinColumn(name = "brand_id", nullable = false)
    private Brand brand;

    /**
     * The emotional profile defining the campaign's target "vibe".
     * This is a cascade delete relationship: deleting a campaign deletes its emotional profile.
     */
    @OneToOne(cascade = CascadeType.ALL, optional = false, fetch = FetchType.EAGER)
    @JoinColumn(name = "emotional_profile_id", nullable = false)
    private EmotionalProfile targetEmotionalProfile;

    /**
     * The minimum vibe match score (0.0 to 1.0) a creator must achieve to be shortlisted
     * (e.g., 0.7 for 70% alignment).
     */
    @Column(nullable = false)
    private BigDecimal vibeMatchThreshold;

    /**
     * The quantitative filtering criteria defining minimum creator metrics.
     */
    @Embedded
    private CreatorRequirements creatorRequirements;

    /**
     * Keywords used alongside CreatorRequirements for keyword-based pre-filtering.
     */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "campaign_keywords")
    @Column(name = "keyword")
    private Set<String> keywords;

    /**
     * The demographic profile of the intended audience.
     */
    @Embedded
    private TargetAudience targetAudience;

    /**
     * The financial allocation for this campaign.
     */
    @Embedded
    private Budget budget;

    /**
     * The campaign launch date.
     */
    private LocalDate startDate;

    /**
     * The campaign end date.
     */
    private LocalDate endDate;

    /**
     * Transitions the campaign from PENDING_APPROVAL to APPROVED state.
     * <p>
     * This method is called by the Partnership Manager after validating the brief.
     * Sets the approvedBy and approvedAt fields to record the approval.
     * </p>
     *
     * @param approverIdentifier the identifier of the Partnership Manager approving the campaign
     * @throws IllegalStateException if the campaign is not in PENDING_APPROVAL state
     */
    public void approve(String approverIdentifier) {
        if (status != CampaignStatus.PENDING_APPROVAL) {
            throw new IllegalStateException(
                    "Campaign can only be approved from PENDING_APPROVAL state. Current state: " + status
            );
        }
        this.status = CampaignStatus.APPROVED;
        this.approvedBy = approverIdentifier;
        this.approvedAt = Instant.now();
        this.updatedAt = Instant.now();
    }

    /**
     * Transitions the campaign from APPROVED to MATCHING state.
     * <p>
     * This method is called by the matching engine when it begins processing creators.
     * </p>
     *
     * @throws IllegalStateException if the campaign is not in APPROVED state
     */
    public void markAsMatching() {
        if (status != CampaignStatus.APPROVED) {
            throw new IllegalStateException(
                    "Campaign can only transition to MATCHING from APPROVED state. Current state: " + status
            );
        }
        this.status = CampaignStatus.MATCHING;
        this.updatedAt = Instant.now();
    }

    /**
     * Transitions the campaign from REVIEWING to FINALISED state.
     * <p>
     * This method is called by the Partnership Manager after selecting and recommending creators.
     * </p>
     *
     * @throws IllegalStateException if the campaign is not in REVIEWING state
     */
    public void finalise() {
        if (status != CampaignStatus.REVIEWING) {
            throw new IllegalStateException(
                    "Campaign can only be finalised from REVIEWING state. Current state: " + status
            );
        }
        this.status = CampaignStatus.FINALISED;
        this.updatedAt = Instant.now();
    }

    /**
     * Determines whether this campaign is ready for the matching engine to begin processing.
     * <p>
     * A campaign is ready for matching if its status is APPROVED.
     * </p>
     *
     * @return true if the campaign is in APPROVED state, false otherwise
     */
    public boolean isReadyForMatching() {
        return status == CampaignStatus.APPROVED;
    }
}
