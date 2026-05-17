package com.vibematch.dto.hume;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;

/**
 * Represents the detailed prediction results returned by Hume's API after processing a batch job.
 * This DTO is structured to match the nested JSON response from Hume, allowing for easy deserialization of the results.
 * It includes information about the source of the data, the predictions made by different models (face, prosody, language),
 * and the specific emotions detected in each frame of the analyzed media.
 * 
 * @author Karabo Motsileng
 * @version 1.0
 * @since 2026-05-15
 */
@Getter
@Setter
@NoArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class HumePredictionResult {

    private Source source;
    private Results results;

    @Getter @Setter @NoArgsConstructor @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Source {
        private String type;
        private String url;
    }

    @Getter @Setter @NoArgsConstructor @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Results {
        private List<FilePrediction> predictions;
        private List<Object> errors;
    }

    @Getter @Setter @NoArgsConstructor @JsonIgnoreProperties(ignoreUnknown = true)
    public static class FilePrediction {
        private String file;
        private ModelOutputs models;
    }

    @Getter @Setter @NoArgsConstructor @JsonIgnoreProperties(ignoreUnknown = true)
    public static class ModelOutputs {
        private ModelResult face;
        private ModelResult prosody;
        private ModelResult language;
    }

    @Getter @Setter @NoArgsConstructor @JsonIgnoreProperties(ignoreUnknown = true)
    public static class ModelResult {
        @JsonProperty("grouped_predictions")
        private List<GroupedPrediction> groupedPredictions;
    }

    @Getter @Setter @NoArgsConstructor @JsonIgnoreProperties(ignoreUnknown = true)
    public static class GroupedPrediction {
        private String id;
        private List<FramePrediction> predictions;
    }

    @Getter @Setter @NoArgsConstructor @JsonIgnoreProperties(ignoreUnknown = true)
    public static class FramePrediction {
        private Integer frame;
        private Object time; // I changed this from Double to Object because Hume's API returns {begin, end} when the model is prosody, but a Double timestamp for face/language.
        private List<EmotionScore> emotions;
    }

    @Getter @Setter @NoArgsConstructor @JsonIgnoreProperties(ignoreUnknown = true)
    public static class EmotionScore {
        private String name;
        private Double score;
    }
}