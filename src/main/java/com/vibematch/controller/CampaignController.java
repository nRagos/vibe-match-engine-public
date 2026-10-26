package com.vibematch.controller;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.vibematch.dto.CampaignResponseDTO;
import com.vibematch.dto.CreateCampaignDTO;
import com.vibematch.dto.CreatorProfileDTO;
import com.vibematch.dto.FilterRequestDTO;
import com.vibematch.dto.FilterResultDTO;
import com.vibematch.dto.youtube.PagedResponse;
import com.vibematch.model.enums.FilterDimension;
import com.vibematch.service.CampaignService;
import com.vibematch.service.CreatorFilterService;
import com.vibematch.dto.SuggestVibeRequestDTO;
import com.vibematch.dto.VibeSuggestionDTO;
import com.vibematch.service.GeminiCampaignVibeSuggestionService;

import jakarta.validation.Valid;

/**
 * REST controller backing the React campaign-builder UI.
 * <p>
 * Exposes campaign creation, review, filtering, and matching endpoints consumed by
 * {@code react/com/vibematch/src/controllers/campaignController.js}:
 * </p>
 * <ul>
 * <li>{@code POST /api/v1/campaigns} — create a campaign</li>
 * <li>{@code POST /api/v1/campaigns/suggest-vibe} — suggest vibe slider weights
 * from a brief</li>
 * <li>{@code GET  /api/v1/campaigns} — list campaigns</li>
 * <li>{@code PATCH /api/v1/campaigns/{id}/emotional-profile} — review or edit targets
 * and optionally accept replacement suggestion metadata</li>
 * <li>{@code DELETE /api/v1/campaigns/{id}} — delete a campaign and everything
 * hanging off it</li>
 * <li>{@code GET  /api/v1/campaigns/{id}/creators} — shortlisted creators</li>
 * <li>{@code POST /api/v1/campaigns/{id}/match} — run matching and return the
 * shortlist</li>
 * <li>{@code POST /api/v1/campaigns/{id}/filter-creators} — creator-discovery
 * filter chips</li>
 * </ul>
 * <p>
 * Persistence and DTO/entity translation are delegated to
 * {@link CampaignService};
 * creator-discovery filtering is delegated to {@link CreatorFilterService};
 * vibe
 * suggestion is delegated to {@link GeminiCampaignVibeSuggestionService}.
 * </p>
 *
 * @author Gabriel Chetty
 */
@RestController
@RequestMapping("/api/v1/campaigns")
public class CampaignController {

    private final CampaignService campaignService;
    private final CreatorFilterService creatorFilterService;
    private final GeminiCampaignVibeSuggestionService vibeSuggestionService;

    public CampaignController(CampaignService campaignService,
            CreatorFilterService creatorFilterService,
            GeminiCampaignVibeSuggestionService vibeSuggestionService) {
        this.campaignService = campaignService;
        this.creatorFilterService = creatorFilterService;
        this.vibeSuggestionService = vibeSuggestionService;
    }

