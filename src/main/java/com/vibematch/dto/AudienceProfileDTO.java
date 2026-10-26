package com.vibematch.dto;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Emotional profile of a creator's audience, read from public comments on their analysed
 * Shorts. A complementary insight for exports only: it is not part of the match score or
 * the creator's own emotional profile.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AudienceProfileDTO {

    // The same eight independent emotions as the creator profile, 0-100, highest first.
    @Builder.Default
    private Map<String, Double> vibes = new LinkedHashMap<>();

    // Imentiv's raw text emotions (admiration, gratitude, ...), 0-100, highest first.
    // neutral is left out - it is the absence of emotion, not an audience reaction
    @Builder.Default
    private Map<String, Double> rawEmotions = new LinkedHashMap<>();

    private int commentCount;
    private int shortsAnalysed;
    private Instant updatedAt;
}
