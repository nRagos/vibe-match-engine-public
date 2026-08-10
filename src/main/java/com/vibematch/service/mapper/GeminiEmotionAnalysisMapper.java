package com.vibematch.service.mapper;

import com.vibematch.dto.ContentEmotionOutput;
import com.vibematch.dto.gemini.ImageEmotionAnalysisResult;
import com.vibematch.dto.gemini.PlutchikScores;
import com.vibematch.dto.gemini.VideoEmotionAnalysisResult;
import com.vibematch.dto.gemini.YoutubeVideoEmotionAnalysisResult;
import com.vibematch.model.enums.ContentSignalType;
import com.vibematch.model.enums.ProfileEmotions;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

/**
 * Maps Gemini visual-analysis DTOs into the shared content emotion contract.
 * <p>
 * Gemini already returns Plutchik-aligned scores, so this mapper primarily clamps
 * the values, copies metadata, and packages the result as a
 * {@link ContentEmotionOutput} for the profile update pipeline.
 * </p>
 *
 * @author Karabo Motsileng
 * @author Gabriel Chetty
 * @version 2.0
 * @since 2026-08-09
 */
@Service
public class GeminiEmotionAnalysisMapper {

    /**
     * Converts a video analysis result using default timestamp and importance values.
     *
     * @param analysisResult Gemini analysis of sampled video frames
     * @return shared visual-analysis output with no post timestamp and importance {@code 1.0}
     * @throws NullPointerException if the result or its content identifier is {@code null}
     */
    public ContentEmotionOutput toVisualAnalysisOutput(VideoEmotionAnalysisResult analysisResult) {
        return toVisualAnalysisOutput(analysisResult, null, 1.0);
    }

    /**
     * Converts a video analysis result with a supplied post timestamp.
     *
     * @param analysisResult Gemini analysis of sampled video frames
     * @param postedAt original publication time, or {@code null} when unavailable
     * @return shared visual-analysis output with importance {@code 1.0}
     * @throws NullPointerException if the result or its content identifier is {@code null}
     */
    public ContentEmotionOutput toVisualAnalysisOutput(
            VideoEmotionAnalysisResult analysisResult,
            Instant postedAt
    ) {
        return toVisualAnalysisOutput(analysisResult, postedAt, 1.0);
    }

    /**
     * Converts a direct YouTube URL analysis into the shared profile-update input format.
     * <p>
     * YouTube analyses enter the visual signal channel with the default content
     * importance because the candidate workflow does not supply a separate weight.
     * </p>
     *
     * @param analysisResult Gemini analysis of a public YouTube video
     * @param postedAt original YouTube publication time, or {@code null} when unavailable
     * @return shared visual-analysis output with importance {@code 1.0}
     * @throws NullPointerException if the result or its content identifier is {@code null}
     */
    public ContentEmotionOutput toVisualAnalysisOutput(
            YoutubeVideoEmotionAnalysisResult analysisResult,
            Instant postedAt
    ) {
        Objects.requireNonNull(analysisResult, "analysisResult must not be null");
        Objects.requireNonNull(analysisResult.contentId(), "analysisResult.contentId must not be null");

        return new ContentEmotionOutput(
                analysisResult.contentId().toString(),
                ContentSignalType.VISUAL_ANALYSIS,
                postedAt,
                toEmotionScores(analysisResult.aggregateScores()),
                1.0);
    }

    /**
     * Converts a video analysis result into the shared profile-update input format.
     *
     * @param analysisResult Gemini analysis of sampled video frames
     * @param postedAt original publication time, or {@code null} when unavailable
     * @param contentImportanceWeight non-negative weighting applied during profile aggregation
     * @return shared visual-analysis output containing mapped Plutchik scores
     * @throws NullPointerException if the result or its content identifier is {@code null}
     * @throws IllegalArgumentException if {@code contentImportanceWeight} is invalid
     */
    public ContentEmotionOutput toVisualAnalysisOutput(
            VideoEmotionAnalysisResult analysisResult,
            Instant postedAt,
            double contentImportanceWeight
    ) {
        Objects.requireNonNull(analysisResult, "analysisResult must not be null");
        Objects.requireNonNull(analysisResult.contentId(), "analysisResult.contentId must not be null");

        return new ContentEmotionOutput(
                analysisResult.contentId().toString(),
                ContentSignalType.VISUAL_ANALYSIS,
                postedAt,
                toEmotionScores(analysisResult.aggregateScores()),
                contentImportanceWeight
        );
    }

