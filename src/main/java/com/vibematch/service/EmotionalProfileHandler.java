package com.vibematch.service;

import com.vibematch.dto.ContentEmotionOutput;
import com.vibematch.dto.gemini.ImageEmotionAnalysisResult;
import com.vibematch.dto.gemini.VideoEmotionAnalysisResult;
import com.vibematch.dto.gemini.YoutubeVideoEmotionAnalysisResult;
import com.vibematch.service.mapper.GeminiEmotionAnalysisMapper;
import com.vibematch.model.Creator;
import com.vibematch.model.EmotionalProfile;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Objects;

/**
 * Coordinates creator emotion-analysis results with the emotional profile update pipeline.
 * <p>
 * The facade accepts either the shared {@link ContentEmotionOutput} contract or a
 * Gemini-specific video, image, or YouTube result. Gemini results are mapped into the
 * shared visual-analysis signal before the creator's aggregate profile is updated.
 * </p>
 *
 * @author Gabriel Chetty
 * @version 2.0
 * @since 2026-08-09
 */
@Service
public class EmotionalProfileHandler {

    private final CreatorEmotionalProfileUpdater updater;
    private final GeminiEmotionAnalysisMapper geminiEmotionAnalysisMapper;
    private final ImentivAudioEmotionService imentivAudioEmotionService;

    /**
     * Creates the application facade with its profile updater, Gemini mapper, and the
     * optional Imentiv audio analysis service.
     * <p>
     * {@code imentivAudioEmotionService} is optional: a {@code null} value, or one whose
     * {@link ImentivAudioEmotionService#isEnabled()} is {@code false}, causes
     * {@link #handleMultimodalYoutubeVideoAnalysis} to fall back to the Gemini-only path
     * instead of failing.
     * </p>
     *
     * @param updater service that merges analysed content into a creator profile
     * @param geminiEmotionAnalysisMapper mapper for Gemini result contracts
     * @param imentivAudioEmotionService optional Imentiv audio analysis service, or {@code null} when disabled
     * @throws NullPointerException if {@code updater} or {@code geminiEmotionAnalysisMapper} is {@code null}
     */
    @Autowired
    public EmotionalProfileHandler(
            CreatorEmotionalProfileUpdater updater,
            GeminiEmotionAnalysisMapper geminiEmotionAnalysisMapper,
            @Nullable ImentivAudioEmotionService imentivAudioEmotionService) {
        this.updater = Objects.requireNonNull(updater, "updater must not be null");
        this.geminiEmotionAnalysisMapper = Objects.requireNonNull(
                geminiEmotionAnalysisMapper,
                "geminiEmotionAnalysisMapper must not be null");
        this.imentivAudioEmotionService = imentivAudioEmotionService;
    }

    /**
     * Creates the facade without Imentiv audio analysis.
     *
     * @param updater service that merges analysed content into a creator profile
     * @param geminiEmotionAnalysisMapper mapper for Gemini result contracts
     * @throws NullPointerException if either dependency is {@code null}
     */
    public EmotionalProfileHandler(
            CreatorEmotionalProfileUpdater updater,
            GeminiEmotionAnalysisMapper geminiEmotionAnalysisMapper) {
        this(updater, geminiEmotionAnalysisMapper, null);
    }

    /**
     * Creates the facade with a default stateless Gemini mapper and no Imentiv audio analysis.
     *
     * @param updater service that merges analysed content into a creator profile
     * @throws NullPointerException if {@code updater} is {@code null}
     */
    public EmotionalProfileHandler(CreatorEmotionalProfileUpdater updater) {
        this(updater, new GeminiEmotionAnalysisMapper(), null);
    }

    /**
     * Applies one analysed creator-content item to the creator's aggregate profile.
     *
     * @param creator creator whose emotional profile is being updated
     * @param emotionOutputs analysed signals belonging to the content item
     * @return updated emotional profile assigned to the creator
     * @throws NullPointerException if {@code creator} is {@code null}
     */
    public EmotionalProfile handleCreatorContentAnalysis(
            Creator creator,
            Collection<ContentEmotionOutput> emotionOutputs) {
        return updater.updateCreatorEmotionalProfile(creator, emotionOutputs);
    }

    /**
     * Compatibility entry point for applying shared emotion outputs to a creator profile.
     *
     * @param creator creator whose emotional profile is being updated
     * @param emotionOutputs analysed signals belonging to the content item
     * @return updated emotional profile assigned to the creator
     * @throws NullPointerException if {@code creator} is {@code null}
     */
    public EmotionalProfile handleCreatorProfileUpdate(
            Creator creator,
            Collection<ContentEmotionOutput> emotionOutputs) {
        return handleCreatorContentAnalysis(creator, emotionOutputs);
    }

    /**
     * Applies sampled-video Gemini analysis when the publication time is unavailable.
     *
     * @param creator creator whose emotional profile is being updated
     * @param analysisResult Gemini frame-analysis result
     * @return updated emotional profile assigned to the creator
     * @throws NullPointerException if the creator, result, or content identifier is {@code null}
     */
    public EmotionalProfile handleGeminiVideoAnalysis(
            Creator creator,
            VideoEmotionAnalysisResult analysisResult) {
        return handleGeminiVideoAnalysis(creator, analysisResult, null);
    }

