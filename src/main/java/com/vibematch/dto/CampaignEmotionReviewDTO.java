package com.vibematch.dto;

import jakarta.validation.Valid;
import lombok.Getter;
import lombok.Setter;

/** Preserves the existing flat eight-emotion PATCH body while accepting suggestion metadata. */
@Getter @Setter
public class CampaignEmotionReviewDTO extends EmotionalProfileDTO {
    @Valid
    private CampaignSuggestion campaignSuggestion;
}
