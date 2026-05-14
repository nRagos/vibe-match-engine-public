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
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.*;

import com.vibematch.model.enums.ProfileEmotions;

/**
 * Represents the emotional journey or shift within an EmotionalProfile.
 * <p>
 * An EmotionalArc is made up of ordered EmotionalArcSegments. Each segment captures the
 * emotional state for a specific portion of a creator's content or a campaign's desired
 * emotional journey. This supports visualisations such as the Vibe-Timeline and helps the
 * matching engine compare not only average emotions, but also how emotions change over time.
 * </p>
 *
 * @author Gabriel Chetty
 * @version 1.0
 * @since 2026-05-08
 */
@Entity
@Table(name = "emotional_arcs")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EmotionalArc {

    /**
     * The unique identifier for this emotional arc.
     */
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    /**
     * The ordered emotional segments that make up the emotional journey.
     * <p>
     * Each segment represents a portion of content or campaign structure, such as the
     * opening, middle, or closing emotional movement.
     * </p>
     */
    @OneToMany(cascade = CascadeType.ALL, fetch = FetchType.EAGER, orphanRemoval = true)
    @JoinColumn(name = "emotional_arc_id")
    @OrderColumn(name = "segment_order")
    @Builder.Default
    private List<EmotionalArcSegment> segments = new ArrayList<>();

    /**
     * The overall shape of the emotional arc.
     * <p>
     * The shape summarises whether the emotional journey is stable, rising, falling,
     * spiking, or mixed.
     * </p>
     */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ArcShape arcShape;

    /**
     * The strongest emotion detected across the emotional arc.
     */
    @Enumerated(EnumType.STRING)
    private ProfileEmotions peakEmotion;

    /**
     * The highest emotional intensity detected across all arc segments.
     */
    private double peakIntensity;

    /**
     * The average emotional intensity across all arc segments.
     */
    private double averageIntensity;

    /**
     * A measure of how much the emotional intensity changes across the arc.
     * <p>
     * A higher volatility score indicates more emotional variation between segments.
     * </p>
     */
    private double volatilityScore;

    /**
     * The system's confidence in the emotional arc calculation.
     */
    private double confidenceScore;

    /**
     * Adds a new segment to the emotional arc.
     * <p>
     * Segments should be added in chronological or journey order so that arc shape and
     * visualisation calculations remain meaningful.
     * </p>
     *
     * @param segment the emotional segment to add to the arc
     */
    public void addSegment(EmotionalArcSegment segment) {
        segments.add(segment);
    }

    /**
     * Calculates the peak emotion for the emotional arc.
     * <p>
     * This MVP implementation returns the dominant emotion from the first available segment.
     * A future version may compare all segment intensities to identify the strongest emotion
     * across the full emotional journey.
     * </p>
     *
     * @return the calculated peak emotion, or null if no segment exists
     */
    public ProfileEmotions calculatePeakEmotion() {
        return segments.stream()
                .map(EmotionalArcSegment::getDominantEmotion)
                .findFirst()
                .orElse(null);
    }

    /**
     * Calculates the average emotional intensity across all segments.
     * <p>
     * Segment intensity is calculated from the strongest emotion in each segment's
     * EmotionVector.
     * </p>
     *
     * @return the average intensity across the arc, or 0.0 if no segments exist
     */
    public double calculateAverageIntensity() {
        if (segments == null || segments.isEmpty()) {
            return 0.0;
        }

        return segments.stream()
                .mapToDouble(EmotionalArcSegment::calculateIntensity)
                .average()
                .orElse(0.0);
    }

    /**
     * Classifies the overall shape of the emotional arc.
     * <p>
     * This MVP implementation compares the first and last segment intensity. If the final
     * intensity is meaningfully higher, the arc is classified as RISING. If it is meaningfully
     * lower, the arc is classified as FALLING. Otherwise, it is treated as STABLE.
     * </p>
     *
     * @return the classified shape of the emotional arc
     */
    public ArcShape classifyArcShape() {
        // Basic MVP logic
        if (segments == null || segments.size() < 2) {
            return ArcShape.STABLE;
        }

        double first = segments.get(0).calculateIntensity();
        double last = segments.get(segments.size() - 1).calculateIntensity();

        if (last > first + 0.15) {
            return ArcShape.RISING;
        }

        if (first > last + 0.15) {
            return ArcShape.FALLING;
        }

        return ArcShape.STABLE;
    }

    /**
     * Defines the high-level movement pattern of an emotional arc.
     */
    public enum ArcShape {
        /**
         * Emotion intensity remains mostly consistent over time.
         */
        STABLE,

        /**
         * Emotion intensity increases as the content or journey progresses.
         */
        RISING,

        /**
         * Emotion intensity decreases as the content or journey progresses.
         */
        FALLING,

        /**
         * The arc contains one or more sharp emotional peaks.
         */
        SPIKING,

        /**
         * The arc contains varied emotional movement with no single clear pattern.
         */
        MIXED
    }
}
