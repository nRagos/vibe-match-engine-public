package com.vibematch.service.mapper;

import com.vibematch.model.enums.ProfileEmotions;
import org.springframework.stereotype.Service;

import java.util.EnumMap;
import java.util.Map;

/**
 * Maps Hume's fine-grained emotion labels onto VibeMatch's Plutchik emotion axes.
 * <p>
 * Hume returns a broader emotion vocabulary than the matching engine uses. This
 * mapper groups related Hume labels and averages the available scores into the
 * eight {@link ProfileEmotions} used by creator and campaign emotional profiles.
 * </p>
 *
 * @author Karabo Motsileng
 * @version 1.0
 * @since 2026-05-18
 */
@Service
public class HumeEmotionAnalysisMapper {

    /**
     * Converts raw Hume emotion-name scores to Plutchik-axis scores.
     *
     * @param humeScores map keyed by Hume emotion label
     * @return a complete map containing all ProfileEmotions values
     */
    public Map<ProfileEmotions, Double> toPlutchikScores(Map<String, Double> humeScores) {
        EnumMap<ProfileEmotions, Double> mapped = new EnumMap<>(ProfileEmotions.class);
        for (ProfileEmotions emotion : ProfileEmotions.values()) {
            mapped.put(emotion, 0.0);
        }
        if (humeScores == null || humeScores.isEmpty()) {
            return mapped;
        }

        putAverage(mapped, ProfileEmotions.JOY, humeScores, "Joy", "Amusement", "Ecstasy", "Contentment",
                "Satisfaction", "Relief", "Triumph");
        putAverage(mapped, ProfileEmotions.TRUST, humeScores, "Admiration", "Adoration", "Love", "Sympathy",
                "Calmness", "Pride");
        putAverage(mapped, ProfileEmotions.ANTICIPATION, humeScores, "Interest", "Excitement", "Desire",
                "Craving", "Determination", "Concentration");
        putAverage(mapped, ProfileEmotions.SURPRISE, humeScores, "Surprise (positive)", "Surprise (negative)",
                "Awe", "Realization", "Confusion");
        putAverage(mapped, ProfileEmotions.FEAR, humeScores, "Fear", "Anxiety", "Horror", "Doubt", "Distress");
        putAverage(mapped, ProfileEmotions.SADNESS, humeScores, "Sadness", "Disappointment", "Nostalgia",
                "Pain", "Guilt", "Shame");
        putAverage(mapped, ProfileEmotions.ANGER, humeScores, "Anger", "Contempt", "Envy", "Determination");
        putAverage(mapped, ProfileEmotions.DISGUST, humeScores, "Disgust", "Contempt");

        return mapped;
    }

    /**
     * Averages the available Hume source scores for one target Plutchik emotion.
     */
    private void putAverage(
            EnumMap<ProfileEmotions, Double> mapped,
            ProfileEmotions target,
            Map<String, Double> humeScores,
            String... sourceNames
    ) {
        double total = 0.0;
        int count = 0;
        for (String sourceName : sourceNames) {
            Double score = humeScores.get(sourceName);
            if (score != null) {
                total += Math.max(0.0, score);
                count++;
            }
        }
        mapped.put(target, count == 0 ? 0.0 : total / count);
    }
}
