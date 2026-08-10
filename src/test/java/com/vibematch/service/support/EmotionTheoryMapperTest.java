package com.vibematch.service.support;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.vibematch.dto.EmotionalProfileDTO;
import com.vibematch.model.EmotionVector;
import com.vibematch.model.enums.ProfileEmotions;

class EmotionTheoryMapperTest {

    private static final double TOLERANCE = 1.0e-9;

    @Test
    void compositeAndDirectCampaignVibesHaveEqualTotalInfluence() {
        EmotionalProfileDTO vibe = EmotionalProfileDTO.builder()
                .excitement(100.0)
                .anger(100.0)
                .build();

        EmotionVector vector = EmotionTheoryMapper.campaignVibesToPlutchik(vibe);

        assertEquals(1.0 / 6.0, vector.getWeight(ProfileEmotions.JOY), TOLERANCE);
        assertEquals(1.0 / 6.0, vector.getWeight(ProfileEmotions.SURPRISE), TOLERANCE);
        assertEquals(1.0 / 6.0, vector.getWeight(ProfileEmotions.ANTICIPATION), TOLERANCE);
        assertEquals(1.0 / 2.0, vector.getWeight(ProfileEmotions.ANGER), TOLERANCE);
        assertEquals(1.0, totalWeight(vector), TOLERANCE);
    }

    @Test
    void independentlyRequestedSentimentsDoNotCancelEachOther() {
        EmotionalProfileDTO vibe = EmotionalProfileDTO.builder()
                .serenity(100.0)
                .anger(100.0)
                .build();

        EmotionVector vector = EmotionTheoryMapper.campaignVibesToPlutchik(vibe);

        assertEquals(0.25, vector.getWeight(ProfileEmotions.JOY), TOLERANCE);
        assertEquals(0.25, vector.getWeight(ProfileEmotions.TRUST), TOLERANCE);
        assertEquals(0.50, vector.getWeight(ProfileEmotions.ANGER), TOLERANCE);
    }

    @Test
    void campaignProjectionCanRepresentAllEightPlutchikEmotions() {
        EmotionalProfileDTO vibe = EmotionalProfileDTO.builder()
                .joy(100.0)
                .anger(100.0)
                .sadness(100.0)
                .intensity(100.0)
                .edginess(100.0)
                .seriousness(100.0)
                .build();

        EmotionVector vector = EmotionTheoryMapper.campaignVibesToPlutchik(vibe);

        for (ProfileEmotions emotion : ProfileEmotions.values()) {
            assertTrue(vector.getWeight(emotion) > 0.0, emotion + " should remain representable");
        }
    }

    @Test
    void reverseProjectionUsesAveragesAndPreservesDirectScores() {
        EmotionVector vector = new EmotionVector(
                0.20,
                0.10,
                0.15,
                0.05,
                0.10,
                0.15,
                0.15,
                0.10);

        EmotionalProfileDTO vibe = EmotionTheoryMapper.plutchikToCampaignVibes(vector);

        assertEquals(20.0, vibe.getJoy(), TOLERANCE);
        assertEquals(15.0, vibe.getAnger(), TOLERANCE);
        assertEquals(10.0, vibe.getSadness(), TOLERANCE);
        assertEquals(35.0 / 3.0, vibe.getExcitement(), TOLERANCE);
        assertEquals(11.25, vibe.getIntensity(), TOLERANCE);
        assertEquals(35.0 / 3.0, vibe.getEdginess(), TOLERANCE);
        assertEquals(12.5, vibe.getSeriousness(), TOLERANCE);
    }

    @Test
    void reverseProjectionNeverExceedsTheStrongestSourceScore() {
        EmotionVector vector = new EmotionVector(
                0.20,
                0.10,
                0.15,
                0.05,
                0.10,
                0.15,
                0.15,
                0.10);

        EmotionalProfileDTO vibe = EmotionTheoryMapper.plutchikToCampaignVibes(vector);

        for (double value : values(vibe)) {
            assertTrue(value <= 20.0 + TOLERANCE, "Projected value was inflated to " + value);
            assertTrue(value >= 0.0, "Projected value must not be negative");
        }
    }

    @Test
    void fearAndDisgustRemainVisibleWithoutCreatingPositiveSentiment() {
        EmotionVector vector = new EmotionVector(0.0, 0.0, 0.5, 0.0, 0.0, 0.5, 0.0, 0.0);

        EmotionalProfileDTO vibe = EmotionTheoryMapper.plutchikToCampaignVibes(vector);

        assertTrue(vibe.getIntensity() > 0.0);
        assertTrue(vibe.getEdginess() > 0.0);
        assertTrue(vibe.getSeriousness() > 0.0);
        assertEquals(0.0, vibe.getExcitement(), TOLERANCE);
        assertEquals(0.0, vibe.getSerenity(), TOLERANCE);
        assertEquals(0.0, vibe.getEmpowerment(), TOLERANCE);
        assertEquals(0.0, vibe.getPlayfulness(), TOLERANCE);
        assertEquals(0.0, vibe.getWarmth(), TOLERANCE);
        assertEquals(0.0, vibe.getInspiration(), TOLERANCE);
    }

    @Test
    void nullAndZeroInputsProduceZeroProfiles() {
        EmotionalProfileDTO nullVector = EmotionTheoryMapper.plutchikToCampaignVibes(null);
        EmotionVector nullVibe = EmotionTheoryMapper.campaignVibesToPlutchik(null);
        EmotionVector zeroVibe = EmotionTheoryMapper.campaignVibesToPlutchik(new EmotionalProfileDTO());

        assertEquals(0.0, values(nullVector).stream().mapToDouble(Double::doubleValue).sum(), TOLERANCE);
        assertEquals(0.0, totalWeight(nullVibe), TOLERANCE);
        assertEquals(0.0, totalWeight(zeroVibe), TOLERANCE);
    }

    private static List<Double> values(EmotionalProfileDTO vibe) {
        return List.of(
                vibe.getExcitement(),
                vibe.getSerenity(),
                vibe.getEmpowerment(),
                vibe.getPlayfulness(),
                vibe.getWarmth(),
                vibe.getJoy(),
                vibe.getAnger(),
                vibe.getSadness(),
                vibe.getIntensity(),
                vibe.getEdginess(),
                vibe.getInspiration(),
                vibe.getSeriousness());
    }

    private static double totalWeight(EmotionVector vector) {
        return vector.getEmotionWeights().values().stream()
                .mapToDouble(Double::doubleValue)
                .sum();
    }
}
