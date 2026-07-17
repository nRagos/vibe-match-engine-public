package com.vibematch.dto;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Outbound response body for {@code GET /api/v1/creators/{id}/emotion-heatmap}.
 * <p>
 * Backs the emotion heatmap on the React creator profile page
 * ({@code react/com/vibematch/src/pages/CreatorProfilePage.jsx}). The heatmap
 * renders the twelve UI vibe axes as rows and the creator's emotional-arc
 * segments as columns, with {@code overall} providing the aggregate column.
 * All emotion values are expressed on the UI's 0–100 scale.
 * </p>
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CreatorEmotionHeatmapDTO {

    private String creatorId;
    private String creatorName;

    /** Overall arc movement (STABLE, RISING, FALLING, SPIKING, MIXED), null without an arc. */
    private String arcShape;

    /** Strongest Plutchik emotion across the arc, null without an arc. */
    private String peakEmotion;

    /** Aggregate vibe values from the creator's consolidated emotional profile. */
    @Builder.Default
    private Map<String, Double> overall = new LinkedHashMap<>();

    /** One entry per emotional-arc segment, in journey order. Empty without an arc. */
    @Builder.Default
    private List<EmotionHeatmapSegmentDTO> segments = new ArrayList<>();
}
