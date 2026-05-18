package com.vibematch.service.support;

import com.vibematch.dto.EmotionalProfileDTO;
import com.vibematch.model.EmotionVector;
import com.vibematch.model.enums.ProfileEmotions;

import java.util.EnumMap;

public class EmotionTheoryMapper {

    private EmotionTheoryMapper() {
    }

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

    private static void add(EnumMap<ProfileEmotions, Double> scores, double value, ProfileEmotions... emotions) {
        double normalizedValue = normalizeUiValue(value);
        for (ProfileEmotions emotion : emotions) {
            scores.merge(emotion, normalizedValue, Double::sum);
        }
    }

    private static void subtract(EnumMap<ProfileEmotions, Double> scores, double value, ProfileEmotions... emotions) {
        double normalizedValue = normalizeUiValue(value);
        for (ProfileEmotions emotion : emotions) {
            scores.merge(emotion, -normalizedValue, Double::sum);
        }
    }

    private static double sum(EmotionVector vector, ProfileEmotions... emotions) {
        double total = 0.0;
        for (ProfileEmotions emotion : emotions) {
            total += vector.getWeight(emotion);
        }
        return total;
    }

    private static double normalizeUiValue(double value) {
        return EmotionScoreNormalizer.clamp01(value / 100.0);
    }

    private static double toPercentage(double value) {
        return EmotionScoreNormalizer.clamp01(value) * 100.0;
    }
}
