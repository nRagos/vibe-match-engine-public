package com.vibematch.model;

import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;

import com.vibematch.model.enums.ProfileEmotions;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapKeyColumn;
import jakarta.persistence.MapKeyEnumerated;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import org.hibernate.annotations.BatchSize;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Represents a weighted vector of emotions used within an EmotionalProfile.
 * <p>
 * The vector stores each supported emotion as a key and its relative strength
 * as a value
 * between 0.0 and 1.0. This allows campaign profiles and creator profiles to
 * use the same
 * emotional structure when calculating emotional alignment and Vibe Match
 * Scores.
 * </p>
 *
 * @author Gabriel Chetty
 * @version 1.0
 * @since 2026-05-08
 */
@Entity
@Table(name = "emotion_vectors")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
public class EmotionVector {

    /**
     * The unique identifier for this emotion vector.
     */
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    /**
     * The map of supported profile emotions to their numerical weights.
     * <p>
     * EnumMap is used because the emotion keys are restricted to the
     * ProfileEmotions enum,
     * preventing invalid string-based emotion labels from being stored.
     * </p>
     */
    // eager by design (a vector without its weights isn't useful for matching), but
    // eager @ElementCollection fires one query per parent unless batched - this was
    // firing once per distinct EmotionVector on any page with real (non-duplicate)
    // data, found while measuring the creator-browse endpoint's query count.
    // @BatchSize turns that into one query per up-to-100 vectors, same fix already
    // used on Creator.socialMediaAccounts for the identical reason
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "emotion_vector_weights", joinColumns = @JoinColumn(name = "emotion_vector_id"), uniqueConstraints = @UniqueConstraint(name = "uq_emotion_vector_emotion", columnNames = {
            "emotion_vector_id", "emotion" }))
    @MapKeyColumn(name = "emotion", nullable = false)
    @MapKeyEnumerated(EnumType.STRING)
    @Column(name = "weight", nullable = false)
    @BatchSize(size = 100)
    @Builder.Default
    private Map<ProfileEmotions, Double> emotionWeights = new EnumMap<>(ProfileEmotions.class);

    /**
     * Creates an emotion vector from raw emotion scores.
     * <p>
     * Each score is converted into a value between 0.0 and 1.0 based on its
     * percentage of
     * the total provided score, ensuring that all emotion weights add up to 1.0.
     * </p>
     *
     * @param joy          the raw joy score
     * @param trust        the raw trust score
     * @param anticipation the raw anticipation score
     * @param sadness      the raw sadness score
     * @param anger        the raw anger score
     * @return a new EmotionVector with normalised emotion weights
     * @throws IllegalArgumentException if any provided score is negative
     */
    public EmotionVector(double joy, double trust, double anticipation, double sadness, double anger) {
        this(joy, trust, 0.0, 0.0, sadness, 0.0, anger, anticipation);
    }

    /**
     * Creates an emotion vector from raw scores for Plutchik's eight primary
     * emotions.
     *
     * @param joy          the raw joy score
     * @param trust        the raw trust score
     * @param fear         the raw fear score
     * @param surprise     the raw surprise score
     * @param sadness      the raw sadness score
     * @param disgust      the raw disgust score
     * @param anger        the raw anger score
     * @param anticipation the raw anticipation score
     * @throws IllegalArgumentException if any provided score is negative
     */
    public EmotionVector(
            double joy,
            double trust,
            double fear,
            double surprise,
            double sadness,
            double disgust,
            double anger,
            double anticipation) {
        ProfileEmotions[] emotions = {
                ProfileEmotions.JOY,
                ProfileEmotions.TRUST,
                ProfileEmotions.FEAR,
                ProfileEmotions.SURPRISE,
                ProfileEmotions.SADNESS,
                ProfileEmotions.DISGUST,
                ProfileEmotions.ANGER,
                ProfileEmotions.ANTICIPATION
        };

        double[] scores = { joy, trust, fear, surprise, sadness, disgust, anger, anticipation };

        double total = 0;
        for (double score : scores) {
            if (score < 0) {
                throw new IllegalArgumentException("Emotion scores cannot be negative");
            }
            total += score;
        }

        this.emotionWeights = new EnumMap<>(ProfileEmotions.class);
        for (int i = 0; i < emotions.length; i++) {
            this.emotionWeights.put(emotions[i], total == 0 ? 0.0 : scores[i] / total);
        }
    }

    /**
     * Assigns a weight to a specific emotion in the vector.
     * <p>
     * Weights must be stored between 0.0 and 1.0 so that the vector can be
     * normalised and
     * compared consistently during vibe matching.
     * </p>
     *
     * @param emotion the emotion whose weight should be updated
     * @param weight  the numerical weight for the emotion, between 0.0 and 1.0
     * @throws IllegalArgumentException if the provided weight is less than 0.0 or
     *                                  greater than 1.0
     */
    public void setWeight(ProfileEmotions emotion, double weight) {
        if (weight < 0 || weight > 1) {
            throw new IllegalArgumentException("Emotion weight must be between 0 and 1");
        }

        emotionWeights.put(emotion, weight);
    }

    /**
     * Retrieves the weight assigned to a specific emotion.
     * <p>
     * If the emotion has not been added to the vector, a default value of 0.0 is
     * returned.
     * </p>
     *
     * @param emotion the emotion whose weight should be retrieved
     * @return the stored weight for the emotion, or 0.0 if no value exists
     */
    public double getWeight(ProfileEmotions emotion) {
        return emotionWeights.getOrDefault(emotion, 0.0);
    }

    /**
     * Finds the highest emotion weight in the vector.
     * <p>
     * This is useful when calculating the emotional intensity of a profile or
     * segment,
     * since the strongest emotion normally represents the dominant emotional
     * signal.
     * </p>
     *
     * @return the highest numerical emotion weight in the vector
     */
    public double getHighestWeight() {
        double highest = 0;

        for (ProfileEmotions emo : emotionWeights.keySet()) {
            double e = emotionWeights.get(emo);
            if (e > highest) {
                highest = e;
            }
        }
        return highest;
    }

    /**
     * Determines the dominant emotion in the vector.
     * <p>
     * The dominant emotion is the emotion with the highest assigned weight and can
     * be used
     * when summarising or explaining an emotional profile.
     * </p>
     *
     * @return the emotion with the highest weight, or null if the vector is empty
     */
    public ProfileEmotions getDominantEmotion() {
        return emotionWeights.entrySet()
                .stream()
                .max(Map.Entry.comparingByValue())
                .map(Map.Entry::getKey)
                .orElse(null);
    }

}
