package com.vibematch.service;

import com.vibematch.dto.ContentEmotionOutput;
import com.vibematch.dto.gemini.ImageEmotionAnalysisResult;
import com.vibematch.dto.gemini.VideoEmotionAnalysisResult;
import com.vibematch.dto.gemini.YoutubeVideoEmotionAnalysisResult;
import com.vibematch.service.mapper.GeminiEmotionAnalysisMapper;
import com.vibematch.model.Creator;
import com.vibematch.model.EmotionalProfile;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Objects;

/**
 * Facade for emotional profile workflows used by future controllers or
 * ingestion jobs.
 */
@Service
public class EmotionalProfileHandler {

    private final CreatorEmotionalProfileUpdater updater;
    private final GeminiEmotionAnalysisMapper geminiEmotionAnalysisMapper;

    @Autowired
    public EmotionalProfileHandler(
            CreatorEmotionalProfileUpdater updater,
            GeminiEmotionAnalysisMapper geminiEmotionAnalysisMapper) {
        this.updater = Objects.requireNonNull(updater, "updater must not be null");
        this.geminiEmotionAnalysisMapper = Objects.requireNonNull(
                geminiEmotionAnalysisMapper,
                "geminiEmotionAnalysisMapper must not be null");
    }

    public EmotionalProfileHandler(CreatorEmotionalProfileUpdater updater) {
        this(updater, new GeminiEmotionAnalysisMapper());
    }

    public EmotionalProfile handleCreatorContentAnalysis(
            Creator creator,
            Collection<ContentEmotionOutput> emotionOutputs) {
        return updater.updateCreatorEmotionalProfile(creator, emotionOutputs);
    }

    public EmotionalProfile handleCreatorProfileUpdate(
            Creator creator,
            Collection<ContentEmotionOutput> emotionOutputs) {
        return handleCreatorContentAnalysis(creator, emotionOutputs);
    }

    public EmotionalProfile handleGeminiVideoAnalysis(
            Creator creator,
            VideoEmotionAnalysisResult analysisResult) {
        return handleGeminiVideoAnalysis(creator, analysisResult, null);
    }

    public EmotionalProfile handleGeminiVideoAnalysis(
            Creator creator,
            VideoEmotionAnalysisResult analysisResult,
            Instant postedAt) {
        ContentEmotionOutput visualOutput = geminiEmotionAnalysisMapper.toVisualAnalysisOutput(analysisResult,
                postedAt);
        return handleCreatorContentAnalysis(creator, List.of(visualOutput));
    }

    public EmotionalProfile handleGeminiImageAnalysis(
            Creator creator,
            ImageEmotionAnalysisResult analysisResult) {
        return handleGeminiImageAnalysis(creator, analysisResult, null);
    }

    public EmotionalProfile handleGeminiImageAnalysis(
            Creator creator,
            ImageEmotionAnalysisResult analysisResult,
            Instant postedAt) {
        ContentEmotionOutput visualOutput = geminiEmotionAnalysisMapper.toVisualAnalysisOutput(analysisResult,
                postedAt);
        return handleCreatorContentAnalysis(creator, List.of(visualOutput));
    }

    public EmotionalProfile handleGeminiYoutubeVideoAnalysis(
            Creator creator,
            YoutubeVideoEmotionAnalysisResult analysisResult,
            Instant postedAt) {
        ContentEmotionOutput visualOutput =
                geminiEmotionAnalysisMapper.toVisualAnalysisOutput(analysisResult, postedAt);
        return handleCreatorContentAnalysis(creator, List.of(visualOutput));
    }
}
