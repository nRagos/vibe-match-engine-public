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
 * Outbound response body for {@code GET /api/v1/campaigns/{id}/creators}.
 * <p>
 * Field names match the frontend {@code CreatorProfileDTO}
 * ({@code react/com/vibematch/src/dto/CreatorProfileDTO.js}). The UI's
 * {@code getTopVibes()} iterates {@code emotionalProfile} entries, so it is
 * carried as an open keyed map rather than a fixed-shape object.
 * </p>
 * <p>
 * Browse responses describe the current profile and its evidence. Campaign responses
 * additionally carry a saved explanation whose inputs and coverage belong to the
 * score calculation. Missing historical metadata must remain unavailable rather
 * than being reconstructed from a newer profile.
 * </p>
 *
 * @author Gabriel Chetty
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CreatorProfileDTO {

    private EvidenceCoverage evidenceCoverage;
    private MatchExplanation matchExplanation;
    private java.time.Instant profileUpdatedAt;

    private String id;
    private String name;
    private Integer age;
    private String gender;
    private String country;

    // null when there's no real photo to point at - seeded creators get initials instead
    private String profileImageUrl;

    private double vibeMatchScore;

    // the signal behind the overall score, on the same 0-100 scale.
    // nullable so older rows without a breakdown just skip the bar in the UI
    private Double emotionalAlignmentScore;

    @Builder.Default
    private List<CreatorPlatformDTO> platforms = new ArrayList<>();

    @Builder.Default
    private Map<String, Double> emotionalProfile = new LinkedHashMap<>();

    // false when the AI pipeline hasn't profiled them yet - the card shows a badge and
    // no vibe pills, because there genuinely is nothing to show
    private boolean hasEmotionalProfile;

    // what the creator's comment sections feel, for exports. null until comments on at
    // least one analysed Short have been read. never part of the match score
    private AudienceProfileDTO audienceProfile;
    private boolean emotionRefreshRequired;
    private int contributingVideoCount;
    private long awaitingRefreshCount;
    private Map<String, Double> previousEmotionalProfile;

}
