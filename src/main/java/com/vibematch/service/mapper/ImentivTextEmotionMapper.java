package com.vibematch.service.mapper;

import com.vibematch.dto.ContentEmotionOutput;
import com.vibematch.dto.imentiv.ImentivTextEmotionScores;
import com.vibematch.model.enums.ContentSignalType;
import com.vibematch.model.enums.ProfileEmotions;

import java.time.Instant;
import java.util.Map;
import java.util.Objects;

/** Maps native text observations through the versioned conservative eight-axis crosswalk. */
public class ImentivTextEmotionMapper {

    private ImentivTextEmotionMapper() {
    }

    /**
     * Maps one native text observation into measured canonical dimensions.
     *
     * @param te one Imentiv text observation
     * @return sparse map of measured {@link ProfileEmotions} axes, each clamped
     *         to {@code [0.0, 1.0]}
     * @throws NullPointerException if {@code te} is {@code null}
     */
    public static Map<ProfileEmotions, Double> toPlutchikScores(ImentivTextEmotionScores te) {
        Objects.requireNonNull(te, "te must not be null");

        return ImentivPlutchikMapping.text(ImentivPlutchikMapping.nativeScores(te));
    }

    /**
     * Converts Imentiv's text emotion scores into a {@link ContentEmotionOutput} ready for
     * the creator-profile aggregation pipeline.
     *
     * @param contentId identifier of the content item the text belongs to
     * @param emotions  one Imentiv text observation
     * @param postedAt  original publication time, or {@code null} when unavailable
     * @return text-analysis output with importance {@code 1.0}, whose {@code emotionScores}
     *         contains only measured Plutchik axes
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

}
