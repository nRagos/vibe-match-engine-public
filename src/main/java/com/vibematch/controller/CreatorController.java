package com.vibematch.controller;

import com.vibematch.dto.CreatorPickerResponse;
import com.vibematch.dto.CreatorEmotionHeatmapDTO;
import com.vibematch.dto.CreatorProfileDTO;
import com.vibematch.dto.youtube.PagedResponse;
import com.vibematch.dto.youtube.YoutubeShortCandidateResponse;
import com.vibematch.service.CreatorEmotionHeatmapService;
import com.vibematch.service.CreatorQueryService;
import com.vibematch.service.youtube.YoutubeCandidateQueryService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

/**
 * REST controller exposing creator-centric views to the React UI.
 * <p>
 * Currently serves:
 * </p>
 * <ul>
 *   <li>{@code GET /api/v1/creators} — thin picker shape, for the analyse page's dropdown</li>
 *   <li>{@code GET /api/v1/creators/browse} — full card shape, for the View Creators grid</li>
 *   <li>{@code GET /api/v1/creators/{id}/emotion-heatmap} — emotions per arc segment</li>
 *   <li>{@code GET /api/v1/creators/{id}/content} — analysed shorts for the profile page</li>
 *   <li>{@code DELETE /api/v1/creators/{id}} — removes a creator and everything that hangs off them</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/v1/creators")
public class CreatorController {

    private final CreatorQueryService creatorQueryService;
    private final CreatorEmotionHeatmapService heatmapService;
    private final YoutubeCandidateQueryService candidateQueryService;

    public CreatorController(
            CreatorQueryService creatorQueryService,
            CreatorEmotionHeatmapService heatmapService,
            YoutubeCandidateQueryService candidateQueryService) {
        this.creatorQueryService = creatorQueryService;
        this.heatmapService = heatmapService;
        this.candidateQueryService = candidateQueryService;
    }

    @GetMapping("/{id}")
    public CreatorProfileDTO getCreator(@PathVariable String id) {
        return creatorQueryService.get(parseCreatorId(id));
    }

    @GetMapping
    public PagedResponse<CreatorPickerResponse> listCreators(
            @RequestParam(defaultValue = "") String query,
            @RequestParam(defaultValue = "0") int page,
             @RequestParam(defaultValue = "20") int size) {
        return creatorQueryService.list(query, page, size);
    }

    /**
     * Page of every creator in the database, for the View Creators grid.
     * <p>
     * Separate from {@code GET /api/v1/creators} on purpose: that one returns the
     * thin picker shape the analyse page's dropdown needs, this one returns the full
     * card/profile shape. Same rows, different amount of detail. {@code query}
     * filters by name, case-insensitively.
     * </p>
     */
    @GetMapping("/browse")
    public PagedResponse<CreatorProfileDTO> browseCreators(
            @RequestParam(defaultValue = "") String query,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return creatorQueryService.browse(query, page, size);
    }

    /**
     * Returns the emotion heatmap for a creator: their overall vibe values plus
     * one column per emotional-arc segment.
     *
     * @param id the creator identifier
     * @return the heatmap payload for {@code CreatorProfilePage}
     * @throws ResponseStatusException 404 if the creator does not exist
     */
    @GetMapping("/{id}/emotion-heatmap")
    public CreatorEmotionHeatmapDTO getEmotionHeatmap(@PathVariable String id) {
        UUID creatorId = parseCreatorId(id);
        return heatmapService.buildHeatmap(creatorId);
    }

    /**
     * Returns the creator's analysed shorts, newest first, for the profile page's
     * content grid.
     *
     * @param id the creator identifier
     * @param limit how many to return, capped at 50
     * @return the creator's analysed content
     * @throws ResponseStatusException 404 if the creator does not exist
     */
    @GetMapping("/{id}/content")
    public java.util.List<YoutubeShortCandidateResponse> getContent(
            @PathVariable String id,
            @RequestParam(defaultValue = "12") int limit) {
        return candidateQueryService.listForCreator(parseCreatorId(id), limit);
    }

    /**
     * Deletes a creator and everything that hangs off them: scores, YouTube Shorts
     * candidates, social accounts, and emotional profile.
     *
     * @param id the creator identifier
     * @return 204 No Content on success
     * @throws ResponseStatusException 404 if the creator does not exist
     */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteCreator(@PathVariable String id) {
        UUID creatorId = parseCreatorId(id);
        creatorQueryService.deleteCreator(creatorId);
        return ResponseEntity.noContent().build();
    }

    private UUID parseCreatorId(String id) {
        UUID creatorId;
        try {
            creatorId = UUID.fromString(id);
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Creator not found: " + id);
        }
        if (!heatmapService.creatorExists(creatorId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Creator not found: " + id);
        }
        return creatorId;
    }
}
