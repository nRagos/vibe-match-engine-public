package com.vibematch.dto;

import com.vibematch.model.enums.FilterDimension;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.Set;

/**
 * Inbound request body for {@code POST /api/v1/campaigns/{id}/filter-creators}.
 * <p>
 * {@code activeDimensions} carries the toggleable filter chips the Brand Manager
 * currently has switched on in the creator-discovery UI. A {@code null} value
 * (chips not sent, or the endpoint called before any UI exists to send them)
 * is treated by the controller as "all dimensions active" rather than "none" —
 * see {@code CampaignController.filterCreators}.
 * </p>
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class FilterRequestDTO {

    private Set<FilterDimension> activeDimensions;
}
