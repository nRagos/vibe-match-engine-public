package com.vibematch.model;

import java.util.*;

import com.vibematch.model.enums.ProfileEmotions;

/**
 * Represents a weighted vector of emotions used within an EmotionalProfile.
 * <p>
 * The vector stores each supported emotion as a key and its relative strength as a value
 * between 0.0 and 1.0. This allows campaign profiles and creator profiles to use the same
 * emotional structure when calculating emotional alignment and Vibe Match Scores.
 * </p>
 *
 * @author Gabriel Chetty
 * @version 1.0
 * @since 2026-05-08
 */
public class EmotionVector {

    /**
     * The map of supported profile emotions to their numerical weights.
     * <p>
     * EnumMap is used because the emotion keys are restricted to the ProfileEmotions enum,
     * preventing invalid string-based emotion labels from being stored.
     * </p>
     */
    private EnumMap<ProfileEmotions, Double> emotionWeights;

    /**
     * Creates an empty emotion vector backed by an EnumMap of ProfileEmotions.
     */
    public EmotionVector() {
        emotionWeights = new EnumMap<>(ProfileEmotions.class);
    }

    /**
     * Assigns a weight to a specific emotion in the vector.
     * <p>
     * Weights must be stored between 0.0 and 1.0 so that the vector can be normalised and
     * compared consistently during vibe matching.
     * </p>
     *
     * @param emotion the emotion whose weight should be updated
     * @param weight the numerical weight for the emotion, between 0.0 and 1.0
     * @throws IllegalArgumentException if the provided weight is less than 0.0 or greater than 1.0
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
     * If the emotion has not been added to the vector, a default value of 0.0 is returned.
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
     * This is useful when calculating the emotional intensity of a profile or segment,
     * since the strongest emotion normally represents the dominant emotional signal.
     * </p>
     *
     * @return the highest numerical emotion weight in the vector
     */
    public double getHighestWeight() {
        double highest = 0;
        ProfileEmotions highestEmo;

        for (ProfileEmotions emo : emotionWeights.keySet()) {
            double e = emotionWeights.get(emo);
            if (e > highest) {
                highest = e;
                highestEmo = emo;
            }
        }
        return highest;
    }

    /**
     * Normalises the emotion vector so that all emotion weights add up to 1.0.
     * <p>
     * This ensures that emotional profiles can be compared fairly even when the original
     * emotion scores come from different sources or scales.
     * </p>
     */
    public void normalise() {
        double total = emotionWeights.values()
                .stream()
                .mapToDouble(Double::doubleValue)
                .sum();

        if (total == 0) {
            return;
        }

        for (ProfileEmotions emotion : emotionWeights.keySet()) {
            emotionWeights.put(emotion, emotionWeights.get(emotion) / total);
        }
    }

    /**
     * Determines the dominant emotion in the vector.
     * <p>
     * The dominant emotion is the emotion with the highest assigned weight and can be used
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

    /**
     * Determines whether the emotion vector is valid for comparison.
     * <p>
     * A valid vector should have weights that add up to approximately 1.0, allowing for a
     * small tolerance to account for decimal rounding.
     * </p>
     *
     * @return true if the weights add up to approximately 1.0, false otherwise
     */
    public boolean isValid() {
        double total = emotionWeights.values()
                .stream()
                .mapToDouble(Double::doubleValue)
                .sum();

        return Math.abs(total - 1.0) < 0.01;
    }
}
