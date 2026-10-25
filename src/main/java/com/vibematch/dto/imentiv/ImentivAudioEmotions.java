package com.vibematch.dto.imentiv;

import com.fasterxml.jackson.annotation.JsonCreator;
import java.util.*;

/** Provider-native scores. Unknown labels remain inside the adapter and require an explicit mapping. */
public final class ImentivAudioEmotions extends NativeEmotionScores {
    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public ImentivAudioEmotions(Map<String, Double> values) { super(values); }
    public ImentivAudioEmotions(Double happy, Double sad, Double angry, Double surprise, Double fear, Double disgust, Double neutral, Double other, Double unknown) { this(known(happy, sad, angry, surprise, fear, disgust, neutral, other, unknown)); }
    private static Map<String, Double> known(Double happy, Double sad, Double angry, Double surprise, Double fear, Double disgust, Double neutral, Double other, Double unknown) {
        Map<String, Double> values = new LinkedHashMap<>();
        if (happy != null) values.put("happy", happy);
        if (sad != null) values.put("sad", sad);
        if (angry != null) values.put("angry", angry);
        if (surprise != null) values.put("surprise", surprise);
        if (fear != null) values.put("fear", fear);
        if (disgust != null) values.put("disgust", disgust);
        if (neutral != null) values.put("neutral", neutral);
        if (other != null) values.put("other", other);
        if (unknown != null) values.put("unknown", unknown);
        return values;
    }
    public Double happy() { return values().get("happy"); }
    public Double sad() { return values().get("sad"); }
    public Double angry() { return values().get("angry"); }
    public Double surprise() { return values().get("surprise"); }
    public Double fear() { return values().get("fear"); }
    public Double disgust() { return values().get("disgust"); }
    public Double neutral() { return values().get("neutral"); }
    public Double other() { return values().get("other"); }
    public Double unknown() { return values().get("unknown"); }
}
