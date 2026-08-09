package com.vibematch.dto.gemini;

import com.vibematch.dto.EmotionalProfileDTO;

/**
 * Raw Gemini payload for a campaign vibe suggestion.
 * <p>
 * Weights are whole-percent intensities (0–100), one per slider on "Dial in the
 * feeling".
 * </p>
 */
public record GeminiVibeSuggestionResponse(
        VibeWeights weights,
        String summary,
        Boolean usable,
        String rejectionReason) {

    /**
     * Whether the brief actually described a mood. Gemini sets this to false for
     * gibberish, bare numbers, or text with no emotional content at all. Treated as
     * usable when absent so an older payload still behaves the way it used to.
     */
    public boolean isUsable() {
        return usable == null || usable;
    }

    public record VibeWeights(
            double excitement, double serenity, double empowerment, double playfulness,
            double warmth, double joy, double anger, double sadness,
            double intensity, double edginess, double inspiration, double seriousness) {

        /**
         * Clamps every axis into 0–100 so a stray model value can't push a slider off
         * its track.
         */
        public EmotionalProfileDTO toEmotionalProfile() {
            return EmotionalProfileDTO.builder()
                    .excitement(clamp(excitement))
                    .serenity(clamp(serenity))
                    .empowerment(clamp(empowerment))
                    .playfulness(clamp(playfulness))
                    .warmth(clamp(warmth))
                    .joy(clamp(joy))
                    .anger(clamp(anger))
                    .sadness(clamp(sadness))
                    .intensity(clamp(intensity))
                    .edginess(clamp(edginess))
                    .inspiration(clamp(inspiration))
                    .seriousness(clamp(seriousness))
                    .build();
        }

        private static double clamp(double value) {
            return Math.max(0, Math.min(100, Math.round(value)));
        }
    }
}