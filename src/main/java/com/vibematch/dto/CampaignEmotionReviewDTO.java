package com.vibematch.dto;

import jakarta.validation.Valid;
import lombok.Getter;
import lombok.Setter;

/**
 * Accepts saved campaign emotion edits and an optional replacement suggestion.
 * <p>
 * The eight emotion fields remain flat for compatibility with the review endpoint.
 * Omitting suggestion metadata preserves the accepted rationale; changing strengths
 * alone does not replace the original suggested values or their reasons.
 * </p>
 *
 * @author Gabriel Chetty
 */
@Getter @Setter
public class CampaignEmotionReviewDTO extends EmotionalProfileDTO {
    @Valid
    private CampaignSuggestion campaignSuggestion;
}
