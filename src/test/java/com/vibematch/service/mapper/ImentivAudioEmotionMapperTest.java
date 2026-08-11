package com.vibematch.service.mapper;

import com.vibematch.dto.ContentEmotionOutput;
import com.vibematch.dto.imentiv.ImentivAudioEmotions;
import com.vibematch.model.enums.ContentSignalType;
import com.vibematch.model.enums.ProfileEmotions;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class ImentivAudioEmotionMapperTest {

    private static final Instant NOW = Instant.parse("2026-05-16T00:00:00Z");

    @Test
    void toPlutchikScoresMapsDirectEmotionsUnchanged() {
        ImentivAudioEmotions emotions = new ImentivAudioEmotions(
                0.80, 0.40, 0.10, 0.50, 0.30, 0.20, 0.0, 0.0, 0.0);
        // happy, sad, angry, surprise, fear, disgust, neutral, other, unknown

        Map<ProfileEmotions, Double> scores = ImentivAudioEmotionMapper.toPlutchikScores(emotions);

        assertEquals(0.80, scores.get(ProfileEmotions.JOY), 0.0001);
        assertEquals(0.10, scores.get(ProfileEmotions.ANGER), 0.0001);
        assertEquals(0.40, scores.get(ProfileEmotions.SADNESS), 0.0001);
        assertEquals(0.30, scores.get(ProfileEmotions.FEAR), 0.0001);
        assertEquals(0.50, scores.get(ProfileEmotions.SURPRISE), 0.0001);
        assertEquals(0.20, scores.get(ProfileEmotions.DISGUST), 0.0001);
    }

    @Test
    void toPlutchikScoresOmitsAnticipationEntirely() {
        ImentivAudioEmotions emotions = new ImentivAudioEmotions(
                0.10, 0.20, 0.30, 0.40, 0.50, 0.60, 0.70, 0.80, 0.90);

        Map<ProfileEmotions, Double> scores = ImentivAudioEmotionMapper.toPlutchikScores(emotions);

        assertFalse(scores.containsKey(ProfileEmotions.ANTICIPATION),
                "Imentiv's audio response has no boredom (or other anticipation-adjacent) field to derive this "
                        + "from, so ANTICIPATION must be absent, not present as 0.0, to avoid diluting Gemini's "
                        + "visual measurement of it during aggregation");
    }

    @Test
    void toPlutchikScoresOmitsTrustEntirely() {
        ImentivAudioEmotions emotions = new ImentivAudioEmotions(
                0.10, 0.20, 0.30, 0.40, 0.50, 0.60, 0.70, 0.80, 0.90);

        Map<ProfileEmotions, Double> scores = ImentivAudioEmotionMapper.toPlutchikScores(emotions);

        assertFalse(scores.containsKey(ProfileEmotions.TRUST),
                "audio prosody cannot measure Trust, so it must be absent, not present as 0.0, to avoid diluting "
                        + "Gemini's visual measurement of it during aggregation");
    }

    @Test
    void toPlutchikScoresDiscardsNeutralOtherAndUnknown() {
        ImentivAudioEmotions withZeroDiscarded = new ImentivAudioEmotions(
                0.10, 0.20, 0.30, 0.40, 0.50, 0.60, 0.0, 0.0, 0.0);
        ImentivAudioEmotions withMaxDiscarded = new ImentivAudioEmotions(
                0.10, 0.20, 0.30, 0.40, 0.50, 0.60, 1.0, 1.0, 1.0);

        Map<ProfileEmotions, Double> scoresWithZeroDiscarded = ImentivAudioEmotionMapper.toPlutchikScores(withZeroDiscarded);
        Map<ProfileEmotions, Double> scoresWithMaxDiscarded = ImentivAudioEmotionMapper.toPlutchikScores(withMaxDiscarded);

        assertEquals(scoresWithZeroDiscarded, scoresWithMaxDiscarded,
                "changing neutral, other, or unknown must not change any mapped output");
    }

    @Test
    void toPlutchikScoresClampsAllValuesToUnitRange() {
        ImentivAudioEmotions outOfRange = new ImentivAudioEmotions(
                1.50, -0.50, 1.50, 1.50, 1.50, -0.50, 0.0, 0.0, 0.0);
        // happy, sad, angry, surprise, fear, disgust, neutral, other, unknown

        Map<ProfileEmotions, Double> scores = ImentivAudioEmotionMapper.toPlutchikScores(outOfRange);

        for (Map.Entry<ProfileEmotions, Double> entry : scores.entrySet()) {
            double value = entry.getValue();
            assertEquals(true, value >= 0.0 && value <= 1.0,
                    entry.getKey() + " must be clamped to [0.0, 1.0] but was " + value);
        }
        assertEquals(1.0, scores.get(ProfileEmotions.JOY), 0.0001);
        assertEquals(0.0, scores.get(ProfileEmotions.SADNESS), 0.0001);
        assertEquals(1.0, scores.get(ProfileEmotions.ANGER), 0.0001);
        assertEquals(0.0, scores.get(ProfileEmotions.DISGUST), 0.0001);
    }

    @Test
    void toAudioAnalysisOutputProducesAudioAnalysisSignal() {
        ImentivAudioEmotions emotions = new ImentivAudioEmotions(
                0.80, 0.40, 0.10, 0.50, 0.30, 0.20, 0.0, 0.0, 0.0);

        ContentEmotionOutput output = ImentivAudioEmotionMapper.toAudioAnalysisOutput(
                "content-1", emotions, NOW);

        assertEquals("content-1", output.contentId());
        assertEquals(ContentSignalType.AUDIO_ANALYSIS, output.signalType());
        assertEquals(NOW, output.postedAt());
        assertEquals(1.0, output.contentImportanceWeight(), 0.0001);
        assertEquals(0.80, output.emotionScores().get(ProfileEmotions.JOY), 0.0001);
        assertEquals(6, output.emotionScores().size(),
                "should contain only the six measurable axes, not Trust or Anticipation");
        assertFalse(output.emotionScores().containsKey(ProfileEmotions.TRUST));
        assertFalse(output.emotionScores().containsKey(ProfileEmotions.ANTICIPATION));
    }
}
