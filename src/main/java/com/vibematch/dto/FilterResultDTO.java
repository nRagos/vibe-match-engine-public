package com.vibematch.dto;

import com.vibematch.model.enums.FilterDimension;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Outbound response body for {@code POST /api/v1/campaigns/{id}/filter-creators}.
 * <p>
 * {@code candidateIds} follows the same convention as {@link CreatorProfileDTO#getId()}
 * and {@link CampaignResponseDTO#getId()}: entity UUIDs are exposed to the frontend
 * as strings. {@code activeDimensions} echoes back the dimensions the filter was
 * actually evaluated with (including the "all dimensions" fallback the controller
 * applies when the request omits them), so the UI can reconcile its chip state
 * with what the server used.
 * </p>
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class FilterResultDTO {

    @Builder.Default
    private List<String> candidateIds = new ArrayList<>();

    private int matchCount;

    private Set<FilterDimension> activeDimensions;
}
