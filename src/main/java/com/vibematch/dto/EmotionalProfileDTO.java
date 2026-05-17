package com.vibematch.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Transport object for the twelve-emotion "vibe" profile exchanged with the React UI.
 * <p>
 * Field names mirror the keys produced by the frontend {@code CreateCampaignDTO}
 * ({@code react/com/vibematch/src/dto/CreateCampaignDTO.js}) so Jackson can bind
 * the request body directly without a custom deserializer.
 * </p>
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EmotionalProfileDTO {

    private double excitement;
    private double serenity;
    private double empowerment;
    private double playfulness;
    private double warmth;
    private double joy;
    private double anger;
    private double sadness;
    private double intensity;
    private double edginess;
    private double inspiration;
    private double seriousness;
}
