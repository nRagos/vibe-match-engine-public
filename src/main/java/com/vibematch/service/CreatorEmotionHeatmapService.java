package com.vibematch.service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.vibematch.dto.CreatorEmotionHeatmapDTO;
import com.vibematch.dto.EmotionHeatmapSegmentDTO;
import com.vibematch.dto.EmotionalProfileDTO;
import com.vibematch.model.Creator;
import com.vibematch.model.EmotionalArc;
import com.vibematch.model.EmotionalArcSegment;
import com.vibematch.model.EmotionalProfile;
import com.vibematch.repository.CreatorRepository;


/**
 * Builds the creator emotion heatmap payload for the React profile page.
 * <p>
 * The heatmap is a projection of data the analysis pipeline already stores:
 * the creator's consolidated {@link EmotionalProfile} supplies the aggregate
 * ("overall") column, and each {@link EmotionalArcSegment} of the profile's
 * emotional arc supplies one time-ordered column. All charts use the same eight independent Plutchik strengths.
 * </p>
 */
@Service
public class CreatorEmotionHeatmapService {

    private final CreatorRepository creatorRepository;

    public CreatorEmotionHeatmapService(CreatorRepository creatorRepository) {
        this.creatorRepository = creatorRepository;
    }

    /**
     * Reports whether a creator with the given id exists.
     */
    @Transactional(readOnly = true)
    public boolean creatorExists(UUID id) {
        return creatorRepository.existsById(id);
    }

    /**
     * Assembles the heatmap for one creator.
     * <p>
     * Creators whose AI analysis has not yet produced an emotional profile (or
     * whose profile has no arc) still get a valid response — the {@code overall}
     * map and {@code segments} list are simply empty, which the UI renders as
     * an empty state rather than an error.
     * </p>
     *
     * @param creatorId the creator identifier
     * @return the heatmap payload for the profile page
     * @throws IllegalArgumentException if the creator does not exist
     */
    @Transactional(readOnly = true)
    public CreatorEmotionHeatmapDTO buildHeatmap(UUID creatorId) {
        Creator creator = creatorRepository.findByIdWithFullGraph(creatorId)
                .orElseThrow(() -> new IllegalArgumentException("Creator not found: " + creatorId));

        EmotionalProfile profile = com.vibematch.service.support.EmotionProfiles.isCurrent(creator.getEmotionalProfile()) ? creator.getEmotionalProfile() : null;
        EmotionalArc arc = profile != null ? profile.getShift() : null;

        return CreatorEmotionHeatmapDTO.builder()
                .creatorId(creator.getId().toString())
                .creatorName(creator.getName())
                .arcShape(arc != null && arc.getArcShape() != null ? arc.getArcShape().name() : null)
                .peakEmotion(arc != null && arc.getPeakEmotion() != null ? arc.getPeakEmotion().name() : null)
                .overall(toOverallVibes(profile))
                .segments(toSegmentDTOs(arc))
                .build();
    }

    private Map<String, Double> toOverallVibes(EmotionalProfile profile) {
        if (profile == null || profile.getEmotions() == null) {
            return new LinkedHashMap<>();
        }
        return toVibeMap(EmotionalProfileDTO.fromVector(profile.getEmotions()));
    }

    private List<EmotionHeatmapSegmentDTO> toSegmentDTOs(EmotionalArc arc) {
        if (arc == null || arc.getSegments() == null) {
            return List.of();
        }
        return arc.getSegments().stream()
                .map(this::toSegmentDTO)
                .toList();
    }

    private EmotionHeatmapSegmentDTO toSegmentDTO(EmotionalArcSegment segment) {
        return EmotionHeatmapSegmentDTO.builder()
                .startPosition(segment.getStartPosition())
                .endPosition(segment.getEndPosition())
                .startSecond(segment.getStartSecond())
                .endSecond(segment.getEndSecond())
                .emotions(toVibeMap(EmotionalProfileDTO.fromVector(segment.getEmotionVector())))
                .build();
    }

    /**
     * Flattens the vibe DTO into the keyed map shape the UI iterates, keeping
     * the keys in the UI's canonical row order so the heatmap rows line up
     * across segments without client-side sorting.
     */
    private Map<String, Double> toVibeMap(EmotionalProfileDTO vibe) {
        return vibe.values();
    }
}
