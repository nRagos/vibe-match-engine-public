package com.vibematch.Services;

import com.vibematch.Services.dto.ContentEmotionOutput;
import com.vibematch.Services.enums.ContentSignalType;
import com.vibematch.model.Creator;
import com.vibematch.model.EmotionVector;
import com.vibematch.model.EmotionalProfile;
import com.vibematch.model.enums.ProfileEmotions;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CreatorEmotionalProfileUpdaterTest {

    private static final Instant NOW = Instant.parse("2026-05-16T00:00:00Z");

    @Test
    void updateCreatorEmotionalProfileCreatesInitialProfileAndIncrementsUploadedContentCount() {
        CountingBuilder builder = new CountingBuilder(Clock.fixed(NOW, ZoneOffset.UTC));
        CreatorEmotionalProfileUpdater updater = new CreatorEmotionalProfileUpdater(builder);
        Creator creator = Creator.builder()
                .name("Creator")
                .build();
        List<ContentEmotionOutput> outputs = List.of(ContentEmotionOutput.defaultImportance(
                "content-1",
                ContentSignalType.AUDIO_ANALYSIS,
                NOW,
                scores(0, 1, 0, 0, 0)
        ));

        EmotionalProfile profile = updater.updateCreatorEmotionalProfile(creator, outputs);

        assertSame(profile, creator.getEmotionalProfile());
        assertEquals(ProfileEmotions.TRUST, creator.getEmotionalProfile().getEmotions().getDominantEmotion());
        assertNotNull(creator.getUpdatedAt());
        assertEquals(1, builder.buildCalls);
        assertEquals(1, creator.getUploadedContentCount());
    }

    @Test
    void updateCreatorEmotionalProfileBlendsIntoExistingProfileUsingUploadedContentCount() {
        CountingBuilder builder = new CountingBuilder(Clock.fixed(NOW, ZoneOffset.UTC));
        CreatorEmotionalProfileUpdater updater = new CreatorEmotionalProfileUpdater(builder);
        EmotionalProfile existingProfile = EmotionalProfile.builder()
                .emotionalModel(CreatorEmotionalProfileBuilder.EMOTIONAL_MODEL_VERSION)
                .emotions(new EmotionVector(1, 0, 0, 0, 0))
                .createdAt(NOW.minusSeconds(60))
                .updatedAt(NOW.minusSeconds(60))
                .build();
        Creator creator = Creator.builder()
                .name("Creator")
                .emotionalProfile(existingProfile)
                .uploadedContentCount(10)
                .build();
        List<ContentEmotionOutput> outputs = List.of(ContentEmotionOutput.defaultImportance(
                "content-11",
                ContentSignalType.AUDIO_ANALYSIS,
                NOW,
                scores(0, 0, 0, 0, 1)
        ));

        EmotionalProfile profile = updater.updateCreatorEmotionalProfile(creator, outputs);

        assertSame(existingProfile, profile);
        assertSame(profile, creator.getEmotionalProfile());
        assertEquals(11, creator.getUploadedContentCount());
        assertEquals(1, builder.buildCalls);
        assertEquals(10.0 / 12.0, profile.getEmotions().getWeight(ProfileEmotions.JOY), 0.0001);
        assertEquals(2.0 / 12.0, profile.getEmotions().getWeight(ProfileEmotions.ANGER), 0.0001);
    }

    @Test
    void calculateNewContentInfluenceUsesUploadedContentCount() {
        CreatorEmotionalProfileUpdater updater = new CreatorEmotionalProfileUpdater(
                new CreatorEmotionalProfileBuilder(Clock.fixed(NOW, ZoneOffset.UTC))
        );

        assertEquals(1.0, updater.calculateNewContentInfluence(0), 0.0001);
        assertEquals(2.0 / 12.0, updater.calculateNewContentInfluence(10), 0.0001);
        assertTrue(updater.calculateNewContentInfluence(2) > updater.calculateNewContentInfluence(10));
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

    private static class CountingBuilder extends CreatorEmotionalProfileBuilder {
        private int buildCalls;

        private CountingBuilder(Clock clock) {
            super(clock);
        }

        @Override
        public EmotionalProfile buildCreatorEmotionalProfile(Collection<ContentEmotionOutput> emotionOutputs) {
            buildCalls++;
            return super.buildCreatorEmotionalProfile(emotionOutputs);
        }
    }
}
