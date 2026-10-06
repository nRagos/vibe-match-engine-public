package com.vibematch.model.enums;

/**
 * Weighting rules for the separate emotion extraction outputs available for one content item.
 * <p>
 * Weights reflect each signal's relative reliability now that {@code VISUAL_ANALYSIS}
 * (Gemini) and {@code AUDIO_ANALYSIS} (Imentiv) are both actively producing data:
 * </p>
 * <ul>
 *     <li>{@code VISUAL_ANALYSIS} at {@code 0.60}: Gemini analyses the full video
 *     holistically, covering visual content, facial expressions, body language, scene
 *     composition, and audible delivery. It provides the broadest signal.</li>
 *     <li>{@code AUDIO_ANALYSIS} at {@code 0.40}: Imentiv Audio measures prosodic
 *     features (pitch, tone, rhythm, vocal energy) with a dedicated speech emotion
 *     recognition model. It provides a narrower but more scientifically grounded signal
 *     for the vocal dimension.</li>
 *     <li>{@code CAPTION_TEXT} and {@code TRANSCRIPT_TEXT} at {@code 0.20}: not currently
 *     active, but weighted lower because text-based emotion detection is more
 *     context-dependent and less reliable than multimodal analysis.</li>
 * </ul>
 * <p>
 * These are initial calibration values and should be adjusted based on empirical
 * testing with real creator content.
 * </p>
 */
public enum ContentSignalType {
    CAPTION_TEXT(0.20),
    TRANSCRIPT_TEXT(0.20),
    VISUAL_ANALYSIS(0.60),
    AUDIO_ANALYSIS(0.40);

    private final double baseWeight;

    ContentSignalType(double baseWeight) {
        this.baseWeight = baseWeight;
    }

    public double getBaseWeight() {
        return baseWeight;
    }
}
