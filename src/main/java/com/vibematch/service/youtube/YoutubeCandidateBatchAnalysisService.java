package com.vibematch.service.youtube;

import com.vibematch.dto.youtube.YoutubeAnalysisResponse;
import com.vibematch.dto.youtube.YoutubeBatchAnalysisResponse;
import com.vibematch.model.YoutubeShortCandidate;
import com.vibematch.repository.YoutubeShortCandidateRepository;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Analyses a validated batch of Shorts for one creator in publication order.
 * <p>
 * Profile updates are order-sensitive because newer content receives the recency
 * boost. Every successful item rebuilds the creator from persisted, current-version
 * blends through the same single-video pipeline.
 * </p>
 *
 * @author Gabriel Chetty
 * @version 2.0
 * @since 2026-08-09
 */
@Service
public class YoutubeCandidateBatchAnalysisService {

    /** Upper bound aligned with the channel-sync request limit. */
    private static final int MAX_BATCH_SIZE = 100;

    /**
     * Stable publication order used for provider calls and profile weighting.
     * Provider video ID and database ID make equal timestamps deterministic.
     */
    private static final Comparator<YoutubeShortCandidate> CHRONOLOGICAL_ORDER =
            Comparator.comparing(YoutubeShortCandidate::getPublishedAt)
                    .thenComparing(YoutubeShortCandidate::getYoutubeVideoId)
                    .thenComparing(candidate -> candidate.getId().toString());

    private final YoutubeShortCandidateRepository candidateRepository;
    private final YoutubeCandidateAnalysisService candidateAnalysisService;
    private final YoutubeCreatorAnalysisLockRegistry lockRegistry;

    /**
     * Creates the batch orchestration service.
     *
     * @param candidateRepository repository used to validate and load candidates
     * @param candidateAnalysisService single-candidate analysis state machine
     * @param profileRebuildService canonical YouTube-history profile rebuilder
     * @param lockRegistry shared creator-level concurrency guard
     */
    public YoutubeCandidateBatchAnalysisService(
            YoutubeShortCandidateRepository candidateRepository,
            YoutubeCandidateAnalysisService candidateAnalysisService,
            YoutubeCreatorProfileRebuildService profileRebuildService,
            YoutubeCreatorAnalysisLockRegistry lockRegistry) {
        this.candidateRepository = candidateRepository;
        this.candidateAnalysisService = candidateAnalysisService;
        this.lockRegistry = lockRegistry;
    }

    /**
     * Validates and analyses candidates belonging to one YouTube account.
     *
     * @param requestedCandidateIds candidate identifiers in any client order
     * @return analyses ordered oldest to newest, plus the latest analysis
     * @throws IllegalArgumentException if the request is empty, oversized, or
     *         spans multiple YouTube accounts
     * @throws YoutubeCandidateNotFoundException if any requested candidate is missing
     * @throws YoutubeConflictException if a mixed-source profile cannot accept
     *         older YouTube history safely
     */
    public YoutubeBatchAnalysisResponse analyse(List<UUID> requestedCandidateIds) {
        List<UUID> candidateIds = normalizeCandidateIds(requestedCandidateIds);
        List<YoutubeShortCandidate> candidates = loadAndValidateCandidates(candidateIds);
        UUID creatorId = candidates.getFirst().getYoutubeAccount().getCreator().getId();
        return lockRegistry.withCreatorLock(
                creatorId,
                () -> analyseWithLock(candidateIds, creatorId));
    }

    /**
     * Runs the order-sensitive analysis and any required profile rebuild while the
     * creator's reentrant lock is held.
     */
    private YoutubeBatchAnalysisResponse analyseWithLock(
            List<UUID> candidateIds,
            UUID creatorId) {
        List<YoutubeShortCandidate> candidates = loadAndValidateCandidates(candidateIds);
        // Each successful completion persists every source and rebuilds current-version history.
        // Legacy aggregates are reference data, so they must not block valid backfills.
        List<YoutubeAnalysisResponse> analyses = new ArrayList<>();
        for (var candidate : candidates.stream().sorted(CHRONOLOGICAL_ORDER).toList()) {
            analyses.add(candidateAnalysisService.analyse(candidate.getId()));
        }
        YoutubeAnalysisResponse latestAnalysis = analyses.getLast();

        return new YoutubeBatchAnalysisResponse(
                analyses.size(),
                analyses,
                latestAnalysis);
    }

    /**
     * Loads every requested candidate with its account and creator, then enforces
     * the single-account batch boundary.
     */
    private List<YoutubeShortCandidate> loadAndValidateCandidates(List<UUID> candidateIds) {
        List<YoutubeShortCandidate> candidates =
                candidateRepository.findForBatchAnalysis(candidateIds);

        if (candidates.size() != candidateIds.size()) {
            Set<UUID> foundIds = candidates.stream()
                    .map(YoutubeShortCandidate::getId)
                    .collect(java.util.stream.Collectors.toSet());
            UUID missingId = candidateIds.stream()
                    .filter(id -> !foundIds.contains(id))
                    .findFirst()
                    .orElse(candidateIds.getFirst());
            throw new YoutubeCandidateNotFoundException(
                    "YouTube Short candidate not found: " + missingId);
        }

        UUID accountId = candidates.getFirst().getYoutubeAccount().getId();
        boolean oneAccount = candidates.stream()
                .allMatch(candidate -> accountId.equals(candidate.getYoutubeAccount().getId()));
        if (!oneAccount) {
            throw new IllegalArgumentException(
                    "All candidates in a batch must belong to the same YouTube account.");
        }

        return candidates;
    }

    /**
     * Validates request shape and removes duplicate identifiers without changing
     * their first-seen order.
     */
    private List<UUID> normalizeCandidateIds(List<UUID> requestedCandidateIds) {
        if (requestedCandidateIds == null || requestedCandidateIds.isEmpty()) {
            throw new IllegalArgumentException("At least one YouTube candidate is required.");
        }
        if (requestedCandidateIds.size() > MAX_BATCH_SIZE) {
            throw new IllegalArgumentException(
                    "A maximum of " + MAX_BATCH_SIZE + " YouTube candidates can be analysed at once.");
        }
        if (requestedCandidateIds.stream().anyMatch(java.util.Objects::isNull)) {
            throw new IllegalArgumentException("YouTube candidate IDs must not be null.");
        }

        return List.copyOf(new LinkedHashSet<>(requestedCandidateIds));
    }
}
