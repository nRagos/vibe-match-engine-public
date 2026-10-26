package com.vibematch.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.vibematch.model.enums.ProfileEmotions;
import jakarta.validation.constraints.AssertTrue;
import java.time.Instant;
import java.util.Arrays;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Records the latest accepted campaign suggestion independently of the final targets.
 * <p>
 * The original brief, strengths, and per-emotion reasons remain unchanged after
 * manual adjustments. The current brief supports stale-rationale detection. An AI
 * suggestion must include all eight reasons and provenance; a manual origin carries
 * no invented AI rationale. Profile values use the UI's independent 0-100 scale.
 * </p>
 *
 * @author Gabriel Chetty
 */
public record CampaignSuggestion(String origin, String brief, Map<String, Double> emotionalProfile,
        String summary, Map<String, EmotionRationale> rationales, String model, String promptVersion,
        Instant generatedAt, String currentBrief) {
    public CampaignSuggestion(String origin, String brief, Map<String, Double> emotionalProfile, String summary,
            Map<String, EmotionRationale> rationales, String model, String promptVersion, Instant generatedAt) {
        this(origin, brief, emotionalProfile, summary, rationales, model, promptVersion, generatedAt, brief);
    }
    public CampaignSuggestion {
        if (emotionalProfile != null) emotionalProfile = java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(emotionalProfile));
        if (rationales != null) rationales = java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(rationales));
    }

    public static CampaignSuggestion manual() {
        return new CampaignSuggestion("MANUAL", null, null, null, null, null, null, null);
    }

    @JsonIgnore
    @AssertTrue(message = "Supply a complete campaign suggestion with reasons for all eight emotions.")
    public boolean isValid() {
        if ("MANUAL".equals(origin)) return brief == null && emotionalProfile == null && summary == null
                && rationales == null && model == null && promptVersion == null && generatedAt == null && currentBrief == null;
        Set<String> keys = Arrays.stream(ProfileEmotions.values()).map(e -> e.name().toLowerCase(Locale.ROOT)).collect(Collectors.toSet());
        return "AI".equals(origin) && brief != null && !brief.isBlank() && brief.length() <= 1000
                && (currentBrief == null || currentBrief.length() <= 1000)
                && summary != null && !summary.isBlank() && summary.length() <= 2000
                && emotionalProfile != null && emotionalProfile.keySet().equals(keys)
                && emotionalProfile.values().stream().allMatch(v -> v != null && Double.isFinite(v) && v >= 0 && v <= 100)
                && emotionalProfile.values().stream().anyMatch(v -> v > 0)
                && rationales != null && rationales.keySet().equals(keys)
                && rationales.values().stream().allMatch(r -> r != null && r.validFor(brief))
                && model != null && !model.isBlank() && model.length() <= 200
                && promptVersion != null && !promptVersion.isBlank() && promptVersion.length() <= 200 && generatedAt != null;
    }
}
