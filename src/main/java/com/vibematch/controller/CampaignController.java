package com.vibematch.controller;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.vibematch.dto.CampaignResponseDTO;
import com.vibematch.dto.CreateCampaignDTO;
import com.vibematch.dto.CreatorProfileDTO;
import com.vibematch.service.CampaignService;

import jakarta.validation.Valid;

/**
 * REST controller backing the React campaign-builder UI.
 * <p>
 * Exposes the three endpoints consumed by
 * {@code react/com/vibematch/src/controllers/campaignController.js}:
 * </p>
 * <ul>
 *   <li>{@code POST /api/v1/campaigns} — create a campaign</li>
 *   <li>{@code GET  /api/v1/campaigns} — list campaigns</li>
 *   <li>{@code GET  /api/v1/campaigns/{id}/creators} — shortlisted creators</li>
 * </ul>
 * <p>
 * Persistence and DTO/entity translation are delegated to {@link CampaignService}.
 * </p>
 */
@RestController
@RequestMapping("/api/v1/campaigns")
@CrossOrigin(origins = {"http://localhost:5173", "http://localhost:3000"})
public class CampaignController {

    private final CampaignService campaignService;

    public CampaignController(CampaignService campaignService) {
        this.campaignService = campaignService;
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
     * Returns every campaign.
     *
     * @return the full campaign list for {@code ViewCampaignsPage}
     */
    @GetMapping
    public List<CampaignResponseDTO> listCampaigns() {
        return campaignService.listCampaigns();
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
        UUID campaignId;
        try {
            campaignId = UUID.fromString(id);
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Campaign not found: " + id);
        }
        if (!campaignService.campaignExists(campaignId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Campaign not found: " + id);
        }
        // Matching engine not yet wired in; no creators are shortlisted until it runs.
        return List.of();
    }
}
