package com.vibematch.service.support;

import com.vibematch.dto.EmotionalProfileDTO;
import com.vibematch.model.EmotionVector;
import com.vibematch.model.enums.ProfileEmotions;

import java.util.EnumMap;

/**
 * Translates between the UI's campaign vibe sliders and Plutchik emotion vectors.
 * <p>
 * Campaign creation captures twelve audience-facing vibe dimensions, while matching
 * is performed on the eight Plutchik axes used by creator analysis. This mapper is
 * the single place where those two emotional models are projected onto each other.
 * </p>
 *
 * @author Karabo Motsileng
 * @version 1.0
 * @since 2026-05-18
 */
public class EmotionTheoryMapper {

    private EmotionTheoryMapper() {
    }

    /**
     * Projects campaign vibe slider values into a normalised Plutchik emotion vector.
     *
     * @param vibe campaign emotional profile captured by the UI
     * @return normalised Plutchik emotion vector used for matching
     */
    public static EmotionVector campaignVibesToPlutchik(EmotionalProfileDTO vibe) {
        EnumMap<ProfileEmotions, Double> scores = EmotionScoreNormalizer.zeroScores();
        if (vibe == null) {
            return EmotionScoreNormalizer.toNormalisedEmotionVector(scores);
        }

        add(scores, vibe.getExcitement(), ProfileEmotions.JOY, ProfileEmotions.ANTICIPATION, ProfileEmotions.SURPRISE);
        add(scores, vibe.getSerenity(), ProfileEmotions.JOY, ProfileEmotions.TRUST);
        subtract(scores, vibe.getSerenity(), ProfileEmotions.FEAR, ProfileEmotions.ANGER);
        add(scores, vibe.getEmpowerment(), ProfileEmotions.TRUST, ProfileEmotions.ANTICIPATION, ProfileEmotions.JOY);
        subtract(scores, vibe.getEmpowerment(), ProfileEmotions.FEAR);
        add(scores, vibe.getPlayfulness(), ProfileEmotions.JOY, ProfileEmotions.SURPRISE);
        add(scores, vibe.getWarmth(), ProfileEmotions.TRUST, ProfileEmotions.JOY);
        add(scores, vibe.getJoy(), ProfileEmotions.JOY);
        add(scores, vibe.getAnger(), ProfileEmotions.ANGER);
        add(scores, vibe.getSadness(), ProfileEmotions.SADNESS);
        add(scores, vibe.getIntensity(), ProfileEmotions.ANTICIPATION, ProfileEmotions.SURPRISE, ProfileEmotions.ANGER);
        add(scores, vibe.getEdginess(), ProfileEmotions.SURPRISE, ProfileEmotions.ANGER);
        subtract(scores, vibe.getEdginess(), ProfileEmotions.TRUST);
        add(scores, vibe.getInspiration(), ProfileEmotions.JOY, ProfileEmotions.ANTICIPATION, ProfileEmotions.TRUST);
        add(scores, vibe.getSeriousness(), ProfileEmotions.SADNESS, ProfileEmotions.TRUST);
        subtract(scores, vibe.getSeriousness(), ProfileEmotions.JOY, ProfileEmotions.SURPRISE);

        scores.replaceAll((emotion, score) -> Math.max(0.0, score));
        return EmotionScoreNormalizer.toNormalisedEmotionVector(scores);
    }

    /**
     * Estimates UI campaign vibe values from a Plutchik emotion vector.
     *
     * @param vector stored Plutchik emotion vector
     * @return campaign vibe DTO expressed on the UI's 0 to 100 scale
     */
    public static EmotionalProfileDTO plutchikToCampaignVibes(EmotionVector vector) {
        if (vector == null) {
            return new EmotionalProfileDTO();
        }

        return EmotionalProfileDTO.builder()
                .excitement(toPercentage(sum(vector, ProfileEmotions.JOY, ProfileEmotions.ANTICIPATION, ProfileEmotions.SURPRISE)))
                .serenity(toPercentage(
                        sum(vector, ProfileEmotions.JOY, ProfileEmotions.TRUST)
                                - sum(vector, ProfileEmotions.FEAR, ProfileEmotions.ANGER)))
                .empowerment(toPercentage(
                        sum(vector, ProfileEmotions.TRUST, ProfileEmotions.ANTICIPATION, ProfileEmotions.JOY)
                                - vector.getWeight(ProfileEmotions.FEAR)))
                .playfulness(toPercentage(sum(vector, ProfileEmotions.JOY, ProfileEmotions.SURPRISE)))
                .warmth(toPercentage(sum(vector, ProfileEmotions.TRUST, ProfileEmotions.JOY)))
                .joy(toPercentage(vector.getWeight(ProfileEmotions.JOY)))
                .anger(toPercentage(vector.getWeight(ProfileEmotions.ANGER)))
                .sadness(toPercentage(vector.getWeight(ProfileEmotions.SADNESS)))
                .intensity(toPercentage(sum(vector, ProfileEmotions.ANTICIPATION, ProfileEmotions.SURPRISE, ProfileEmotions.ANGER)))
                .edginess(toPercentage(
                        sum(vector, ProfileEmotions.SURPRISE, ProfileEmotions.ANGER)
                                - vector.getWeight(ProfileEmotions.TRUST)))
                .inspiration(toPercentage(sum(vector, ProfileEmotions.JOY, ProfileEmotions.ANTICIPATION, ProfileEmotions.TRUST)))
                .seriousness(toPercentage(
                        sum(vector, ProfileEmotions.SADNESS, ProfileEmotions.TRUST)
                                - sum(vector, ProfileEmotions.JOY, ProfileEmotions.SURPRISE)))
                .build();
    }

    /**
     * Adds a normalised UI slider value to one or more Plutchik axes.
     */
    private static void add(EnumMap<ProfileEmotions, Double> scores, double value, ProfileEmotions... emotions) {
        double normalizedValue = normalizeUiValue(value);
        for (ProfileEmotions emotion : emotions) {
            scores.merge(emotion, normalizedValue, Double::sum);
        }
    }

    /**
     * Subtracts a normalised UI slider value from one or more Plutchik axes.
     */
    private static void subtract(EnumMap<ProfileEmotions, Double> scores, double value, ProfileEmotions... emotions) {
        double normalizedValue = normalizeUiValue(value);
        for (ProfileEmotions emotion : emotions) {
            scores.merge(emotion, -normalizedValue, Double::sum);
        }
    }

    /**
     * Sums the selected emotion weights from a vector.
     */
    private static double sum(EmotionVector vector, ProfileEmotions... emotions) {
        double total = 0.0;
        for (ProfileEmotions emotion : emotions) {
            total += vector.getWeight(emotion);
        }
        return total;
    }

    /**
     * Converts a 0 to 100 UI slider value into a 0.0 to 1.0 score.
     */
    private static double normalizeUiValue(double value) {
        return EmotionScoreNormalizer.clamp01(value / 100.0);
    }

    /**
     * Converts a 0.0 to 1.0 score back into the UI's 0 to 100 scale.
     */
    private static double toPercentage(double value) {
        return EmotionScoreNormalizer.clamp01(value) * 100.0;
    }
}
