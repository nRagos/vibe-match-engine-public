package com.vibematch.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.vibematch.model.EmotionVector;
import com.vibematch.model.enums.ProfileEmotions;
import jakarta.validation.constraints.*;
import lombok.*;
import java.util.LinkedHashMap;
import java.util.Map;

/** Eight independent percentages. Scaling never redistributes one emotion into another. */
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class EmotionalProfileDTO {
    @NotNull @DecimalMin("0") @DecimalMax("100")
    private Double joy;
    @NotNull @DecimalMin("0") @DecimalMax("100")
    private Double trust;
    @NotNull @DecimalMin("0") @DecimalMax("100")
    private Double fear;
    @NotNull @DecimalMin("0") @DecimalMax("100")
    private Double surprise;
    @NotNull @DecimalMin("0") @DecimalMax("100")
    private Double sadness;
    @NotNull @DecimalMin("0") @DecimalMax("100")
    private Double disgust;
    @NotNull @DecimalMin("0") @DecimalMax("100")
    private Double anger;
    @NotNull @DecimalMin("0") @DecimalMax("100")
    private Double anticipation;

    @JsonAnySetter
    public void rejectUnknown(String key, Object value) {
        throw new IllegalArgumentException("Unsupported emotion: " + key + ". Refresh the application.");
    }
    @JsonIgnore
    @AssertTrue(message = "Supply eight finite strengths from 0 to 100, with at least one above zero.")
    public boolean isValidTarget() {
        return values().values().stream().allMatch(v -> v != null && Double.isFinite(v) && v >= 0 && v <= 100)
                && values().values().stream().anyMatch(v -> v != null && v > 0);
    }
    public Map<String, Double> values() {
        Map<String, Double> result = new LinkedHashMap<>();
        result.put("joy", joy);
        result.put("trust", trust);
        result.put("fear", fear);
        result.put("surprise", surprise);
        result.put("sadness", sadness);
        result.put("disgust", disgust);
        result.put("anger", anger);
        result.put("anticipation", anticipation);
        return result;
    }
    public EmotionVector toVector() {
        if (!isValidTarget()) throw new IllegalArgumentException("Supply all eight finite strengths from 0 to 100, with at least one above zero.");
        EmotionVector vector = EmotionVector.builder().build();
        values().forEach((key, value) -> vector.setWeight(ProfileEmotions.valueOf(key.toUpperCase(java.util.Locale.ROOT)), value / 100));
        return vector;
    }
    public static EmotionalProfileDTO fromVector(EmotionVector vector) {
        return EmotionalProfileDTO.builder()
                .joy(vector == null ? 0.0 : vector.getWeight(ProfileEmotions.JOY) * 100)
                .trust(vector == null ? 0.0 : vector.getWeight(ProfileEmotions.TRUST) * 100)
                .fear(vector == null ? 0.0 : vector.getWeight(ProfileEmotions.FEAR) * 100)
                .surprise(vector == null ? 0.0 : vector.getWeight(ProfileEmotions.SURPRISE) * 100)
                .sadness(vector == null ? 0.0 : vector.getWeight(ProfileEmotions.SADNESS) * 100)
                .disgust(vector == null ? 0.0 : vector.getWeight(ProfileEmotions.DISGUST) * 100)
                .anger(vector == null ? 0.0 : vector.getWeight(ProfileEmotions.ANGER) * 100)
                .anticipation(vector == null ? 0.0 : vector.getWeight(ProfileEmotions.ANTICIPATION) * 100)
                .build();
    }
}
