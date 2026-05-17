package com.vibematch.dto;

import java.util.ArrayList;
import java.util.List;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PositiveOrZero;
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

    @NotBlank
    private String campaignName;

    @NotBlank
    private String brand;

    private String description;

    private String launchDate;

    // Budget removed from the campaign builder — see CampaignService for details.
    // private BigDecimal budget;

    private String region;

    @Builder.Default
    private List<String> platforms = new ArrayList<>();

    @PositiveOrZero
    private long followerMin;

    @PositiveOrZero
    private long followerMax;

    private EmotionalProfileDTO emotionalProfile;
}
