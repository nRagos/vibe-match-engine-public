package com.vibematch.service.support;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

import com.vibematch.dto.EmotionalProfileDTO;
import com.vibematch.model.EmotionVector;
import com.vibematch.model.enums.ProfileEmotions;

/**
 * Translates between the UI's campaign vibe sliders and Plutchik emotion vectors.
 * <p>
 * Campaign creation captures twelve audience-facing vibe dimensions, while matching
 * is performed on the eight Plutchik axes used by creator analysis. Each shared
 * projection below is convex: its non-negative weights add up to {@code 1.0}.
 * Consequently, a UI slider has the same total influence regardless of how many
 * Plutchik emotions describe it, and a projected UI value can never be greater than
 * the strongest contributing Plutchik score.
 * </p>
 *
 * @author Gabriel Chetty
 * @version 2.0
 * @since 2026-08-09
 */
public class EmotionTheoryMapper {

    private static final Projection EXCITEMENT = Projection.equal(
            ProfileEmotions.JOY,
            ProfileEmotions.ANTICIPATION,
            ProfileEmotions.SURPRISE);
    private static final Projection SERENITY = Projection.equal(
            ProfileEmotions.JOY,
            ProfileEmotions.TRUST);
    private static final Projection EMPOWERMENT = Projection.equal(
            ProfileEmotions.JOY,
            ProfileEmotions.TRUST,
            ProfileEmotions.ANTICIPATION);
    private static final Projection PLAYFULNESS = Projection.equal(
            ProfileEmotions.JOY,
            ProfileEmotions.SURPRISE);
    private static final Projection WARMTH = Projection.equal(
            ProfileEmotions.JOY,
            ProfileEmotions.TRUST);
    private static final Projection JOY = Projection.equal(ProfileEmotions.JOY);
    private static final Projection ANGER = Projection.equal(ProfileEmotions.ANGER);
    private static final Projection SADNESS = Projection.equal(ProfileEmotions.SADNESS);
    private static final Projection INTENSITY = Projection.equal(
            ProfileEmotions.FEAR,
            ProfileEmotions.SURPRISE,
            ProfileEmotions.ANGER,
            ProfileEmotions.ANTICIPATION);
    private static final Projection EDGINESS = Projection.equal(
            ProfileEmotions.SURPRISE,
            ProfileEmotions.DISGUST,
            ProfileEmotions.ANGER);
    private static final Projection INSPIRATION = Projection.equal(
            ProfileEmotions.JOY,
            ProfileEmotions.TRUST,
            ProfileEmotions.ANTICIPATION);
    private static final Projection SERIOUSNESS = Projection.equal(
            ProfileEmotions.TRUST,
            ProfileEmotions.FEAR,
            ProfileEmotions.SADNESS,
            ProfileEmotions.DISGUST);

    private EmotionTheoryMapper() {
    }

    /**
     * Projects campaign vibe slider values into a normalised Plutchik emotion vector.
     * <p>
     * A composite slider's value is distributed across its associated emotions rather
     * than copied at full strength to every emotion. Independent sliders are only ever
     * additive; one requested sentiment therefore cannot erase another. A {@code null}
     * DTO is retained as a compatibility path and produces an all-zero vector.
     * </p>
     *
     * @param vibe campaign emotional profile captured by the UI, or {@code null}
     * @return normalised Plutchik emotion vector used for matching
     */
    public static EmotionVector campaignVibesToPlutchik(EmotionalProfileDTO vibe) {
        EnumMap<ProfileEmotions, Double> scores = EmotionScoreNormalizer.zeroScores();
        if (vibe == null) {
            return EmotionScoreNormalizer.toNormalisedEmotionVector(scores);
        }

        EXCITEMENT.contribute(scores, vibe.getExcitement());
        SERENITY.contribute(scores, vibe.getSerenity());
        EMPOWERMENT.contribute(scores, vibe.getEmpowerment());
        PLAYFULNESS.contribute(scores, vibe.getPlayfulness());
        WARMTH.contribute(scores, vibe.getWarmth());
        JOY.contribute(scores, vibe.getJoy());
        ANGER.contribute(scores, vibe.getAnger());
        SADNESS.contribute(scores, vibe.getSadness());
        INTENSITY.contribute(scores, vibe.getIntensity());
        EDGINESS.contribute(scores, vibe.getEdginess());
        INSPIRATION.contribute(scores, vibe.getInspiration());
        SERIOUSNESS.contribute(scores, vibe.getSeriousness());

        return EmotionScoreNormalizer.toNormalisedEmotionVector(scores);
    }

