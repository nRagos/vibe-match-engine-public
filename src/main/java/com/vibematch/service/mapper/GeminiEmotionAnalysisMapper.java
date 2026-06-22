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
 * @version 1.0
 * @since 2026-05-18
 */
@Service
public class GeminiEmotionAnalysisMapper {

    /**
     * Converts a video analysis result using default timestamp and importance values.
     */
    public ContentEmotionOutput toVisualAnalysisOutput(VideoEmotionAnalysisResult analysisResult) {
        return toVisualAnalysisOutput(analysisResult, null, 1.0);
    }

    /**
     * Converts a video analysis result with a supplied post timestamp.
     */
    public ContentEmotionOutput toVisualAnalysisOutput(
            VideoEmotionAnalysisResult analysisResult,
            Instant postedAt
    ) {
        return toVisualAnalysisOutput(analysisResult, postedAt, 1.0);
    }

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
     */
    public ContentEmotionOutput toVisualAnalysisOutput(ImageEmotionAnalysisResult analysisResult) {
        return toVisualAnalysisOutput(analysisResult, null, 1.0);
    }

    /**
     * Converts an image analysis result with a supplied post timestamp.
     */
    public ContentEmotionOutput toVisualAnalysisOutput(
            ImageEmotionAnalysisResult analysisResult,
            Instant postedAt
    ) {
        return toVisualAnalysisOutput(analysisResult, postedAt, 1.0);
    }

    /**
     * Converts an image analysis result into the shared profile-update input format.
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
