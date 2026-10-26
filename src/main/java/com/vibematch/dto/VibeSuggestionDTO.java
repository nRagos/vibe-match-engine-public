package com.vibematch.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Outbound response for {@code POST /api/v1/campaigns/suggest-vibe}.
 * <p>
 * The profile is a <em>suggestion</em> only — StepTwo drops it onto the sliders
 * and
 * the manager stays free to drag any axis afterwards.
 * </p>
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class VibeSuggestionDTO {

    private String brief;
    private java.util.Map<String, EmotionRationale> rationales;
    private java.time.Instant generatedAt;
    private String promptVersion;

    private EmotionalProfileDTO emotionalProfile;

    /** One-line plain-English read of the mood, shown under the brief box. */
    private String summary;

    /** Actual Gemini model/version that produced this suggestion, including cached results. */
    private String model;

    /**
     * False when the brief carried no readable mood — gibberish, bare numbers, or
     * text about nothing emotional. StepTwo shows {@code rejectionReason} and
     * leaves the wheel untouched rather than dropping meaningless weights on it.
     */
    private boolean usable;

    /** Why the brief was rejected, phrased for the manager. Null when usable. */
    private String rejectionReason;
}
