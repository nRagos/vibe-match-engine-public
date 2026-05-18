package com.vibematch.service.mapper;

import com.vibematch.dto.ContentEmotionOutput;
import com.vibematch.dto.gemini.ImageEmotionAnalysisResult;
import com.vibematch.dto.gemini.PlutchikScores;
import com.vibematch.dto.gemini.VideoEmotionAnalysisResult;
import com.vibematch.model.enums.ContentSignalType;
import com.vibematch.model.enums.ProfileEmotions;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

@Service
public class GeminiEmotionAnalysisMapper {

    public ContentEmotionOutput toVisualAnalysisOutput(VideoEmotionAnalysisResult analysisResult) {
        return toVisualAnalysisOutput(analysisResult, null, 1.0);
    }

    public ContentEmotionOutput toVisualAnalysisOutput(
            VideoEmotionAnalysisResult analysisResult,
            Instant postedAt
    ) {
        return toVisualAnalysisOutput(analysisResult, postedAt, 1.0);
    }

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

    public ContentEmotionOutput toVisualAnalysisOutput(ImageEmotionAnalysisResult analysisResult) {
        return toVisualAnalysisOutput(analysisResult, null, 1.0);
    }

    public ContentEmotionOutput toVisualAnalysisOutput(
            ImageEmotionAnalysisResult analysisResult,
            Instant postedAt
    ) {
        return toVisualAnalysisOutput(analysisResult, postedAt, 1.0);
    }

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
