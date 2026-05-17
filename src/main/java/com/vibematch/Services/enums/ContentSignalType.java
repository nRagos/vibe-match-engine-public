package com.vibematch.Services.enums;

/**
 * Weighting rules for the separate emotion extraction outputs available for one content item.
 */
public enum ContentSignalType {
    CAPTION_TEXT(0.25),
    TRANSCRIPT_TEXT(0.25),
    VISUAL_ANALYSIS(0.25),
    AUDIO_ANALYSIS(0.25);

    private final double baseWeight;

    ContentSignalType(double baseWeight) {
        this.baseWeight = baseWeight;
    }

    public double getBaseWeight() {
        return baseWeight;
    }
}
