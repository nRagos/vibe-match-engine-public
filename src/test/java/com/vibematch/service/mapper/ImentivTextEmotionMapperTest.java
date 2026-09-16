package com.vibematch.service.mapper;

import com.vibematch.dto.ContentEmotionOutput;
import com.vibematch.dto.imentiv.ImentivTextEmotionScores;
import com.vibematch.model.enums.ContentSignalType;
import com.vibematch.model.enums.ProfileEmotions;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ImentivTextEmotionMapperTest {

    private static final Instant NOW = Instant.parse("2026-09-16T00:00:00Z");

    @Test
    void joyAggregatesAllFiveContributors() {
        // joy=0.10, amusement=0.06, excitement=0.08, love=0.04, relief=0.02
        ImentivTextEmotionScores te = allZeroExcept(v -> {
            v[17] = 0.10;  // joy
            v[1]  = 0.06;  // amusement
            v[13] = 0.08;  // excitement
            v[18] = 0.04;  // love
            v[23] = 0.02;  // relief
        });

        Map<ProfileEmotions, Double> scores = ImentivTextEmotionMapper.toPlutchikScores(te);

        assertEquals(0.30, scores.get(ProfileEmotions.JOY), 0.0001);
    }

    @Test
    void trustAggregatesAllFiveContributors() {
        // admiration=0.12, approval=0.08, caring=0.04, gratitude=0.06, love=0.10
        ImentivTextEmotionScores te = allZeroExcept(v -> {
            v[0]  = 0.12;  // admiration
            v[4]  = 0.08;  // approval
            v[5]  = 0.04;  // caring
            v[15] = 0.06;  // gratitude
            v[18] = 0.10;  // love
        });

        Map<ProfileEmotions, Double> scores = ImentivTextEmotionMapper.toPlutchikScores(te);

        assertEquals(0.40, scores.get(ProfileEmotions.TRUST), 0.0001);
    }

    @Test
    void fearAggregatesTwoContributors() {
        // fear=0.30, nervousness=0.20
        ImentivTextEmotionScores te = allZeroExcept(v -> {
            v[14] = 0.30;  // fear
            v[19] = 0.20;  // nervousness
        });

        Map<ProfileEmotions, Double> scores = ImentivTextEmotionMapper.toPlutchikScores(te);

        assertEquals(0.50, scores.get(ProfileEmotions.FEAR), 0.0001);
    }

    @Test
    void surpriseAggregatesThreeContributors() {
        // surprise=0.20, realization=0.10, confusion=0.15
        ImentivTextEmotionScores te = allZeroExcept(v -> {
            v[26] = 0.20;  // surprise
            v[22] = 0.10;  // realization
            v[6]  = 0.15;  // confusion
        });

        Map<ProfileEmotions, Double> scores = ImentivTextEmotionMapper.toPlutchikScores(te);

        assertEquals(0.45, scores.get(ProfileEmotions.SURPRISE), 0.0001);
    }

    @Test
    void sadnessAggregatesFourContributors() {
        // sadness=0.10, grief=0.15, disappointment=0.12, remorse=0.08
        ImentivTextEmotionScores te = allZeroExcept(v -> {
            v[25] = 0.10;  // sadness
            v[16] = 0.15;  // grief
            v[9]  = 0.12;  // disappointment
            v[24] = 0.08;  // remorse
        });

        Map<ProfileEmotions, Double> scores = ImentivTextEmotionMapper.toPlutchikScores(te);

        assertEquals(0.45, scores.get(ProfileEmotions.SADNESS), 0.0001);
    }

    @Test
    void disgustAggregatesThreeContributors() {
        // disgust=0.10, disapproval=0.15, annoyance=0.20
        ImentivTextEmotionScores te = allZeroExcept(v -> {
            v[11] = 0.10;  // disgust
            v[10] = 0.15;  // disapproval
            v[3]  = 0.20;  // annoyance
        });

        Map<ProfileEmotions, Double> scores = ImentivTextEmotionMapper.toPlutchikScores(te);

        assertEquals(0.45, scores.get(ProfileEmotions.DISGUST), 0.0001);
    }

    @Test
    void angerAggregatesThreeContributors() {
        // anger=0.20, annoyance=0.15, disapproval=0.10
        ImentivTextEmotionScores te = allZeroExcept(v -> {
            v[2]  = 0.20;  // anger
            v[3]  = 0.15;  // annoyance
            v[10] = 0.10;  // disapproval
        });

        Map<ProfileEmotions, Double> scores = ImentivTextEmotionMapper.toPlutchikScores(te);

        assertEquals(0.45, scores.get(ProfileEmotions.ANGER), 0.0001);
    }

    @Test
    void anticipationAggregatesFourContributors() {
        // optimism=0.15, excitement=0.10, curiosity=0.20, desire=0.05
        ImentivTextEmotionScores te = allZeroExcept(v -> {
            v[20] = 0.15;  // optimism
            v[13] = 0.10;  // excitement
            v[7]  = 0.20;  // curiosity
            v[8]  = 0.05;  // desire
        });

        Map<ProfileEmotions, Double> scores = ImentivTextEmotionMapper.toPlutchikScores(te);

        assertEquals(0.50, scores.get(ProfileEmotions.ANTICIPATION), 0.0001);
    }

    @Test
    void sharedEmotionsContributeFullValueToBothAxes() {
        // excitement=0.6 feeds both JOY and ANTICIPATION with its full value
        ImentivTextEmotionScores te = allZeroExcept(v -> {
            v[13] = 0.6;  // excitement
        });

        Map<ProfileEmotions, Double> scores = ImentivTextEmotionMapper.toPlutchikScores(te);

        assertEquals(0.60, scores.get(ProfileEmotions.JOY), 0.0001,
                "JOY = clamp(0+0+0.6+0+0) = 0.60");
        assertEquals(0.60, scores.get(ProfileEmotions.ANTICIPATION), 0.0001,
                "ANTICIPATION = clamp(0+0.6+0+0) = 0.60");
    }

    @Test
    void excludedEmotionsDoNotAffectAnyAxis() {
        // pride=1.0, embarrassment=1.0, neutral=1.0 -- all others 0
        ImentivTextEmotionScores te = allZeroExcept(v -> {
            v[21] = 1.0;  // pride
            v[12] = 1.0;  // embarrassment
            v[27] = 1.0;  // neutral
        });

        Map<ProfileEmotions, Double> scores = ImentivTextEmotionMapper.toPlutchikScores(te);

        for (ProfileEmotions emotion : ProfileEmotions.values()) {
            assertEquals(0.0, scores.get(emotion), 0.0001,
                    emotion + " should be 0.0 when only excluded emotions are set");
        }
    }

    @Test
    void allEightPluchtikAxesPresent() {
        ImentivTextEmotionScores te = allZeroExcept(v -> v[17] = 0.5);  // joy=0.5

        Map<ProfileEmotions, Double> scores = ImentivTextEmotionMapper.toPlutchikScores(te);

        assertEquals(8, scores.size(),
                "should contain all 8 Plutchik axes, including Trust and Anticipation");
        for (ProfileEmotions emotion : ProfileEmotions.values()) {
            assertTrue(scores.containsKey(emotion),
                    emotion + " must be present in the returned map");
        }
    }

    @Test
    void valuesAreClampedToUnitRange() {
        ImentivTextEmotionScores te = scores(
                1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0,
                1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0,
                1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0);

        Map<ProfileEmotions, Double> result = ImentivTextEmotionMapper.toPlutchikScores(te);

        for (Map.Entry<ProfileEmotions, Double> entry : result.entrySet()) {
            double value = entry.getValue();
            assertTrue(value >= 0.0 && value <= 1.0,
                    entry.getKey() + " must be in [0.0, 1.0] but was " + value);
        }
    }

    @Test
    void toTextAnalysisOutputSetsCorrectSignalType() {
        ImentivTextEmotionScores te = allZeroExcept(v -> {
            v[17] = 0.5;  // joy
            v[2]  = 0.3;  // anger
        });

        ContentEmotionOutput output = ImentivTextEmotionMapper.toTextAnalysisOutput(
                "content-1", te, NOW);

        assertEquals("content-1", output.contentId());
        assertEquals(ContentSignalType.CAPTION_TEXT, output.signalType());
        assertEquals(NOW, output.postedAt());
        assertEquals(1.0, output.contentImportanceWeight(), 0.0001);
        assertEquals(8, output.emotionScores().size(),
                "should contain all 8 Plutchik axes");
        for (ProfileEmotions emotion : ProfileEmotions.values()) {
            assertTrue(output.emotionScores().containsKey(emotion),
                    emotion + " must be present");
        }
    }

    // ---------------------------------------------------------------
    //  Helpers
    // ---------------------------------------------------------------

    private static ImentivTextEmotionScores scores(
            double admiration, double amusement, double anger, double annoyance,
            double approval, double caring, double confusion, double curiosity,
            double desire, double disappointment, double disapproval, double disgust,
            double embarrassment, double excitement, double fear, double gratitude,
            double grief, double joy, double love, double nervousness,
            double optimism, double pride, double realization, double relief,
            double remorse, double sadness, double surprise, double neutral) {
        return new ImentivTextEmotionScores(
                admiration, amusement, anger, annoyance, approval, caring,
                confusion, curiosity, desire, disappointment, disapproval, disgust,
                embarrassment, excitement, fear, gratitude, grief, joy, love,
                nervousness, optimism, pride, realization, relief, remorse,
                sadness, surprise, neutral);
    }

    private static ImentivTextEmotionScores allZeroExcept(java.util.function.Consumer<double[]> setter) {
        double[] vals = new double[28];
        setter.accept(vals);
        return new ImentivTextEmotionScores(
                vals[0], vals[1], vals[2], vals[3], vals[4], vals[5], vals[6],
                vals[7], vals[8], vals[9], vals[10], vals[11], vals[12], vals[13],
                vals[14], vals[15], vals[16], vals[17], vals[18], vals[19], vals[20],
                vals[21], vals[22], vals[23], vals[24], vals[25], vals[26], vals[27]);
    }
}
