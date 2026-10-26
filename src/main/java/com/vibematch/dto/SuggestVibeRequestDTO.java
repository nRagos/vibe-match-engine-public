package com.vibematch.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Inbound request body for {@code POST /api/v1/campaigns/suggest-vibe}.
 * <p>
 * Carries the plain-language campaign brief typed on "Dial in the feeling",
 * which
 * Gemini reads to propose starting positions for the eight emotion controls.
 * </p>
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SuggestVibeRequestDTO {

    @NotBlank
    @Size(max = 1000)
    private String description;
}