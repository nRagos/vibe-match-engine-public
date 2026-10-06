package com.vibematch.service.mapper;

import com.vibematch.dto.ContentEmotionOutput;
import com.vibematch.dto.imentiv.ImentivAudioEmotions;
import com.vibematch.model.enums.ContentSignalType;
import com.vibematch.model.enums.ProfileEmotions;
import com.vibematch.service.support.EmotionScoreNormalizer;

import java.time.Instant;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

/**
 * Maps Imentiv's nine audio emotions onto the project's Plutchik {@link ProfileEmotions} axes.
 * <p>
 * Six of Imentiv's emotions have a direct Plutchik counterpart and are copied across
 * unchanged: {@code happy} to {@link ProfileEmotions#JOY}, {@code angry} to
 * {@link ProfileEmotions#ANGER}, {@code sad} to {@link ProfileEmotions#SADNESS},
 * {@code fear} to {@link ProfileEmotions#FEAR}, {@code surprise} to
 * {@link ProfileEmotions#SURPRISE}, and {@code disgust} to {@link ProfileEmotions#DISGUST}.
 * </p>
 * <p>
 * {@code neutral}, {@code other}, and {@code unknown} are discarded entirely. {@code neutral}
 * represents the absence of emotional signal, not a positive reading on any Plutchik axis.
 * {@code other} and {@code unknown} are catch-all buckets for content Imentiv couldn't
 * confidently attribute to a named category; they are not semantically meaningful enough
 * to derive any specific Plutchik axis from, so mapping them anywhere would manufacture a
 * signal that isn't really there.
 * </p>
 * <p>
 * {@link ProfileEmotions#TRUST} and {@link ProfileEmotions#ANTICIPATION} both have no
 * Imentiv audio correlate and are <strong>deliberately excluded from the returned map
 * entirely</strong>, rather than being set to {@code 0.0}:
 * </p>
 * <ul>
 *     <li>Trust is a relational emotion (it describes a stance toward someone or
 *     something) that prosody alone cannot reliably measure.</li>
 *     <li>Imentiv's audio API does not return a boredom (or any other anticipation-adjacent)
 *     field to derive anticipation from. An earlier design inverted a hypothetical
 *     {@code boredom} score into anticipation, but that field does not exist in Imentiv's
 *     real response, and {@code other}/{@code unknown} are not meaningful enough to repurpose
 *     for this.</li>
 * </ul>
 * <p>
 * A {@code 0.0} reading and a missing measurement are not the same thing: audio prosody
 * genuinely cannot measure Trust or Anticipation, so writing {@code 0.0} would assert a
 * real (and wrong) "no trust"/"no anticipation" reading, which then dilutes Gemini's
 * visual measurement of those axes once both signals are aggregated. Omitting the keys
 * instead means {@link com.vibematch.service.CreatorEmotionalProfileBuilder}'s aggregation
 * only weighs signals that actually measured a given dimension, so Gemini's visual signal
 * remains the sole contributor to Trust and Anticipation.
 * </p>
 */
public class ImentivAudioEmotionMapper {

    private ImentivAudioEmotionMapper() {
    }

    /**
     * Converts Imentiv's audio emotion scores into a partial Plutchik score map.
     *
     * @param imentivEmotions Imentiv's raw audio emotion scores
     * @return map containing the six measurable {@link ProfileEmotions} axes, each clamped
     *         to {@code [0.0, 1.0]}; {@link ProfileEmotions#TRUST} and
     *         {@link ProfileEmotions#ANTICIPATION} are deliberately absent, see class javadoc
     * @throws NullPointerException if {@code imentivEmotions} is {@code null}
     */
    public static Map<ProfileEmotions, Double> toPlutchikScores(ImentivAudioEmotions imentivEmotions) {
        Objects.requireNonNull(imentivEmotions, "imentivEmotions must not be null");

        EnumMap<ProfileEmotions, Double> scores = new EnumMap<>(ProfileEmotions.class);
        scores.put(ProfileEmotions.JOY, EmotionScoreNormalizer.clamp01(imentivEmotions.happy()));
        scores.put(ProfileEmotions.ANGER, EmotionScoreNormalizer.clamp01(imentivEmotions.angry()));
        scores.put(ProfileEmotions.SADNESS, EmotionScoreNormalizer.clamp01(imentivEmotions.sad()));
        scores.put(ProfileEmotions.FEAR, EmotionScoreNormalizer.clamp01(imentivEmotions.fear()));
        scores.put(ProfileEmotions.SURPRISE, EmotionScoreNormalizer.clamp01(imentivEmotions.surprise()));
        scores.put(ProfileEmotions.DISGUST, EmotionScoreNormalizer.clamp01(imentivEmotions.disgust()));
        // TRUST and ANTICIPATION are deliberately excluded, not set to 0.0 - see class javadoc.
        // neutral, other, and unknown are deliberately not mapped anywhere either - see class javadoc.

        return scores;
    }

    /**
     * Converts Imentiv's audio emotion scores into a {@link ContentEmotionOutput} ready for
     * the creator-profile aggregation pipeline.
     *
     * @param contentId identifier of the content item the audio belongs to
     * @param imentivEmotions Imentiv's raw audio emotion scores
     * @param postedAt original publication time, or {@code null} when unavailable
     * @return audio-analysis output with importance {@code 1.0}, whose {@code emotionScores}
     *         contains only the six measurable axes (no Trust or Anticipation)
     * @throws NullPointerException if {@code contentId} or {@code imentivEmotions} is {@code null}
     */
    public static ContentEmotionOutput toAudioAnalysisOutput(
            String contentId,
            ImentivAudioEmotions imentivEmotions,
            Instant postedAt
    ) {
        return new ContentEmotionOutput(
                contentId,
                ContentSignalType.AUDIO_ANALYSIS,
                postedAt,
                toPlutchikScores(imentivEmotions),
                1.0
        );
    }
}