    /**
     * Converts an image analysis result using default timestamp and importance values.
     *
     * @param analysisResult Gemini analysis of one creator image
     * @return shared visual-analysis output with no post timestamp and importance {@code 1.0}
     * @throws NullPointerException if the result or its content identifier is {@code null}
     */
    public ContentEmotionOutput toVisualAnalysisOutput(ImageEmotionAnalysisResult analysisResult) {
        return toVisualAnalysisOutput(analysisResult, null, 1.0);
    }

    /**
     * Converts an image analysis result with a supplied post timestamp.
     *
     * @param analysisResult Gemini analysis of one creator image
     * @param postedAt original publication time, or {@code null} when unavailable
     * @return shared visual-analysis output with importance {@code 1.0}
     * @throws NullPointerException if the result or its content identifier is {@code null}
     */
    public ContentEmotionOutput toVisualAnalysisOutput(
            ImageEmotionAnalysisResult analysisResult,
            Instant postedAt
    ) {
        return toVisualAnalysisOutput(analysisResult, postedAt, 1.0);
    }

    /**
     * Converts an image analysis result into the shared profile-update input format.
     *
     * @param analysisResult Gemini analysis of one creator image
     * @param postedAt original publication time, or {@code null} when unavailable
     * @param contentImportanceWeight non-negative weighting applied during profile aggregation
     * @return shared visual-analysis output containing mapped Plutchik scores
     * @throws NullPointerException if the result or its content identifier is {@code null}
     * @throws IllegalArgumentException if {@code contentImportanceWeight} is invalid
     */
    public ContentEmotionOutput toVisualAnalysisOutput(
            ImageEmotionAnalysisResult analysisResult,
            Instant postedAt,
            double contentImportanceWeight
    ) {
        Objects.requireNonNull(analysisResult, "analysisResult must not be null");
        Objects.requireNonNull(analysisResult.contentId(), "analysisResult.contentId must not be null");

        return new ContentEmotionOutput(
                analysisResult.contentId().toString(),
                ContentSignalType.VISUAL_ANALYSIS,
                postedAt,
                toEmotionScores(analysisResult.scores()),
                contentImportanceWeight
        );
    }

    /**
     * Converts Plutchik score DTO values into the ProfileEmotions enum map.
     * <p>
     * A missing vector becomes a complete zero-valued map, and supplied values are
     * clamped before the enum keys are populated.
     * </p>
     *
     * @param scores Gemini score vector, which may be {@code null}
     * @return complete map containing every {@link ProfileEmotions} axis
     */
    public Map<ProfileEmotions, Double> toEmotionScores(PlutchikScores scores) {
        PlutchikScores safeScores = scores == null
                ? new PlutchikScores(0, 0, 0, 0, 0, 0, 0, 0)
                : scores.clamp();

        EnumMap<ProfileEmotions, Double> emotionScores = new EnumMap<>(ProfileEmotions.class);
        emotionScores.put(ProfileEmotions.JOY, safeScores.joy());
        emotionScores.put(ProfileEmotions.TRUST, safeScores.trust());
        emotionScores.put(ProfileEmotions.FEAR, safeScores.fear());
        emotionScores.put(ProfileEmotions.SURPRISE, safeScores.surprise());
        emotionScores.put(ProfileEmotions.SADNESS, safeScores.sadness());
        emotionScores.put(ProfileEmotions.DISGUST, safeScores.disgust());
        emotionScores.put(ProfileEmotions.ANGER, safeScores.anger());
        emotionScores.put(ProfileEmotions.ANTICIPATION, safeScores.anticipation());
        return emotionScores;
    }
}
