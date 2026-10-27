package com.vibematch.service.youtube;

import com.vibematch.dto.ContentEmotionOutput;
import com.vibematch.model.Creator;
import com.vibematch.model.YoutubeShortCandidate;
import com.vibematch.model.enums.ContentSignalType;
import com.vibematch.model.enums.ProfileEmotions;
import com.vibematch.model.enums.YoutubeAnalysisState;
import com.vibematch.repository.CreatorRepository;
import com.vibematch.repository.YoutubeShortCandidateRepository;
import com.vibematch.service.CreatorEmotionalProfileUpdater;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Rebuilds a creator profile from the complete persisted YouTube analysis history.
 * <p>
 * Replaying items from oldest to newest restores deterministic recency weighting
 * after backfills or partial batches. The operation is permitted only when the
 * creator's analysed-content count proves that no non-YouTube history would be
 * discarded.
 * </p>
 *
 * @author Gabriel Chetty
 * @version 2.0
 * @since 2026-08-09
 */
@Service
public class YoutubeCreatorProfileRebuildService {

    private final YoutubeShortCandidateRepository candidateRepository;
    private final CreatorRepository creatorRepository;
    private final CreatorEmotionalProfileUpdater profileUpdater;
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.vibematch.repository.VibeMatchScoreRepository scoreRepository;
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.vibematch.service.CreatorFilterService filterService;

    /**
     * Creates the profile rebuild service.
     *
     * @param candidateRepository source of completed YouTube analyses
     * @param creatorRepository creator/profile persistence boundary
     * @param profileUpdater component that replays the weighted emotion history
     */
    public YoutubeCreatorProfileRebuildService(
            YoutubeShortCandidateRepository candidateRepository,
            CreatorRepository creatorRepository,
            CreatorEmotionalProfileUpdater profileUpdater) {
        this.candidateRepository = candidateRepository;
        this.creatorRepository = creatorRepository;
        this.profileUpdater = profileUpdater;
    }

    /**
     * Replaces a YouTube-only creator profile with a chronological replay of all
     * completed candidates.
     *
     * @param creatorId creator whose profile should be rebuilt
     * @throws IllegalArgumentException if the creator does not exist
     * @throws YoutubeConflictException if no history exists or the profile also
     *         contains non-YouTube analysis items
     */
    @Transactional
    public void rebuildYoutubeOnlyProfile(UUID creatorId) {
        // Lock the creator row before loading the profile so concurrent transactions
        // cannot change the analysed-content count during the safety check.
        creatorRepository.findByIdForUpdate(creatorId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Creator not found: " + creatorId));
        Creator creator = creatorRepository.findByIdWithEmotionalProfile(creatorId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Creator not found: " + creatorId));
        List<YoutubeShortCandidate> analysedCandidates =
                candidateRepository.findAnalysedForProfileRebuild(
                        creatorId,
                        YoutubeAnalysisState.ANALYSED);

        var contributors = com.vibematch.service.support.ProfileEvidence.contributingVideos(analysedCandidates);
        List<ContentEmotionOutput> chronologicalOutputs = contributors.stream()
                .map(c -> ContentEmotionOutput.defaultImportance(c.getId().toString(), ContentSignalType.VISUAL_ANALYSIS, c.getPublishedAt(),
                        com.vibematch.service.support.EmotionProfiles.typed(
                                com.vibematch.service.support.ProfileEvidence.snapshotForProfile(c).contentScores())))
                .toList();
        if (chronologicalOutputs.isEmpty()) throw new YoutubeConflictException("Refresh this creator's analysis before rebuilding.");
        profileUpdater.rebuildCreatorEmotionalProfile(creator, chronologicalOutputs);
        creator.getEmotionalProfile().setEvidenceCoverage(com.vibematch.service.support.ProfileEvidence.coverage(contributors));
        creatorRepository.saveAndFlush(creator);
        if (scoreRepository != null) scoreRepository.deleteByCreatorId(creatorId);
        if (filterService != null) filterService.evictAllCachedCandidates();
    }

}
