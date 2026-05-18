package com.vibematch.service.mapper;

import com.vibematch.model.enums.ProfileEmotions;
import org.springframework.stereotype.Service;

import java.util.EnumMap;
import java.util.Map;

@Service
public class HumeEmotionAnalysisMapper {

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
