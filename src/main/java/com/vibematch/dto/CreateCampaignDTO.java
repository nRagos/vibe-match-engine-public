package com.vibematch.dto;

import java.util.ArrayList;
import java.util.List;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Inbound request body for {@code POST /api/v1/campaigns}.
 * <p>
 * Field names match the outbound frontend {@code CreateCampaignDTO}
 * ({@code react/com/vibematch/src/dto/CreateCampaignDTO.js}) exactly so the
 * JSON payload binds without translation.
 * </p>
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CreateCampaignDTO {

    @jakarta.validation.Valid
    private CampaignSuggestion campaignSuggestion;

    @NotBlank
    @jakarta.validation.constraints.Size(max = 255)
    private String campaignName;

    @NotBlank
    @jakarta.validation.constraints.Size(max = 255)
    private String brand;

    private String description;

    private String launchDate;

    // Budget removed from the campaign builder — see CampaignService for details.
    // private BigDecimal budget;

    private String region;

    @Builder.Default
    @jakarta.validation.Valid
    private List<PlatformFollowerRangeDTO> platformRequirements = new ArrayList<>();

    @Builder.Default
    private List<String> keywords = new ArrayList<>();

    /**
     * Minimum vibe-match score a creator must reach to be shortlisted, as a whole
     * percent. Null means the builder did not supply one and the service default
     * (70%) applies.
     */
    @Min(0)
    @Max(100)
    private Integer vibeThreshold;

    @jakarta.validation.Valid
    @jakarta.validation.constraints.NotNull
    private EmotionalProfileDTO emotionalProfile;
}
