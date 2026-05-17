package com.vibematch.service.hume;

import com.vibematch.dto.hume.HumePredictionResult;
import com.vibematch.dto.hume.HumePredictionResult.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Service responsible for processing raw emotion prediction results from Hume's API.
 * <p>
 * It provides functionality to flatten and average emotion scores across all frames and models,
 * resulting in a single emotion profile that represents the overall emotional content of the analyzed media.
 * This service abstracts away the complexity of dealing with multiple models and frames, allowing other
 * components to work with a simplified emotion profile.
 * </p>
 *
 * @author Karabo Motsileng
 * @version 1.0
 * @since 2026-05-16
 */
@Service
public class EmotionProcessingService {

    private static final Logger log = LoggerFactory.getLogger(EmotionProcessingService.class);

    /**
     * Flattens all per-frame emotion scores from all models across all
     * prediction results, then averages by emotion name.
     *
     * @return emotion name → average score, sorted highest first
     */
    public Map<String, Double> buildEmotionProfile(List<HumePredictionResult> results) {
        List<EmotionScore> allScores = new ArrayList<>();

        for (HumePredictionResult result : results) {
            if (result.getResults() == null || result.getResults().getPredictions() == null) continue;

            for (FilePrediction file : result.getResults().getPredictions()) {
                if (file.getModels() == null) continue;
                collectFromModel(file.getModels().getFace(), allScores);
                collectFromModel(file.getModels().getProsody(), allScores);
                collectFromModel(file.getModels().getLanguage(), allScores);
            }
        }

        Map<String, Double> averaged = allScores.stream()
                .collect(Collectors.groupingBy(
                        EmotionScore::getName,
                        Collectors.averagingDouble(EmotionScore::getScore)
                ));

        log.info("Built emotion profile with {} dimensions from {} raw scores",
                averaged.size(), allScores.size());

        return averaged.entrySet().stream()
                .sorted(Map.Entry.<String, Double>comparingByValue().reversed())
                .collect(Collectors.toMap(
                        Map.Entry::getKey, Map.Entry::getValue,
                        (a, b) -> a, LinkedHashMap::new));
    }

    private void collectFromModel(ModelResult model, List<EmotionScore> collector) {
        if (model == null || model.getGroupedPredictions() == null) return;
        for (GroupedPrediction group : model.getGroupedPredictions()) {
            if (group.getPredictions() == null) continue;
            for (FramePrediction frame : group.getPredictions()) {
                if (frame.getEmotions() != null) collector.addAll(frame.getEmotions());
            }
        }
    }
}
