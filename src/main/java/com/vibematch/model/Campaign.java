package com.vibematch.model;

import jakarta.persistence.CascadeType;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.Fetch;
import org.hibernate.annotations.FetchMode;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import com.vibematch.model.enums.CampaignStatus;
import com.vibematch.model.enums.Platform;

/**
 * The aggregate root representing a brand's marketing campaign for creator discovery 
 * and partnership.
 * <p>
 * A Campaign brings together strategic intent, quantitative filtering criteria
 * (PlatformRequirement), qualitative emotional matching targets
 * (EmotionalProfile). It manages the campaign's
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
     * Campaigns created through the current builder start at APPROVED.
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
     * Geographic target region supplied by the campaign builder.
     */
    private String region;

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
    @OneToOne(cascade = CascadeType.ALL, optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "emotional_profile_id", nullable = false)
    private EmotionalProfile targetEmotionalProfile;

    /**
     * Original 12-axis campaign vibe values submitted by the UI.
     *
     * <p>
     * Matching uses {@link #targetEmotionalProfile}, which stores the Plutchik
     * projection. These fields preserve the exact Brand Manager slider inputs for
     * campaign display, avoiding a lossy Plutchik-to-campaign round-trip.
     * </p>
     */
    private Double targetExcitement;
    private Double targetSerenity;
    private Double targetEmpowerment;
    private Double targetPlayfulness;
    private Double targetWarmth;
    private Double targetJoy;
    private Double targetAnger;
    private Double targetSadness;
    private Double targetIntensity;
    private Double targetEdginess;
    private Double targetInspiration;
    private Double targetSeriousness;

    /**
     * The minimum vibe match score (0.0 to 1.0) a creator must achieve to be shortlisted
     * (e.g., 0.7 for 70% alignment).
     */
    @Column(nullable = false)
    private BigDecimal vibeMatchThreshold;

    /**
     * Content categories the creator must specialize in (campaign-wide, platform-agnostic).
     * 
     * Business Rule: Creator must have AT LEAST ONE category overlap with this list.
     * 
     * Examples: ["student", "residence life", "uct", "fashion", "lifestyle", "tech"]
     * 
     * Platform-Agnostic: If a creator does "fashion" content, it doesn't matter whether 
     * it's on TikTok, Instagram, or YouTube. The category is campaign-wide.
     * 
     * Why List instead of Set: Order may matter for UI display (e.g., primary category first).
     * However, for matching logic, order is ignored - we only check for ANY overlap.
     */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(
        name = "campaign_content_categories",
        joinColumns = @JoinColumn(name = "campaign_id")
    )
    @Column(name = "category")
    // subselect - loads every campaign's categories in one query instead of one per campaign
    @Fetch(FetchMode.SUBSELECT)
    private List<String> contentCategories;

    /**
     * Whether creator must have a verification badge (campaign-wide requirement).
     * 
     * Business Rule: If true, creator must be verified on AT LEAST ONE of their platforms.
     * We don't require verification on a specific platform - any platform verification counts.
     * 
     * Platform Examples:
     * - Instagram: Blue checkmark
     * - TikTok: Verified badge
     * - YouTube: Verified channel checkmark
     * 
     * Why campaign-wide: Verification status is about creator authenticity/credibility,
     * not about specific platform requirements.
     */
    @Column(nullable = false)
    private boolean verificationBadgeRequired;

    /**
     * Per-platform requirements (follower thresholds, engagement rates, required flags).
     * 
     * Business Logic - Mixed AND/OR:
     * - All platforms with required=true must be met (AND logic)
     * - If any platforms have required=false, at least ONE must be met (OR logic)
     * 
     * Example Mixed AND/OR Scenario:
     * Campaign requires:
     * - TikTok (required=true, minFollowers=10k, minEngagement=0.05)
     * - Instagram (required=false, minFollowers=50k, minEngagement=0.03)  
     * - YouTube (required=false, minFollowers=100k, minEngagement=0.02)
     * 
     * Result: Creator must have TikTok AND (Instagram OR YouTube)
     * 
     * Validation Enforced:
     * - At least one platform requirement must exist (enforced in constructor)
     * - No duplicate platforms allowed (enforced in validatePlatformRequirements)
     * - Each requirement must be individually valid (enforced via PlatformRequirement.validateRequirements)
     * 
     * JPA Cascade Behavior:
     * - CascadeType.ALL: When campaign is saved/updated/deleted, platformRequirements follow
     * - orphanRemoval = true: Removing a requirement from the list deletes it from database
     * 
     * Fetch Strategy:
     * - EAGER: Platform requirements are small (typically 2-4 per campaign) and almost 
     *   always needed when evaluating creators, so eager loading avoids N+1 queries
     * 
     * Bidirectional Relationship:
     * - mappedBy = "campaign": PlatformRequirement entity has a @ManyToOne campaign field
     * - This establishes the inverse side of the relationship
     */
    @OneToMany(
        mappedBy = "campaign",
        cascade = CascadeType.ALL,
        orphanRemoval = true,
        fetch = FetchType.EAGER
    )
    // subselect - see contentCategories above for why
    @Fetch(FetchMode.SUBSELECT)
    private List<PlatformRequirement> platformRequirements;

    /**
     * Keywords used alongside platform requirements for keyword-based pre-filtering.
     */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "campaign_keywords")
    @Column(name = "keyword")
    // subselect - see contentCategories above for why
    @Fetch(FetchMode.SUBSELECT)
    private Set<String> keywords;

    /**
     * The campaign launch date.
     */
    private LocalDate startDate;

    /**
     * The campaign end date.
     */
    private LocalDate endDate;

    /**
     * Validates that the platform requirements list is internally consistent.
     * 
     * This method is called during object construction to enforce invariants before
     * the campaign is persisted to the database. It ensures that platform requirements
     * are well-formed and don't contain logical inconsistencies.
     * 
     * Business Rules Enforced:
     * 1. At least one platform requirement must exist (can't have empty list)
     *    - Rationale: Every campaign must specify at least one target platform
     * 
     * 2. No duplicate platforms (can't have two TikTok requirements)
     *    - Rationale: Each platform can only appear once - having multiple requirements
     *      for the same platform would create ambiguity about which thresholds to apply
     * 
     * 3. Each individual requirement must be valid
     *    - Delegates to PlatformRequirement.validateRequirements() to check:
     *      * Platform is not null
     *      * Follower count is non-negative
     *      * Engagement rate is between 0.0 and 1.0
     * 
     * Why validate in a separate method instead of constructor body:
     * - Keeps constructor clean and focused on field assignment
     * - Makes validation logic testable in isolation
     * - Can be called from multiple construction paths (constructor, builder, setters)
     * 
     * Error Handling:
     * - Throws IllegalArgumentException with descriptive message on first violation found
     * - Fail-fast approach prevents invalid campaigns from being created
     * 
     * @param requirements The list of platform requirements to validate
     * @throws IllegalArgumentException if any validation rule is violated
     */
    private void validatePlatformRequirements(List<PlatformRequirement> requirements) {
        // Rule 1: At least one requirement must exist
        if (requirements == null || requirements.isEmpty()) {
            throw new IllegalArgumentException(
                "Campaign must have at least one platform requirement. " +
                "Use PlatformRequirement to specify minimum follower/engagement thresholds per platform."
            );
        }
        
        // Rule 2: No duplicate platforms
        // Why HashSet: Attempting to add duplicate returns false, which we detect
        Set<Platform> seenPlatforms = new HashSet<>();
        for (PlatformRequirement req : requirements) {
            Platform platform = req.getPlatform();
            if (!seenPlatforms.add(platform)) {
                throw new IllegalArgumentException(
                    "Duplicate platform requirement found: " + platform + ". " +
                    "Each platform can only appear once in the requirements list. " +
                    "If you need different thresholds, modify the existing requirement."
                );
            }
        }
        
        // Rule 3: Each requirement must be individually valid
        // This catches issues like negative follower counts or engagement rates > 1.0
        for (PlatformRequirement req : requirements) {
            try {
                req.validateRequirements();
            } catch (IllegalArgumentException e) {
                // Re-throw with additional context about which requirement failed
                throw new IllegalArgumentException(
                    "Invalid platform requirement for " + req.getPlatform() + ": " + e.getMessage(),
                    e
                );
            }
        }
    }

    /**
     * Validates that this Campaign's platform requirements are consistent.
     * 
     * This is a public wrapper around the private validatePlatformRequirements method.
     * Call this after modifying platformRequirements via setters to ensure the campaign
     * remains in a valid state.
     * 
     * Use Case: When using setters instead of builder/constructor, validation happens
     * lazily. Call this method before persisting to catch issues early.
     * 
     * @throws IllegalArgumentException if platform requirements are invalid
     */
    public void validateRequirements() {
        validatePlatformRequirements(this.platformRequirements);
    }

    /**
     * Evaluates whether a creator meets ALL requirements for this campaign.
     * 
     * This is the primary filtering method used during creator discovery. It applies
     * a three-stage evaluation process:
     * 
     * Stage 1: Campaign-wide content category check
     * - Creator must have AT LEAST ONE category overlap with campaign's contentCategories
     * - Fail-fast: If no overlap, return false immediately
     * 
     * Stage 2: Campaign-wide verification badge check
     * - If verificationBadgeRequired=true, creator must be verified on at least one platform
     * - Fail-fast: If required but not verified, return false
     * 
     * Stage 3: Platform-specific requirements (AND/OR logic)
     * - AND logic: ALL platforms with required=true must be met
     * - OR logic: If ANY platforms have required=false, at least ONE must be met
     * 
     * Example AND/OR Evaluation:
     * Campaign has:
     * - TikTok (required=true, 10k followers)
     * - Instagram (required=false, 50k followers)
     * - YouTube (required=false, 100k followers)
     * 
     * Creator A: Has TikTok(15k) + Instagram(60k) → PASS (meets TikTok AND Instagram)
     * Creator B: Has TikTok(15k) + YouTube(120k) → PASS (meets TikTok AND YouTube)
     * Creator C: Has TikTok(5k) + Instagram(60k) → FAIL (doesn't meet required TikTok threshold)
     * Creator D: Has TikTok(15k) only → FAIL (missing optional platforms - needs at least one)
     * 
     * Performance Considerations:
     * - Fail-fast approach: Returns false at first failure, avoiding unnecessary checks
     * - Category check first: Typically cheapest operation (Set intersection)
     * - Platform checks last: Most expensive (requires iterating SocialMediaAccounts)
     * 
     * Null Safety:
     * - Returns false if creator is null (defensive programming)
     * - Assumes creator fields (categories, languages, accounts) are non-null (enforced by Creator entity)
     * 
     * @param creator The creator to evaluate against this campaign's requirements
     * @return true if creator meets ALL requirements (categories, verification, platforms), false otherwise
     */
    public boolean creatorMeetsRequirements(Creator creator) {
        if (creator == null) {
            return false;
        }
        
        // Stage 1: Check content categories (campaign-wide)
        // Creator must have at least one category in common with campaign
        boolean hasCategoryMatch = creator.getContentCategories().stream()
            .anyMatch(this.contentCategories::contains);
        
        if (!hasCategoryMatch) {
            return false;  // Fail fast - no category overlap
        }
        
        // Stage 2: Check verification badge (campaign-wide)
        // If campaign requires verification, creator must be verified on at least one platform
        if (this.verificationBadgeRequired && !creator.isVerifiedOnAnyPlatform()) {
            return false;  // Fail fast - verification required but not present
        }
        
        // Stage 3: Check platform-specific requirements (AND/OR logic)
        
        // AND logic: ALL required platforms must be met
        boolean meetsAllRequiredPlatforms = platformRequirements.stream()
            .filter(PlatformRequirement::isRequired)
            .allMatch(req -> req.meetsRequirement(creator));
        
        if (!meetsAllRequiredPlatforms) {
            return false;  // Fail fast - at least one required platform not met
        }
        
        // OR logic: If there are optional platforms, at least ONE must be met
        List<PlatformRequirement> optionalPlatforms = platformRequirements.stream()
            .filter(req -> !req.isRequired())
            .toList();
        
        if (!optionalPlatforms.isEmpty()) {
            // Has optional platforms - must meet at least one
            boolean meetsAtLeastOneOptional = optionalPlatforms.stream()
                .anyMatch(req -> req.meetsRequirement(creator));
            
            if (!meetsAtLeastOneOptional) {
                return false;  // Has optional platforms but meets none
            }
        }
        
        // Passed all checks: categories, verification, required platforms, and optional platforms
        return true;
    }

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
     * Transitions the campaign from MATCHING to REVIEWING once scoring is complete.
     *
     * @throws IllegalStateException if the campaign is not in MATCHING state
     */
    public void markAsReviewing() {
        if (status != CampaignStatus.MATCHING) {
            throw new IllegalStateException(
                    "Campaign can only transition to REVIEWING from MATCHING state. Current state: " + status
            );
        }
        this.status = CampaignStatus.REVIEWING;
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
