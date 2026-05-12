package com.vibematch.model;

import java.util.*;

import com.vibematch.model.enums.ProfileEmotions;

/**
 * Represents one time-based or position-based segment within an EmotionalArc.
 * <p>
 * Each EmotionalArcSegment stores the emotion vector for a specific portion of a creator's
 * content or a campaign's intended emotional journey. Segments allow the system to compare
 * emotional movement over time rather than only comparing a single average emotional profile.
 * </p>
 *
 * @author Gabriel Chetty
 * @version 1.0
 * @since 2026-05-08
 */
public class EmotionalArcSegment {

    /**
     * The unique identifier for this emotional arc segment.
     */
    private UUID id;

    /**
     * The normalised start position of this segment within the full emotional journey.
     * <p>
     * Values should usually range from 0.0 to 1.0, where 0.0 represents the beginning and
     * 1.0 represents the end.
     * </p>
     */
    private double startPosition;

    /**
     * The normalised end position of this segment within the full emotional journey.
     * <p>
     * Values should usually range from 0.0 to 1.0, where 0.0 represents the beginning and
     * 1.0 represents the end.
     * </p>
     */
    private double endPosition;

    /**
     * The optional start timestamp of the segment in seconds.
     * <p>
     * This is mainly applicable when the segment is derived from creator video content.
     * </p>
     */
    private Integer startSecond;

    /**
     * The optional end timestamp of the segment in seconds.
     * <p>
     * This is mainly applicable when the segment is derived from creator video content.
     * </p>
     */
    private Integer endSecond;

    /**
     * The weighted emotion vector for this specific segment.
     */
    private EmotionVector emotionVector;

    /**
     * The dominant emotion for this segment.
     * <p>
     * This value may be calculated from the segment's EmotionVector.
     * </p>
     */
    private ProfileEmotions dominantEmotion;

    /**
     * The intensity of the strongest emotional signal in this segment.
     */
    private double intensity;

    /**
     * The system's confidence in the emotional analysis for this segment.
     */
    private double confidenceScore;

    /**
     * Determines the dominant emotion in this segment from its emotion vector.
     *
     * @return the dominant emotion in the segment, or null if no emotion vector exists
     */
    public ProfileEmotions getDominantEmotion() {
        return emotionVector.getDominantEmotion();
    }

    /**
     * Calculates the emotional intensity of this segment.
     * <p>
     * The intensity is based on the highest emotion weight in the segment's EmotionVector.
     * </p>
     *
     * @return the highest emotion weight for this segment
     */
    public double calculateIntensity() {
        return emotionVector.getHighestWeight();
    }
}
