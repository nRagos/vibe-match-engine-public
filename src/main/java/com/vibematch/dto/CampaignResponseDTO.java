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
 * ({@code react/com/vibematch/src/dto/CampaignResponseDTO.js}). The UI
 * recombines {@code followerMin}/{@code followerMax} into its slider range.
 * </p>
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CampaignResponseDTO {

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

    private long followerMin;
    private long followerMax;

    private EmotionalProfileDTO emotionalProfile;
}
