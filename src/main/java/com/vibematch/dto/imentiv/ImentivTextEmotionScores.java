package com.vibematch.dto.imentiv;

import com.fasterxml.jackson.annotation.JsonCreator;
import java.util.*;

/** Provider-native scores. Unknown labels remain inside the adapter and require an explicit mapping. */
public final class ImentivTextEmotionScores extends NativeEmotionScores {
    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public ImentivTextEmotionScores(Map<String, Double> values) { super(values); }
    public ImentivTextEmotionScores(Double admiration, Double amusement, Double anger, Double annoyance, Double approval, Double caring, Double confusion, Double curiosity, Double desire, Double disappointment, Double disapproval, Double disgust, Double embarrassment, Double excitement, Double fear, Double gratitude, Double grief, Double joy, Double love, Double nervousness, Double optimism, Double pride, Double realization, Double relief, Double remorse, Double sadness, Double surprise, Double neutral) { this(known(admiration, amusement, anger, annoyance, approval, caring, confusion, curiosity, desire, disappointment, disapproval, disgust, embarrassment, excitement, fear, gratitude, grief, joy, love, nervousness, optimism, pride, realization, relief, remorse, sadness, surprise, neutral)); }
    private static Map<String, Double> known(Double admiration, Double amusement, Double anger, Double annoyance, Double approval, Double caring, Double confusion, Double curiosity, Double desire, Double disappointment, Double disapproval, Double disgust, Double embarrassment, Double excitement, Double fear, Double gratitude, Double grief, Double joy, Double love, Double nervousness, Double optimism, Double pride, Double realization, Double relief, Double remorse, Double sadness, Double surprise, Double neutral) {
        Map<String, Double> values = new LinkedHashMap<>();
        if (admiration != null) values.put("admiration", admiration);
        if (amusement != null) values.put("amusement", amusement);
        if (anger != null) values.put("anger", anger);
        if (annoyance != null) values.put("annoyance", annoyance);
        if (approval != null) values.put("approval", approval);
        if (caring != null) values.put("caring", caring);
        if (confusion != null) values.put("confusion", confusion);
        if (curiosity != null) values.put("curiosity", curiosity);
        if (desire != null) values.put("desire", desire);
        if (disappointment != null) values.put("disappointment", disappointment);
        if (disapproval != null) values.put("disapproval", disapproval);
        if (disgust != null) values.put("disgust", disgust);
        if (embarrassment != null) values.put("embarrassment", embarrassment);
        if (excitement != null) values.put("excitement", excitement);
        if (fear != null) values.put("fear", fear);
        if (gratitude != null) values.put("gratitude", gratitude);
        if (grief != null) values.put("grief", grief);
        if (joy != null) values.put("joy", joy);
        if (love != null) values.put("love", love);
        if (nervousness != null) values.put("nervousness", nervousness);
        if (optimism != null) values.put("optimism", optimism);
        if (pride != null) values.put("pride", pride);
        if (realization != null) values.put("realization", realization);
        if (relief != null) values.put("relief", relief);
        if (remorse != null) values.put("remorse", remorse);
        if (sadness != null) values.put("sadness", sadness);
        if (surprise != null) values.put("surprise", surprise);
        if (neutral != null) values.put("neutral", neutral);
        return values;
    }
    public Double admiration() { return values().get("admiration"); }
    public Double amusement() { return values().get("amusement"); }
    public Double anger() { return values().get("anger"); }
    public Double annoyance() { return values().get("annoyance"); }
    public Double approval() { return values().get("approval"); }
    public Double caring() { return values().get("caring"); }
    public Double confusion() { return values().get("confusion"); }
    public Double curiosity() { return values().get("curiosity"); }
    public Double desire() { return values().get("desire"); }
    public Double disappointment() { return values().get("disappointment"); }
    public Double disapproval() { return values().get("disapproval"); }
    public Double disgust() { return values().get("disgust"); }
    public Double embarrassment() { return values().get("embarrassment"); }
    public Double excitement() { return values().get("excitement"); }
    public Double fear() { return values().get("fear"); }
    public Double gratitude() { return values().get("gratitude"); }
    public Double grief() { return values().get("grief"); }
    public Double joy() { return values().get("joy"); }
    public Double love() { return values().get("love"); }
    public Double nervousness() { return values().get("nervousness"); }
    public Double optimism() { return values().get("optimism"); }
    public Double pride() { return values().get("pride"); }
    public Double realization() { return values().get("realization"); }
    public Double relief() { return values().get("relief"); }
    public Double remorse() { return values().get("remorse"); }
    public Double sadness() { return values().get("sadness"); }
    public Double surprise() { return values().get("surprise"); }
    public Double neutral() { return values().get("neutral"); }
}