    /**
     * Maps and applies a sampled-video Gemini result as one visual content signal.
     *
     * @param creator creator whose emotional profile is being updated
     * @param analysisResult Gemini frame-analysis result
     * @param postedAt original publication time, or {@code null} when unavailable
     * @return updated emotional profile assigned to the creator
     * @throws NullPointerException if the creator, result, or content identifier is {@code null}
     */
    public EmotionalProfile handleGeminiVideoAnalysis(
            Creator creator,
            VideoEmotionAnalysisResult analysisResult,
            Instant postedAt) {
        ContentEmotionOutput visualOutput = geminiEmotionAnalysisMapper.toVisualAnalysisOutput(analysisResult,
                postedAt);
        return handleCreatorContentAnalysis(creator, List.of(visualOutput));
    }

    /**
     * Applies single-image Gemini analysis when the publication time is unavailable.
     *
     * @param creator creator whose emotional profile is being updated
     * @param analysisResult Gemini image-analysis result
     * @return updated emotional profile assigned to the creator
     * @throws NullPointerException if the creator, result, or content identifier is {@code null}
     */
    public EmotionalProfile handleGeminiImageAnalysis(
            Creator creator,
            ImageEmotionAnalysisResult analysisResult) {
        return handleGeminiImageAnalysis(creator, analysisResult, null);
    }

    /**
     * Maps and applies a single-image Gemini result as one visual content signal.
     *
     * @param creator creator whose emotional profile is being updated
     * @param analysisResult Gemini image-analysis result
     * @param postedAt original publication time, or {@code null} when unavailable
     * @return updated emotional profile assigned to the creator
     * @throws NullPointerException if the creator, result, or content identifier is {@code null}
     */
    public EmotionalProfile handleGeminiImageAnalysis(
            Creator creator,
            ImageEmotionAnalysisResult analysisResult,
            Instant postedAt) {
        ContentEmotionOutput visualOutput = geminiEmotionAnalysisMapper.toVisualAnalysisOutput(analysisResult,
                postedAt);
        return handleCreatorContentAnalysis(creator, List.of(visualOutput));
    }

    /**
     * Maps and applies a direct YouTube Gemini result as one visual content signal.
     *
     * @param creator creator whose emotional profile is being updated
     * @param analysisResult Gemini analysis of a public YouTube video
     * @param postedAt original YouTube publication time, or {@code null} when unavailable
     * @return updated emotional profile assigned to the creator
     * @throws NullPointerException if the creator, result, or content identifier is {@code null}
     */
    public EmotionalProfile handleGeminiYoutubeVideoAnalysis(
            Creator creator,
            YoutubeVideoEmotionAnalysisResult analysisResult,
            Instant postedAt) {
        ContentEmotionOutput visualOutput =
                geminiEmotionAnalysisMapper.toVisualAnalysisOutput(analysisResult, postedAt);
        return handleCreatorContentAnalysis(creator, List.of(visualOutput));
    }

    /**
     * Maps and applies a Gemini YouTube result together with an Imentiv audio signal for
     * the same content item.
     * <p>
     * Both signals share the content item's identifier, so
     * {@code CreatorEmotionalProfileBuilder}'s content grouping aggregates them together
     * using their respective {@code ContentSignalType} base weights rather than treating
     * them as two separate content items. When {@code audioOutput} is {@code null}, or the
     * Imentiv service was not supplied or is disabled, this falls back to the same
     * Gemini-only behaviour as {@link #handleGeminiYoutubeVideoAnalysis}.
     * </p>
     *
     * @param creator creator whose emotional profile is being updated
     * @param geminiResult Gemini analysis of a public YouTube video
     * @param audioOutput Imentiv audio-analysis signal for the same content item, or {@code null}
     * @param postedAt original YouTube publication time, or {@code null} when unavailable
     * @return updated emotional profile assigned to the creator
     * @throws NullPointerException if the creator, result, or content identifier is {@code null}
     */
    public EmotionalProfile handleMultimodalYoutubeVideoAnalysis(
            Creator creator,
            YoutubeVideoEmotionAnalysisResult geminiResult,
            @Nullable ContentEmotionOutput audioOutput,
            Instant postedAt) {
        if (audioOutput == null || imentivAudioEmotionService == null || !imentivAudioEmotionService.isEnabled()) {
            return handleGeminiYoutubeVideoAnalysis(creator, geminiResult, postedAt);
        }

        ContentEmotionOutput visualOutput =
                geminiEmotionAnalysisMapper.toVisualAnalysisOutput(geminiResult, postedAt);
        return handleCreatorContentAnalysis(creator, List.of(visualOutput, audioOutput));
    }

    public EmotionalProfile rebuildCreatorProfile(Creator creator, java.util.List<ContentEmotionOutput> chronological) {
        return updater.rebuildCreatorEmotionalProfile(creator, chronological);
    }
}
