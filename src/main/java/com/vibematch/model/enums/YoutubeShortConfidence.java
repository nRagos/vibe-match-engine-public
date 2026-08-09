package com.vibematch.model.enums;

/**
 * Strength of the evidence used to classify a YouTube upload as a Short.
 * <p>
 * The values form a semantic progression from {@link #LOW} to {@link #HIGH}: candidate
 * queries use the requested value as a minimum threshold and include every stronger
 * classification.
 * </p>
 *
 * @author Gabriel Chetty
 * @version 2.0
 * @since 2026-08-09
 */
public enum YoutubeShortConfidence {
    /** Legacy duration-only match without an explicit Shorts marker. */
    LOW,

    /** Duration and publication-date match under the current Shorts rules. */
    MEDIUM,

    /** Upload contains an explicit Shorts marker in its provider metadata. */
    HIGH
}