    /**
     * Creates a new campaign from the submitted brief.
     *
     * @param request the campaign brief sent by {@code NewCampaignPage}
     * @return the persisted campaign with a generated id and initial status
     */
    @PostMapping
    public ResponseEntity<CampaignResponseDTO> createCampaign(@Valid @RequestBody CreateCampaignDTO request) {
        CampaignResponseDTO created = campaignService.createCampaign(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    /**
     * Saves editable targets using the existing flat eight-emotion request shape.
     * Suggestion metadata is optional; omitted metadata preserves the saved rationale.
     *
     * @param id campaign being edited or reviewed
     * @param profile independent strengths and any accepted replacement suggestion
     * @return the saved campaign, with outdated matches removed when strengths change
     */
    @org.springframework.web.bind.annotation.PatchMapping("/{id}/emotional-profile")
    public CampaignResponseDTO reviewProfile(@PathVariable String id,
            @Valid @RequestBody com.vibematch.dto.CampaignEmotionReviewDTO profile) {
        return campaignService.reviewEmotionalProfile(parseCampaignId(id), profile);
    }

    /**
     * Suggests editable strengths with a summary and reasons for all eight emotions.
     * This advisory request does not save the campaign or replace its accepted rationale.
     *
     * @param request the brief typed on "Dial in the feeling"
     * @return suggested targets, per-emotion reasons, and generation provenance
     */
    @PostMapping("/suggest-vibe")
    public VibeSuggestionDTO suggestVibe(@Valid @RequestBody SuggestVibeRequestDTO request) {
        return vibeSuggestionService.suggest(request.getDescription());
    }

    @org.springframework.web.bind.annotation.ExceptionHandler(com.vibematch.service.exception.SuggestionException.class)
    public org.springframework.http.ProblemDetail suggestionFailure(com.vibematch.service.exception.SuggestionException ex) {
        var problem = org.springframework.http.ProblemDetail.forStatusAndDetail(ex.status, ex.getMessage());
        problem.setProperty("code", ex.code);
        return problem;
    }

    /**
     * Returns one page of campaigns, newest first.
     *
     * @param query filters to campaigns whose name contains this text, case-insensitively
     * @param page zero-based page number
     * @param size rows per page, clamped to 1..100 by the service
     * @return the requested slice plus paging totals for {@code ViewCampaignsPage}
     */
    @GetMapping
    public PagedResponse<CampaignResponseDTO> listCampaigns(
            @RequestParam(defaultValue = "") String query,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return campaignService.listCampaigns(query, page, size);
    }

    /**
     * Deletes a campaign and its scores, requirements and target profile.
     *
     * @param id the campaign identifier
     * @return 204 No Content on success
     * @throws ResponseStatusException 404 if the campaign does not exist
     */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteCampaign(@PathVariable String id) {
        UUID campaignId = parseCampaignId(id);
        campaignService.deleteCampaign(campaignId);
        return ResponseEntity.noContent().build();
    }

    /**
     * Returns the creators shortlisted for a given campaign.
     *
     * @param id the campaign identifier
     * @return the matched creators for {@code CreatorShortlistPage}
     * @throws ResponseStatusException 404 if the campaign does not exist
     */
    @GetMapping("/{id}/creators")
    public List<CreatorProfileDTO> listCreatorsForCampaign(@PathVariable String id) {
        UUID campaignId = parseCampaignId(id);
        return campaignService.listQualifiedCreators(campaignId);
    }

    /**
     * Runs matching for an approved campaign and returns the resulting shortlist.
     *
     * @param id the campaign identifier
     * @return creators whose saved vibe-match score meets the campaign threshold
     */
    @PostMapping("/{id}/match")
    public List<CreatorProfileDTO> runMatchingForCampaign(@PathVariable String id) {
        UUID campaignId = parseCampaignId(id);
        try {
            return campaignService.runMatching(campaignId);
        } catch (IllegalStateException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, ex.getMessage(), ex);
        }
    }

    /**
     * Filters creators against a campaign's requirements and the caller's chosen
     * toggleable dimensions.
     * <p>
     * A missing or {@code null} {@code activeDimensions} in the request is treated
     * as "all dimensions active" rather than "none" — an omitted filter payload
     * should not silently widen the shortlist back to every platform-eligible
     * creator.
     * </p>
     *
     * @param id      the campaign identifier
     * @param request the toggleable filter dimensions currently enabled
     * @return the matching creator IDs, the count, and the dimensions actually
     *         applied
     * @throws ResponseStatusException 404 if the campaign does not exist
     */
    @PostMapping("/{id}/filter-creators")
    public FilterResultDTO filterCreators(@PathVariable String id, @RequestBody FilterRequestDTO request) {
        UUID campaignId = parseCampaignId(id);
        Set<FilterDimension> activeDimensions = request.getActiveDimensions() != null
                ? request.getActiveDimensions()
                : EnumSet.allOf(FilterDimension.class);

        List<String> candidateIds = creatorFilterService.filter(campaignId, activeDimensions).stream()
                .map(UUID::toString)
                .toList();

        return FilterResultDTO.builder()
                .candidateIds(candidateIds)
                .matchCount(candidateIds.size())
                .activeDimensions(activeDimensions)
                .build();
    }

    private UUID parseCampaignId(String id) {
        UUID campaignId;
        try {
            campaignId = UUID.fromString(id);
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Campaign not found: " + id);
        }
        if (!campaignService.campaignExists(campaignId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Campaign not found: " + id);
        }
        return campaignId;
    }
}
