package com.vibematch.dto;

import java.util.ArrayList;
import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Outbound response body for {@code GET /api/v1/campaigns} and the
 * {@code POST /api/v1/campaigns} result.
 * <p>
 * Field names match the frontend {@code CampaignResponseDTO}
 * ({@code react/com/vibematch/src/dto/CampaignResponseDTO.js}). {@code platformRequirements}
 * carries each platform's own follower range independently, mirroring the shape the
 * campaign builder sends on create ({@code PlatformFollowerRangeDTO}).
 * </p>
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CampaignResponseDTO {

    private CampaignSuggestion campaignSuggestion;

    private String id;
    private String campaignName;
    private String brand;
    private String description;
    private String launchDate;
    // Budget removed from the campaign builder — see CampaignService for details.
    // private BigDecimal budget;
    private String region;

    @Builder.Default
    private List<String> platforms = new ArrayList<>();

    @Builder.Default
    private String status = "DRAFT";

    private int creatorCount;

    @Builder.Default
    private List<PlatformFollowerRangeDTO> platformRequirements = new ArrayList<>();

    /** Words and phrases checked against saved creator categories and video metadata. */
    @Builder.Default
    private List<String> keywords = new ArrayList<>();

    /** Minimum vibe-match score a creator must reach to be shortlisted, as a whole percent. */
    private int vibeThreshold;

    private boolean emotionReviewRequired;

    private EmotionalProfileDTO emotionalProfile;
}
