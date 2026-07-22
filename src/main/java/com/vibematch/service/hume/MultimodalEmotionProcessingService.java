package com.vibematch.service.hume;

import com.vibematch.dto.hume.HumePredictionResult;
import com.vibematch.dto.hume.HumePredictionResult.*;
import com.vibematch.dto.hume.MultimodalEmotionResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Service responsible for processing raw emotion prediction results from Hume's API
 * into a modality-aware {@link MultimodalEmotionResult}.
 * <p>
 * This is the multimodal-aware counterpart to {@link EmotionProcessingService}. Instead
 * of flattening and averaging emotion scores across all models into a single map, it
 * keeps the face, prosody, and language scores separate — averaging and sorting each
 * modality independently. This preserves per-modality granularity that downstream
 * features need, such as weighted multimodal scoring and per-modality emotion heatmaps,
 * while {@link MultimodalEmotionResult#getCombinedProfile()} can still reproduce the
 * old flat profile for backward compatibility.
 * </p>
 *
 * @author Karabo Motsileng
 * @version 1.0
 * @since 2026-06-12
 */
@Service
public class MultimodalEmotionProcessingService {

    private static final Logger log = LoggerFactory.getLogger(MultimodalEmotionProcessingService.class);

    /**
     * Collects per-frame emotion scores from all prediction results, grouped by
     * modality (face, prosody, language), then averages and sorts each modality's
     * scores independently.
     *
     * @param results raw prediction results returned by Hume's API
     * @return a {@link MultimodalEmotionResult} with one sorted emotion map per modality
     */
    public MultimodalEmotionResult buildMultimodalProfile(List<HumePredictionResult> results) {
        List<EmotionScore> faceScores = new ArrayList<>();
        List<EmotionScore> prosodyScores = new ArrayList<>();
        List<EmotionScore> languageScores = new ArrayList<>();

        if (results != null) {
            for (HumePredictionResult result : results) {
                if (result == null || result.getResults() == null || result.getResults().getPredictions() == null) continue;

                for (FilePrediction file : result.getResults().getPredictions()) {
                    if (file == null || file.getModels() == null) continue;
                    collectFromModel(file.getModels().getFace(), faceScores);
                    collectFromModel(file.getModels().getProsody(), prosodyScores);
                    collectFromModel(file.getModels().getLanguage(), languageScores);
                }
            }
        }

        Map<String, Double> face = averageAndSort(faceScores);
        Map<String, Double> prosody = averageAndSort(prosodyScores);
        Map<String, Double> language = averageAndSort(languageScores);

        log.info("Built multimodal emotion profile — face: {} dimensions, prosody: {} dimensions, " +
                        "language: {} dimensions, from {} raw scores",
                face.size(), prosody.size(), language.size(),
                faceScores.size() + prosodyScores.size() + languageScores.size());

        return MultimodalEmotionResult.builder()
                .face(face)
                .prosody(prosody)
                .language(language)
                .build();
    }

    /**
     * Averages a list of emotion scores by emotion name, then sorts the result
     * descending by value into a {@link LinkedHashMap}.
     *
     * @return emotion name → average score, sorted highest first
     */
    private Map<String, Double> averageAndSort(List<EmotionScore> scores) {
        Map<String, Double> averaged = scores.stream()
                .collect(Collectors.groupingBy(
                        EmotionScore::getName,
                        Collectors.averagingDouble(EmotionScore::getScore)
                ));

        return averaged.entrySet().stream()
                .sorted(Map.Entry.<String, Double>comparingByValue().reversed())
                .collect(Collectors.toMap(
                        Map.Entry::getKey, Map.Entry::getValue,
                        (a, b) -> a, LinkedHashMap::new));
    }

    private void collectFromModel(ModelResult model, List<EmotionScore> collector) {
        if (model == null || model.getGroupedPredictions() == null) return;
        for (GroupedPrediction group : model.getGroupedPredictions()) {
            if (group == null || group.getPredictions() == null) continue;
            for (FramePrediction frame : group.getPredictions()) {
                if (frame != null && frame.getEmotions() != null) collector.addAll(frame.getEmotions());
            }
        }
    }
}
