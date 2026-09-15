package com.vibematch.service.mapper;

import com.vibematch.dto.ContentEmotionOutput;
import com.vibematch.dto.imentiv.ImentivTextEmotionScores;
import com.vibematch.model.enums.ContentSignalType;
import com.vibematch.model.enums.ProfileEmotions;

import java.time.Instant;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

/**
 * Maps Imentiv's 28 text emotions onto the project's eight Plutchik {@link ProfileEmotions} axes.
 * <p>
 * Unlike the audio mapper, which can only measure six axes (audio prosody has no correlate
 * for Trust or Anticipation), the text API's richer vocabulary of 28 emotions provides
 * enough signal to populate all eight Plutchik dimensions.
 * </p>
 * <p>
 * Each compound Imentiv emotion contributes its full value to every Plutchik axis it
 * genuinely feeds. Shared emotions (e.g. {@code excitement} feeds both JOY and
 * ANTICIPATION, {@code annoyance} feeds both DISGUST and ANGER) are not split; they
 * contribute their full intensity to each axis independently.
 * </p>
 * <p>
 * Contributions are <strong>summed and clamped</strong> rather than averaged. A zero
 * from a pathway that did not fire represents the absence of signal, not the presence
 * of counter-evidence. Averaging would dilute genuine signal from pathways that did
 * fire. Clamping to {@code 1.0} provides a natural ceiling when multiple pathways
 * reinforce each other.
 * </p>
 * <p>
 * The mapping table:
 * </p>
 * <ul>
 *     <li><b>JOY</b>          &larr; joy, amusement, excitement, love, relief</li>
 *     <li><b>TRUST</b>        &larr; admiration, approval, caring, gratitude, love</li>
 *     <li><b>FEAR</b>         &larr; fear, nervousness</li>
 *     <li><b>SURPRISE</b>     &larr; surprise, realization, confusion</li>
 *     <li><b>SADNESS</b>      &larr; sadness, grief, disappointment, remorse</li>
 *     <li><b>DISGUST</b>      &larr; disgust, disapproval, annoyance</li>
 *     <li><b>ANGER</b>        &larr; anger, annoyance, disapproval</li>
 *     <li><b>ANTICIPATION</b> &larr; optimism, excitement, curiosity, desire</li>
 * </ul>
 * <p>
 * Three emotions are deliberately excluded from the mapping:
 * </p>
 * <ul>
 *     <li>{@code pride} is self-directed and does not cleanly fit a single Plutchik primary.</li>
 *     <li>{@code embarrassment} is a complex social emotion without a clear Plutchik primary.</li>
 *     <li>{@code neutral} represents the absence of emotional signal, not a positive reading
 *         on any Plutchik axis.</li>
 * </ul>
 */
public class ImentivTextEmotionMapper {

    private ImentivTextEmotionMapper() {
    }

    /**
     * Converts Imentiv's 28 text emotion scores into a full Plutchik score map.
     *
     * @param te Imentiv's averaged text emotion scores
     * @return map containing all eight {@link ProfileEmotions} axes, each clamped
     *         to {@code [0.0, 1.0]}
     * @throws NullPointerException if {@code te} is {@code null}
     */
    public static Map<ProfileEmotions, Double> toPlutchikScores(ImentivTextEmotionScores te) {
        Objects.requireNonNull(te, "te must not be null");

        EnumMap<ProfileEmotions, Double> scores = new EnumMap<>(ProfileEmotions.class);
        scores.put(ProfileEmotions.JOY,          clamp(te.joy() + te.amusement() + te.excitement() + te.love() + te.relief()));
        scores.put(ProfileEmotions.TRUST,        clamp(te.admiration() + te.approval() + te.caring() + te.gratitude() + te.love()));
        scores.put(ProfileEmotions.FEAR,         clamp(te.fear() + te.nervousness()));
        scores.put(ProfileEmotions.SURPRISE,     clamp(te.surprise() + te.realization() + te.confusion()));
        scores.put(ProfileEmotions.SADNESS,      clamp(te.sadness() + te.grief() + te.disappointment() + te.remorse()));
        scores.put(ProfileEmotions.DISGUST,      clamp(te.disgust() + te.disapproval() + te.annoyance()));
        scores.put(ProfileEmotions.ANGER,        clamp(te.anger() + te.annoyance() + te.disapproval()));
        scores.put(ProfileEmotions.ANTICIPATION, clamp(te.optimism() + te.excitement() + te.curiosity() + te.desire()));

        return scores;
    }

    /**
     * Converts Imentiv's text emotion scores into a {@link ContentEmotionOutput} ready for
     * the creator-profile aggregation pipeline.
     *
     * @param contentId identifier of the content item the text belongs to
     * @param emotions  Imentiv's averaged text emotion scores
     * @param postedAt  original publication time, or {@code null} when unavailable
     * @return text-analysis output with importance {@code 1.0}, whose {@code emotionScores}
     *         contains all eight Plutchik axes
     * @throws NullPointerException if {@code contentId} or {@code emotions} is {@code null}
     */
    public static ContentEmotionOutput toTextAnalysisOutput(
            String contentId,
            ImentivTextEmotionScores emotions,
            Instant postedAt
    ) {
        return new ContentEmotionOutput(
                contentId,
                ContentSignalType.CAPTION_TEXT,
                postedAt,
                toPlutchikScores(emotions),
                1.0
        );
    }

    private static double clamp(double v) {
        return Math.max(0.0, Math.min(1.0, v));
    }
}
