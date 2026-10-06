package com.vibematch.service;

import com.vibematch.dto.ContentEmotionOutput;
import com.vibematch.model.enums.ContentSignalType;
import com.vibematch.model.EmotionVector;
import com.vibematch.model.EmotionalProfile;
import com.vibematch.model.enums.ProfileEmotions;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class CreatorEmotionalProfileBuilderTest {

    private static final Instant NOW = Instant.parse("2026-05-16T00:00:00Z");

    private final CreatorEmotionalProfileBuilder builder =
            new CreatorEmotionalProfileBuilder(Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void profileEmotionsContainsPlutchiksPrimaryEmotions() {
        assertEquals(
                EnumSet.of(
                        ProfileEmotions.JOY,
                        ProfileEmotions.TRUST,
                        ProfileEmotions.FEAR,
                        ProfileEmotions.SURPRISE,
                        ProfileEmotions.SADNESS,
                        ProfileEmotions.DISGUST,
                        ProfileEmotions.ANGER,
                        ProfileEmotions.ANTICIPATION
                ),
                EnumSet.allOf(ProfileEmotions.class)
        );
    }

    @Test
    void aggregateEmotionOutputsCombinesSignalsForOneAnalysedContentItem() {
        List<ContentEmotionOutput> outputs = List.of(
                ContentEmotionOutput.defaultImportance(
                        "content-1",
                        ContentSignalType.CAPTION_TEXT,
                        null,
                        scores(1, 0, 0, 0, 0)
                ),
                ContentEmotionOutput.defaultImportance(
                        "content-1",
                        ContentSignalType.AUDIO_ANALYSIS,
                        null,
                        scores(0, 1, 0, 0, 0)
                )
        );

        EmotionVector vector = builder.aggregateEmotionOutputs(outputs);

        // CAPTION_TEXT (0.20) and AUDIO_ANALYSIS (0.40) no longer carry equal base
        // weight, so each signal's share of the combined vector is proportional to its
        // own weight rather than equal: 0.20/0.60 and 0.40/0.60 respectively.
        assertEquals(0.20 / 0.60, vector.getWeight(ProfileEmotions.JOY), 0.0001);
        assertEquals(0.40 / 0.60, vector.getWeight(ProfileEmotions.TRUST), 0.0001);
        assertEquals(1.0, totalWeight(vector), 0.0001);
    }

    @Test
    void aggregateEmotionOutputsPreservesCooccurringEmotionIntensities() {
        List<ContentEmotionOutput> outputs = List.of(
                ContentEmotionOutput.defaultImportance(
                        "content-1",
                        ContentSignalType.VISUAL_ANALYSIS,
                        NOW,
                        scores(0.85, 0.69, 0.62, 0.0, 0.0)
                )
        );

        EmotionVector vector = builder.aggregateEmotionOutputs(outputs);

        assertEquals(0.85, vector.getWeight(ProfileEmotions.JOY), 0.0001);
        assertEquals(0.69, vector.getWeight(ProfileEmotions.TRUST), 0.0001);
        assertEquals(0.62, vector.getWeight(ProfileEmotions.ANTICIPATION), 0.0001);
        assertEquals(2.16, totalWeight(vector), 0.0001);
    }

    @Test
    void buildCreatorEmotionalProfileCreatesStandardProfileGraphAndArcSegments() {
        List<ContentEmotionOutput> outputs = List.of(
                ContentEmotionOutput.defaultImportance(
                        "content-1",
                        ContentSignalType.TRANSCRIPT_TEXT,
                        NOW.minusSeconds(7L * 24L * 60L * 60L),
                        scores(0.8, 0.7, 0, 0, 0)
                ),
                ContentEmotionOutput.defaultImportance(
                        "content-1",
                        ContentSignalType.VISUAL_ANALYSIS,
                        NOW,
                        scores(0.6, 0.9, 0.5, 0, 0)
                )
        );

        EmotionalProfile profile = builder.buildCreatorEmotionalProfile(outputs);

        assertEquals(CreatorEmotionalProfileBuilder.EMOTIONAL_MODEL_VERSION, profile.getEmotionalModel());
        assertNotNull(profile.getEmotions());
        assertNotNull(profile.getShift());
        assertEquals(1, profile.getShift().getSegments().size());
        // TRANSCRIPT_TEXT (0.20) and VISUAL_ANALYSIS (0.60) combine as a weighted
        // average per axis, e.g. JOY = (0.8*0.20 + 0.6*0.60) / (0.20+0.60) = 0.65.
        assertEquals(0.65, profile.getEmotions().getWeight(ProfileEmotions.JOY), 0.0001);
        assertEquals(0.85, profile.getEmotions().getWeight(ProfileEmotions.TRUST), 0.0001);
        assertEquals(0.375, profile.getEmotions().getWeight(ProfileEmotions.ANTICIPATION), 0.0001);
        assertEquals(1.875, totalWeight(profile.getEmotions()), 0.0001);
        assertEquals(NOW, profile.getCreatedAt());
        assertEquals(NOW, profile.getUpdatedAt());
    }

    private static Map<ProfileEmotions, Double> scores(
            double joy,
            double trust,
            double anticipation,
            double sadness,
            double anger
    ) {
        EnumMap<ProfileEmotions, Double> scores = new EnumMap<>(ProfileEmotions.class);
        scores.put(ProfileEmotions.JOY, joy);
        scores.put(ProfileEmotions.TRUST, trust);
        scores.put(ProfileEmotions.ANTICIPATION, anticipation);
        scores.put(ProfileEmotions.SADNESS, sadness);
        scores.put(ProfileEmotions.ANGER, anger);
        return scores;
    }

    private static double totalWeight(EmotionVector vector) {
        return vector.getEmotionWeights()
                .values()
                .stream()
                .mapToDouble(Double::doubleValue)
                .sum();
    }
}
