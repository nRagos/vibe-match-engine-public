package com.vibematch.model;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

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
@Entity
@Table(name = "emotional_arc_segments")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EmotionalArcSegment {

    /**
     * The unique identifier for this emotional arc segment.
     */
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    /**
     * The normalised start position of this segment within the full emotional journey.
     * <p>
     * Values should usually range from 0.0 to 1.0, where 0.0 represents the beginning and
     * 1.0 represents the end.
     * </p>
     */
    @Column(nullable = false)
    private double startPosition;

    /**
     * The normalised end position of this segment within the full emotional journey.
     * <p>
     * Values should usually range from 0.0 to 1.0, where 0.0 represents the beginning and
     * 1.0 represents the end.
     * </p>
     */
    @Column(nullable = false)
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
    @OneToOne(cascade = CascadeType.ALL, optional = false, fetch = FetchType.EAGER)
    @JoinColumn(name = "emotion_vector_id", nullable = false)
    private EmotionVector emotionVector;

    /**
     * The dominant emotion for this segment.
     * <p>
     * This value may be calculated from the segment's EmotionVector.
     * </p>
     */
    @Enumerated(EnumType.STRING)
    private ProfileEmotions dominantEmotion;

    /**
     * The intensity of the strongest emotional signal in this segment.
     */
    @Column(nullable = false)
    private double intensity;

    /**
     * The system's confidence in the emotional analysis for this segment.
     */
    @Column(nullable = false)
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
