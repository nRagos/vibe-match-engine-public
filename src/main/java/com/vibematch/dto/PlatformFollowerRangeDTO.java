package com.vibematch.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * One platform's follower range from the campaign builder.
 * Field names match the frontend CreateCampaignDTO.js platformRequirements entries.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PlatformFollowerRangeDTO {

    @NotBlank
    private String platform;

    @PositiveOrZero
    private long followerMin;

    @PositiveOrZero
    private long followerMax;

    @com.fasterxml.jackson.annotation.JsonIgnore
    @jakarta.validation.constraints.AssertTrue(message = "Maximum followers must be at least the minimum")
    public boolean isValidRange() {
        return followerMax >= followerMin;
    }
}