    /**
     * Projects a Plutchik emotion vector onto the UI's campaign vibe dimensions.
     * <p>
     * Composite values are weighted means, not sums. This keeps every result on the
     * original scale without saturation or duplicated full-strength scores. Fear and
     * disgust remain observable through the negative/high-arousal vibe dimensions
     * instead of being discarded. A {@code null} vector maps to an empty DTO whose
     * primitive score fields retain their zero defaults.
     * </p>
     *
     * @param vector stored Plutchik emotion vector, or {@code null}
     * @return campaign vibe DTO expressed on the UI's 0 to 100 scale
     */
    public static EmotionalProfileDTO plutchikToCampaignVibes(EmotionVector vector) {
        if (vector == null) {
            return new EmotionalProfileDTO();
        }

        return EmotionalProfileDTO.builder()
                .excitement(EXCITEMENT.toPercentage(vector))
                .serenity(SERENITY.toPercentage(vector))
                .empowerment(EMPOWERMENT.toPercentage(vector))
                .playfulness(PLAYFULNESS.toPercentage(vector))
                .warmth(WARMTH.toPercentage(vector))
                .joy(JOY.toPercentage(vector))
                .anger(ANGER.toPercentage(vector))
                .sadness(SADNESS.toPercentage(vector))
                .intensity(INTENSITY.toPercentage(vector))
                .edginess(EDGINESS.toPercentage(vector))
                .inspiration(INSPIRATION.toPercentage(vector))
                .seriousness(SERIOUSNESS.toPercentage(vector))
                .build();
    }

    /**
     * Immutable semantic association shared by both conversion directions.
     *
     * @param weights non-negative Plutchik weights whose total is {@code 1.0}
     */
    private record Projection(Map<ProfileEmotions, Double> weights) {

        /** Defensively copies the weights so the shared mapping cannot change at runtime. */
        private Projection {
            weights = Collections.unmodifiableMap(new EnumMap<>(weights));
        }

        /** Creates an equal-weight convex projection for one or more Plutchik emotions. */
        private static Projection equal(ProfileEmotions... emotions) {
            if (emotions.length == 0) {
                throw new IllegalArgumentException("A projection requires at least one emotion");
            }

            EnumMap<ProfileEmotions, Double> weights = new EnumMap<>(ProfileEmotions.class);
            double weight = 1.0 / emotions.length;
            for (ProfileEmotions emotion : emotions) {
                weights.merge(emotion, weight, Double::sum);
            }
            return new Projection(weights);
        }

        /** Distributes one normalised UI value across this projection's emotion weights. */
        private void contribute(EnumMap<ProfileEmotions, Double> scores, double uiValue) {
            double normalizedValue = normalizeUiValue(uiValue);
            for (Map.Entry<ProfileEmotions, Double> entry : weights.entrySet()) {
                scores.merge(entry.getKey(), normalizedValue * entry.getValue(), Double::sum);
            }
        }

        /** Returns the projection's weighted mean on the UI's {@code 0..100} scale. */
        private double toPercentage(EmotionVector vector) {
            double projectedValue = 0.0;
            for (Map.Entry<ProfileEmotions, Double> entry : weights.entrySet()) {
                projectedValue += vector.getWeight(entry.getKey()) * entry.getValue();
            }
            return EmotionScoreNormalizer.clamp01(projectedValue) * 100.0;
        }
    }

    /**
     * Converts a 0 to 100 UI slider value into a 0.0 to 1.0 score.
     */
    private static double normalizeUiValue(double value) {
        return EmotionScoreNormalizer.clamp01(value / 100.0);
    }
}
