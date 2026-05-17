package com.vibematch.model.enums;

/**
 * Defines the emotional categories supported by the VibeMatch emotional profile model.
 * <p>
 * These enum values are used as the controlled set of keys inside EmotionVector, ensuring
 * that campaign and creator profiles use the same standardised emotional language when
 * calculating emotional alignment. This is based on psychological emotional theory.
 * </p>
 *
 * @author Gabriel Chetty
 * @version 1.0
 * @since 2026-05-08
 */
public enum ProfileEmotions {

    /**
     * A positive, happy, playful, or uplifting emotional signal.
     */
    JOY,

    /**
     * A reliable, sincere, safe, or authentic emotional signal.
     */
    TRUST,

    /**
     * A cautious, anxious, threatened, or risk-aware emotional signal.
     */
    FEAR,

    /**
     * A startled, amazed, unexpected, or attention-shifting emotional signal.
     */
    SURPRISE,

    /**
     * A low-energy emotional signal linked to loss, disappointment, or seriousness.
     */
    SADNESS,

    /**
     * An aversive emotional signal linked to rejection, distaste, or moral unease.
     */
    DISGUST,

    /**
     * A high-intensity negative emotional signal linked to frustration, aggression, or conflict.
     */
    ANGER,

    /**
     * A forward-looking emotional signal linked to expectation, build-up, or suspense.
     */
    ANTICIPATION
}
