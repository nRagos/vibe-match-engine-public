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
 * Adapts Imentiv audio observations through the versioned Plutchik crosswalk.
 * <p>
 * Only supported, measured audio labels contribute. Missing values remain absent,
 * and Trust and Anticipation have no audio mapping. This avoids diluting other
 * sources with synthetic zeroes when the per-emotion blend is calculated.
 * </p>
 *
 * @author Gabriel Chetty
 */
public class ImentivAudioEmotionMapper {

    private ImentivAudioEmotionMapper() {
    }

    /**
     * Converts Imentiv's audio emotion scores into a partial Plutchik score map.
     *
     * @param imentivEmotions Imentiv's raw audio emotion scores
     * @return measured, supported axes in {@code [0.0, 1.0]}; missing axes, Trust,
     *         and Anticipation remain absent
     * @throws IllegalArgumentException if a supplied native score is outside the unit range
     * @throws NullPointerException if {@code imentivEmotions} is {@code null}
     */
    public static Map<ProfileEmotions, Double> toPlutchikScores(ImentivAudioEmotions imentivEmotions) {
        Objects.requireNonNull(imentivEmotions, "imentivEmotions must not be null");

        return ImentivPlutchikMapping.audio(ImentivPlutchikMapping.nativeScores(imentivEmotions));
    }

    /**
     * Converts Imentiv's audio emotion scores into a {@link ContentEmotionOutput} ready for
     * the creator-profile aggregation pipeline.
     *
     * @param contentId identifier of the content item the audio belongs to
     * @param imentivEmotions Imentiv's raw audio emotion scores
     * @param postedAt original publication time, or {@code null} when unavailable
     * @return audio-analysis output with importance {@code 1.0}, whose {@code emotionScores}
     *         contains only supported measured axes (no Trust or Anticipation)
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
