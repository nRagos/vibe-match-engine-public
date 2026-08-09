package com.vibematch.service;

import com.vibematch.dto.ContentEmotionOutput;
import com.vibematch.model.enums.ContentSignalType;
import com.vibematch.model.Creator;
import com.vibematch.model.EmotionVector;
import com.vibematch.model.EmotionalArc;
import com.vibematch.model.EmotionalArcSegment;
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
    void updateCreatorEmotionalProfileCreatesInitialProfileAndIncrementsAnalysedContentCount() {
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
        assertEquals(1, creator.getAnalysedContentCount());
    }

    @Test
    void updateCreatorEmotionalProfileBlendsIntoExistingProfileUsingAnalysedContentCount() {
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
                .analysedContentCount(10)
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
        assertEquals(11, creator.getAnalysedContentCount());
        assertEquals(1, builder.buildCalls);
        assertEquals(10.0 / 12.0, profile.getEmotions().getWeight(ProfileEmotions.JOY), 0.0001);
        assertEquals(2.0 / 12.0, profile.getEmotions().getWeight(ProfileEmotions.ANGER), 0.0001);
    }

    @Test
    void updateCreatorEmotionalProfileAppendsArcSegmentsAcrossRepeatedAnalyses() {
        CreatorEmotionalProfileUpdater updater = new CreatorEmotionalProfileUpdater(
                new CreatorEmotionalProfileBuilder(Clock.fixed(NOW, ZoneOffset.UTC))
        );
        Creator creator = Creator.builder().name("Creator").build();

        // first analysis: pure trust, intensity 1.0
        updater.updateCreatorEmotionalProfile(creator, List.of(ContentEmotionOutput.defaultImportance(
                "content-1", ContentSignalType.AUDIO_ANALYSIS, NOW, scores(0, 1, 0, 0, 0))));
        // second analysis: joy+anger split evenly, intensity 0.5 - deliberately lower than the
        // first segment's so peak/average/volatility below aren't accidentally tied
        EmotionalProfile profile = updater.updateCreatorEmotionalProfile(creator, List.of(ContentEmotionOutput.defaultImportance(
                "content-2", ContentSignalType.AUDIO_ANALYSIS, NOW.plusSeconds(60), scores(1, 0, 0, 0, 1))));

        List<EmotionalArcSegment> segments = profile.getShift().getSegments();
        assertEquals(2, segments.size(), "second analysis should append, not replace, the arc");
        assertEquals(0.0, segments.get(0).getStartPosition(), 0.0001);
        assertEquals(0.5, segments.get(0).getEndPosition(), 0.0001);
        assertEquals(0.5, segments.get(1).getStartPosition(), 0.0001);
        assertEquals(1.0, segments.get(1).getEndPosition(), 0.0001);

        EmotionalArc arc = profile.getShift();
        assertEquals(ProfileEmotions.TRUST, arc.getPeakEmotion(), "peak should come from the stronger segment, not just the newest");
        assertEquals(1.0, arc.getPeakIntensity(), 0.0001);
        assertEquals(0.75, arc.getAverageIntensity(), 0.0001);
        assertEquals(0.5, arc.getVolatilityScore(), 0.0001);
        assertEquals(EmotionalArc.ArcShape.MIXED, arc.getArcShape());
        assertEquals(2, creator.getAnalysedContentCount());
    }

    @Test
    void updateCreatorEmotionalProfileTakesNewArcWholesaleWhenExistingProfileHasNoArcYet() {
        CreatorEmotionalProfileUpdater updater = new CreatorEmotionalProfileUpdater(
                new CreatorEmotionalProfileBuilder(Clock.fixed(NOW, ZoneOffset.UTC))
        );
        // an existing profile with emotions but no shift/arc - a legitimate state since
        // EmotionalProfile.shift isn't a required column
        EmotionalProfile existingProfile = EmotionalProfile.builder()
                .emotionalModel(CreatorEmotionalProfileBuilder.EMOTIONAL_MODEL_VERSION)
                .emotions(new EmotionVector(1, 0, 0, 0, 0))
                .createdAt(NOW.minusSeconds(60))
                .updatedAt(NOW.minusSeconds(60))
                .build();
        Creator creator = Creator.builder()
                .name("Creator")
                .emotionalProfile(existingProfile)
                .analysedContentCount(1)
                .build();

        EmotionalProfile profile = updater.updateCreatorEmotionalProfile(creator, List.of(ContentEmotionOutput.defaultImportance(
                "content-2", ContentSignalType.AUDIO_ANALYSIS, NOW, scores(0, 0, 0, 0, 1))));

        assertNotNull(profile.getShift(), "should fall back to the freshly-built arc, not stay null");
        assertEquals(1, profile.getShift().getSegments().size());
    }

    @Test
    void calculateNewContentInfluenceUsesAnalysedContentCount() {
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
