package com.vibematch.Services;

import com.vibematch.Services.EmotionalProfileHandler.ContentEmotionOutput;
import com.vibematch.Services.EmotionalProfileHandler.ContentSignalType;
import com.vibematch.model.Creator;
import com.vibematch.model.EmotionVector;
import com.vibematch.model.EmotionalProfile;
import com.vibematch.model.enums.ProfileEmotions;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EmotionalProfileHandlerTest {

    private static final Instant NOW = Instant.parse("2026-05-14T00:00:00Z");

    private final EmotionalProfileHandler handler =
            new EmotionalProfileHandler(Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void aggregateEmotionOutputsAppliesRecencyBiasAndNormalisesFinalVector() {
        List<ContentEmotionOutput> outputs = List.of(
                ContentEmotionOutput.defaultImportance(
                        "old-content",
                        ContentSignalType.CAPTION_TEXT,
                        NOW.minusSeconds(180L * 24L * 60L * 60L),
                        scores(0, 0, 0, 0, 1)
                ),
                ContentEmotionOutput.defaultImportance(
                        "new-content",
                        ContentSignalType.CAPTION_TEXT,
                        NOW,
                        scores(1, 0, 0, 0, 0)
                )
        );

        EmotionVector vector = handler.aggregateEmotionOutputs(outputs);

        assertTrue(vector.getWeight(ProfileEmotions.JOY) > vector.getWeight(ProfileEmotions.ANGER));
        assertEquals(1.0, totalWeight(vector), 0.0001);
    }

    @Test
    void buildCreatorEmotionalProfileUsesStandardProfileGraph() {
        List<ContentEmotionOutput> outputs = List.of(
                ContentEmotionOutput.defaultImportance(
                        "content-1",
                        ContentSignalType.TRANSCRIPT_TEXT,
                        NOW.minusSeconds(7L * 24L * 60L * 60L),
                        scores(4, 1, 0, 0, 0)
                ),
                ContentEmotionOutput.defaultImportance(
                        "content-2",
                        ContentSignalType.VISUAL_ANALYSIS,
                        NOW,
                        scores(0, 3, 1, 0, 0)
                )
        );

        EmotionalProfile profile = handler.buildCreatorEmotionalProfile(outputs);

        assertEquals(EmotionalProfileHandler.EMOTIONAL_MODEL_VERSION, profile.getEmotionalModel());
        assertNotNull(profile.getEmotions());
        assertNotNull(profile.getShift());
        assertEquals(2, profile.getShift().getSegments().size());
        assertEquals(1.0, totalWeight(profile.getEmotions()), 0.0001);
        assertEquals(NOW, profile.getCreatedAt());
        assertEquals(NOW, profile.getUpdatedAt());
    }

    @Test
    void updateCreatorEmotionalProfileAttachesGeneratedProfileToCreator() {
        Creator creator = Creator.builder()
                .displayName("Creator")
                .build();

        EmotionalProfile profile = handler.updateCreatorEmotionalProfile(
                creator,
                List.of(ContentEmotionOutput.defaultImportance(
                        "content-1",
                        ContentSignalType.AUDIENCE_REACTION,
                        NOW,
                        scores(0, 1, 0, 0, 0)
                ))
        );

        assertSame(profile, creator.getEmotionalProfile());
        assertEquals(ProfileEmotions.TRUST, creator.getEmotionalProfile().getEmotions().getDominantEmotion());
    }

    @Test
    void calculateEffectiveWeightIncludesContentSignalImportanceAndRecency() {
        ContentEmotionOutput oldOutput = ContentEmotionOutput.defaultImportance(
                "old",
                ContentSignalType.TRANSCRIPT_TEXT,
                NOW.minusSeconds(365L * 24L * 60L * 60L),
                scores(1, 0, 0, 0, 0)
        );
        ContentEmotionOutput newOutput = ContentEmotionOutput.defaultImportance(
                "new",
                ContentSignalType.TRANSCRIPT_TEXT,
                NOW,
                scores(1, 0, 0, 0, 0)
        );

        assertTrue(handler.calculateEffectiveWeight(newOutput) > handler.calculateEffectiveWeight(oldOutput));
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
