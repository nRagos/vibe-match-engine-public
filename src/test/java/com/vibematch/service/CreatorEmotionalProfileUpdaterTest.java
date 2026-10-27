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
                .emotions(new EmotionVector(1, 0, 0, 0, 0, 0, 0, 0))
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
    void chronologicalUpdatesGiveTheNewestContentTheMostInfluence() {
        CreatorEmotionalProfileUpdater updater = new CreatorEmotionalProfileUpdater(
                new CreatorEmotionalProfileBuilder(Clock.fixed(NOW, ZoneOffset.UTC))
        );
        Creator creator = Creator.builder()
                .name("Creator")
                .build();

        updater.updateCreatorEmotionalProfile(creator, List.of(
                ContentEmotionOutput.defaultImportance(
                        "oldest",
                        ContentSignalType.VISUAL_ANALYSIS,
                        NOW.minusSeconds(180),
                        scores(1, 0, 0, 0, 0))));
        updater.updateCreatorEmotionalProfile(creator, List.of(
                ContentEmotionOutput.defaultImportance(
                        "middle",
                        ContentSignalType.VISUAL_ANALYSIS,
                        NOW.minusSeconds(120),
                        scores(0, 1, 0, 0, 0))));
        updater.updateCreatorEmotionalProfile(creator, List.of(
                ContentEmotionOutput.defaultImportance(
                        "newest",
                        ContentSignalType.VISUAL_ANALYSIS,
                        NOW.minusSeconds(60),
                        scores(0, 0, 0, 0, 1))));

        EmotionVector profile = creator.getEmotionalProfile().getEmotions();
        assertEquals(3, creator.getAnalysedContentCount());
        assertEquals(1.0 / 6.0, profile.getWeight(ProfileEmotions.JOY), 0.0001);
        assertEquals(2.0 / 6.0, profile.getWeight(ProfileEmotions.TRUST), 0.0001);
        assertEquals(3.0 / 6.0, profile.getWeight(ProfileEmotions.ANGER), 0.0001);
    }

    @Test
    void chronologicalUpdatesBlendEveryEmotionAsAnIndependentIntensity() {
        CreatorEmotionalProfileUpdater updater = new CreatorEmotionalProfileUpdater(
                new CreatorEmotionalProfileBuilder(Clock.fixed(NOW, ZoneOffset.UTC))
        );
        Creator creator = Creator.builder()
                .name("Creator")
                .build();

        updater.updateCreatorEmotionalProfile(creator, List.of(
                ContentEmotionOutput.defaultImportance(
                        "older",
                        ContentSignalType.VISUAL_ANALYSIS,
                        NOW.minusSeconds(120),
                        scores(0.6, 0.8, 0, 0, 0))));
        updater.updateCreatorEmotionalProfile(creator, List.of(
                ContentEmotionOutput.defaultImportance(
                        "newer",
                        ContentSignalType.VISUAL_ANALYSIS,
                        NOW.minusSeconds(60),
                        scores(0.9, 0.2, 0, 0, 0))));

        EmotionVector profile = creator.getEmotionalProfile().getEmotions();
        assertEquals(2, creator.getAnalysedContentCount());
        assertEquals(0.8, profile.getWeight(ProfileEmotions.JOY), 0.0001);
        assertEquals(0.4, profile.getWeight(ProfileEmotions.TRUST), 0.0001);
        assertEquals(1.2, totalWeight(profile), 0.0001);
    }

    @Test
    void rebuildCorrectsAProfileWhereTheNewestContentWasPreviouslyAppliedFirst() {
        CreatorEmotionalProfileUpdater updater = new CreatorEmotionalProfileUpdater(
                new CreatorEmotionalProfileBuilder(Clock.fixed(NOW, ZoneOffset.UTC))
        );
        EmotionalProfile existingProfile = EmotionalProfile.builder()
                .emotionalModel(CreatorEmotionalProfileBuilder.EMOTIONAL_MODEL_VERSION)
                .emotions(new EmotionVector(0, 0, 0, 0, 0, 0, 1, 0))
                .createdAt(NOW.minusSeconds(60))
                .updatedAt(NOW.minusSeconds(60))
                .build();
        Creator creator = Creator.builder()
                .name("Creator")
                .emotionalProfile(existingProfile)
                .analysedContentCount(1)
                .build();
        List<ContentEmotionOutput> chronologicalHistory = List.of(
                ContentEmotionOutput.defaultImportance(
                        "oldest",
                        ContentSignalType.VISUAL_ANALYSIS,
                        NOW.minusSeconds(120),
                        scores(1, 0, 0, 0, 0)),
                ContentEmotionOutput.defaultImportance(
                        "newest",
                        ContentSignalType.VISUAL_ANALYSIS,
                        NOW.minusSeconds(60),
                        scores(0, 0, 0, 0, 1)));

        EmotionalProfile rebuilt = updater.rebuildCreatorEmotionalProfile(
                creator,
                chronologicalHistory);

        assertSame(existingProfile, rebuilt);
        assertEquals(2, creator.getAnalysedContentCount());
        assertEquals(1.0 / 3.0, rebuilt.getEmotions().getWeight(ProfileEmotions.JOY), 0.0001);
        assertEquals(2.0 / 3.0, rebuilt.getEmotions().getWeight(ProfileEmotions.ANGER), 0.0001);
    }

    @Test
    void rebuildBuildsOneArcSegmentPerAnalysedItemNotJustTheLast() {
        CreatorEmotionalProfileUpdater updater = new CreatorEmotionalProfileUpdater(
                new CreatorEmotionalProfileBuilder(Clock.fixed(NOW, ZoneOffset.UTC))
        );
        Creator creator = Creator.builder().name("Creator").build();
        List<ContentEmotionOutput> chronologicalHistory = List.of(
                ContentEmotionOutput.defaultImportance(
                        "post-1", ContentSignalType.VISUAL_ANALYSIS, NOW.minusSeconds(180), scores(1, 0, 0, 0, 0)),
                ContentEmotionOutput.defaultImportance(
                        "post-2", ContentSignalType.VISUAL_ANALYSIS, NOW.minusSeconds(120), scores(0, 1, 0, 0, 0)),
                ContentEmotionOutput.defaultImportance(
                        "post-3", ContentSignalType.VISUAL_ANALYSIS, NOW.minusSeconds(60), scores(0, 0, 0, 0, 1)));

        EmotionalProfile rebuilt = updater.rebuildCreatorEmotionalProfile(creator, chronologicalHistory);

        // this is the regression case: before the fix, rebuild only ever kept the last item's
        // single-segment arc, so the timeline always read as "one post" no matter how many were
        // actually analysed
        List<EmotionalArcSegment> segments = rebuilt.getShift().getSegments();
        assertEquals(3, segments.size(), "rebuild must produce one arc segment per analysed item, not just the last");
        assertEquals(ProfileEmotions.JOY, segments.get(0).getDominantEmotion());
        assertEquals(ProfileEmotions.TRUST, segments.get(1).getDominantEmotion());
        assertEquals(ProfileEmotions.ANGER, segments.get(2).getDominantEmotion());
        assertEquals(0.0, segments.get(0).getStartPosition(), 0.0001);
        assertEquals(1.0, segments.get(2).getEndPosition(), 0.0001);
        assertEquals(3, creator.getAnalysedContentCount());
    }

    @Test
    void rebuildBlendsEachEmotionOnlyAcrossTheItemsThatMeasuredIt() {
        CreatorEmotionalProfileUpdater updater = new CreatorEmotionalProfileUpdater(
                new CreatorEmotionalProfileBuilder(Clock.fixed(NOW, ZoneOffset.UTC))
        );
        Creator creator = Creator.builder().name("Creator").build();
        List<ContentEmotionOutput> chronologicalHistory = List.of(
                ContentEmotionOutput.defaultImportance("complete", ContentSignalType.VISUAL_ANALYSIS,
                        NOW.minusSeconds(120), Map.of(ProfileEmotions.JOY, 0.4, ProfileEmotions.TRUST, 0.6)),
                // an audio-only reading: no trust measurement
                ContentEmotionOutput.defaultImportance("audio-only", ContentSignalType.AUDIO_ANALYSIS,
                        NOW.minusSeconds(60), Map.of(ProfileEmotions.JOY, 0.8)));

        EmotionalProfile rebuilt = updater.rebuildCreatorEmotionalProfile(creator, chronologicalHistory);

        // joy: the newer item carries 2/3 of the weight; trust keeps the only value measured
        assertEquals(0.4 / 3 + 0.8 * 2 / 3, rebuilt.getEmotions().getWeight(ProfileEmotions.JOY), 1e-9);
        assertEquals(0.6, rebuilt.getEmotions().getWeight(ProfileEmotions.TRUST), 1e-9);
        assertEquals(0.0, rebuilt.getEmotions().getWeight(ProfileEmotions.FEAR), 1e-9);
        assertEquals(2, creator.getAnalysedContentCount());
    }

    @Test
    void rebuildReplacesAnExistingMultiSegmentArcInPlaceWithoutAccumulating() {
        CreatorEmotionalProfileUpdater updater = new CreatorEmotionalProfileUpdater(
                new CreatorEmotionalProfileBuilder(Clock.fixed(NOW, ZoneOffset.UTC))
        );
        Creator creator = Creator.builder().name("Creator").build();

        // build up a real 2-segment arc the normal per-analysis way first
        updater.updateCreatorEmotionalProfile(creator, List.of(ContentEmotionOutput.defaultImportance(
                "post-1", ContentSignalType.AUDIO_ANALYSIS, NOW.minusSeconds(120), scores(0, 1, 0, 0, 0))));
        EmotionalProfile afterTwo = updater.updateCreatorEmotionalProfile(creator, List.of(ContentEmotionOutput.defaultImportance(
                "post-2", ContentSignalType.AUDIO_ANALYSIS, NOW.minusSeconds(60), scores(0, 0, 0, 0, 1))));
        EmotionalArc existingArc = afterTwo.getShift();
        assertEquals(2, existingArc.getSegments().size());

        // rebuild from a 3-item chronological history, as a real batch-failure or backfill
        // rebuild would replay
        List<ContentEmotionOutput> chronologicalHistory = List.of(
                ContentEmotionOutput.defaultImportance(
                        "post-1", ContentSignalType.AUDIO_ANALYSIS, NOW.minusSeconds(120), scores(0, 1, 0, 0, 0)),
                ContentEmotionOutput.defaultImportance(
                        "post-2", ContentSignalType.AUDIO_ANALYSIS, NOW.minusSeconds(60), scores(0, 0, 0, 0, 1)),
                ContentEmotionOutput.defaultImportance(
                        "post-3", ContentSignalType.AUDIO_ANALYSIS, NOW, scores(1, 0, 0, 0, 0)));

        EmotionalProfile rebuilt = updater.rebuildCreatorEmotionalProfile(creator, chronologicalHistory);

        assertSame(existingArc, rebuilt.getShift(),
                "rebuild should reuse the existing arc's identity so the FK to it never churns");
        assertEquals(3, rebuilt.getShift().getSegments().size(),
                "rebuild should replace segments wholesale, not accumulate on top of the old ones");
        assertEquals(3, creator.getAnalysedContentCount());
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
        // first segment's so peak/average/volatility below aren't accidentally tied. Each axis is
        // now an independent intensity (no cross-axis normalisation), so 0.5 has to be given
        // directly rather than relying on 1+1 being normalised down to 0.5 each.
        EmotionalProfile profile = updater.updateCreatorEmotionalProfile(creator, List.of(ContentEmotionOutput.defaultImportance(
                "content-2", ContentSignalType.AUDIO_ANALYSIS, NOW.plusSeconds(60), scores(0.5, 0, 0, 0, 0.5))));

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
                .emotions(new EmotionVector(1, 0, 0, 0, 0, 0, 0, 0))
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

    private static double totalWeight(EmotionVector vector) {
        return vector.getEmotionWeights()
                .values()
                .stream()
                .mapToDouble(Double::doubleValue)
                .sum();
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
