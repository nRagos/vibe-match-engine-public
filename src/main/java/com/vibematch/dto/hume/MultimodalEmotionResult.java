package com.vibematch.dto.hume;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Modality-aware intermediate representation of an emotion analysis result.
 * <p>
 * In the multimodal preprocessing pipeline, this DTO sits between the raw
 * {@link HumePredictionResult} returned by Hume's API and the flat
 * {@code Map<String, Double>} emotion profile previously produced by
 * {@code EmotionProcessingService.buildEmotionProfile()}. Rather than
 * immediately flattening and averaging scores across all models, it preserves
 * the per-modality granularity (face, prosody, language) that the old flat
 * profile discarded, allowing downstream consumers to reason about each
 * modality independently if needed.
 * </p>
 *
 * @author Karabo Motsileng
 * @version 1.0
 * @since 2026-06-06
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MultimodalEmotionResult {

    /** Emotion name → averaged score from the face model, sorted descending by value. */
    private Map<String, Double> face;

    /** Emotion name → averaged score from the prosody model, sorted descending by value. */
    private Map<String, Double> prosody;

    /** Emotion name → averaged score from the language model, sorted descending by value. */
    private Map<String, Double> language;

    /**
     * Merges the per-modality emotion maps into a single flat profile by
     * averaging scores across whichever modalities are present for each
     * emotion. Modalities that are {@code null} are ignored.
     * <p>
     * This replicates the behaviour of the old
     * {@code EmotionProcessingService.buildEmotionProfile()} method, ensuring
     * backward compatibility for consumers that only need a single combined
     * profile.
     * </p>
     *
     * @return emotion name → combined average score, sorted highest first
     */
    public Map<String, Double> getCombinedProfile() {
        Map<String, List<Double>> grouped = new LinkedHashMap<>();

        for (Map<String, Double> modality : List.of(
                face != null ? face : Map.<String, Double>of(),
                prosody != null ? prosody : Map.<String, Double>of(),
                language != null ? language : Map.<String, Double>of())) {
            for (Map.Entry<String, Double> entry : modality.entrySet()) {
                grouped.computeIfAbsent(entry.getKey(), k -> new ArrayList<>()).add(entry.getValue());
            }
        }

        return grouped.entrySet().stream()
                .collect(Collectors.toMap(
                        Map.Entry::getKey,
                        e -> e.getValue().stream().mapToDouble(Double::doubleValue).average().orElse(0.0)
                ))
                .entrySet().stream()
                .sorted(Map.Entry.<String, Double>comparingByValue().reversed())
                .collect(Collectors.toMap(
                        Map.Entry::getKey, Map.Entry::getValue,
                        (a, b) -> a, LinkedHashMap::new));
    }

    /**
     * Returns the names of the modalities for which this result has
     * non-null, non-empty emotion data (e.g. {@code ["face", "prosody"]}).
     *
     * @return list of available modality names, in face/prosody/language order
     */
    public List<String> getAvailableModalities() {
        List<String> modalities = new ArrayList<>();
        if (face != null && !face.isEmpty()) modalities.add("face");
        if (prosody != null && !prosody.isEmpty()) modalities.add("prosody");
        if (language != null && !language.isEmpty()) modalities.add("language");
        return modalities;
    }
}
