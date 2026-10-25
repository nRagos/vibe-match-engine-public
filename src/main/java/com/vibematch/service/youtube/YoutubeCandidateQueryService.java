package com.vibematch.service.youtube;

import com.vibematch.dto.youtube.PagedResponse;
import com.vibematch.dto.youtube.YoutubeShortCandidateResponse;
import com.vibematch.model.YoutubeShortCandidate;
import com.vibematch.model.enums.YoutubeAnalysisState;
import com.vibematch.model.enums.YoutubeShortConfidence;
import com.vibematch.repository.YoutubeShortCandidateRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * Read-only query service for persisted YouTube Shorts candidates.
 * <p>
 * Entity graphs remain inside the transaction boundary and are mapped to stable
 * response records before control returns to the web layer.
 * </p>
 *
 * @author Gabriel Chetty
 * @version 2.0
 * @since 2026-08-09
 */
@Service
public class YoutubeCandidateQueryService {

    private final YoutubeShortCandidateRepository candidateRepository;

    /**
     * Creates the candidate query service.
     *
     * @param candidateRepository source of candidate and analysis data
     */
    public YoutubeCandidateQueryService(YoutubeShortCandidateRepository candidateRepository) {
        this.candidateRepository = candidateRepository;
    }

    /**
     * Lists an account's candidates at or above a confidence threshold, newest first.
     * Page and size values are constrained to safe API bounds.
     *
     * @param accountId YouTube account whose candidates should be listed
     * @param minimumConfidence lowest confidence included in the result
     * @param page zero-based page index
     * @param size requested page size, clamped to {@code 1..100}
     * @return page metadata and mapped candidate summaries
     */
    @Transactional(readOnly = true)
    public PagedResponse<YoutubeShortCandidateResponse> list(
            UUID accountId,
            YoutubeShortConfidence minimumConfidence,
            int page,
            int size) {
        List<YoutubeShortConfidence> confidences = switch (minimumConfidence) {
            case HIGH -> List.of(YoutubeShortConfidence.HIGH);
            case MEDIUM -> List.of(YoutubeShortConfidence.HIGH, YoutubeShortConfidence.MEDIUM);
            case LOW -> List.of(
                    YoutubeShortConfidence.HIGH,
                    YoutubeShortConfidence.MEDIUM,
                    YoutubeShortConfidence.LOW);
        };

        Page<YoutubeShortCandidateResponse> result = candidateRepository
                .findByYoutubeAccountIdAndConfidenceIn(
                        accountId,
                        confidences,
                        PageRequest.of(
                                Math.max(0, page),
                                Math.max(1, Math.min(100, size)),
                                Sort.by(Sort.Direction.DESC, "publishedAt")))
                .map(this::toResponse);
        return PagedResponse.from(result);
    }

    /**
     * Returns a creator's completed YouTube analyses for profile-page content cards.
     *
     * @param creatorId creator whose analysed content should be returned
     * @param limit requested item count, clamped to {@code 1..50}
     * @return completed candidates ordered newest first
     */
    @Transactional(readOnly = true)
    public List<YoutubeShortCandidateResponse> listForCreator(UUID creatorId, int limit) {
        return candidateRepository
                .findAnalysedByCreatorId(
                        creatorId,
                        YoutubeAnalysisState.ANALYSED,
                        PageRequest.of(0, Math.max(1, Math.min(50, limit))))
                .stream()
                .map(this::toResponse)
                .toList();
    }

    /**
     * Returns one detailed Shorts candidate.
     *
     * @param candidateId identifier of the candidate
     * @return candidate discovery and analysis metadata
     * @throws YoutubeCandidateNotFoundException if the candidate does not exist
     */
    @Transactional(readOnly = true)
    public YoutubeShortCandidateResponse get(UUID candidateId) {
        YoutubeShortCandidate candidate = candidateRepository.findDetailedById(candidateId)
                .orElseThrow(() -> new YoutubeCandidateNotFoundException(
                        "YouTube Short candidate not found: " + candidateId));
        return toResponse(candidate);
    }

    /** Maps the persistence entity to the API representation while associations are loaded. */
    private YoutubeShortCandidateResponse toResponse(YoutubeShortCandidate candidate) {
        return new YoutubeShortCandidateResponse(
                candidate.getId(),
                candidate.getYoutubeAccount().getId(),
                candidate.getYoutubeAccount().getCreator().getId(),
                candidate.getYoutubeVideoId(),
                candidate.getTitle(),
                candidate.getDescription(),
                List.copyOf(candidate.getTags()),
                candidate.getThumbnailUrl(),
                candidate.getPublishedAt(),
                candidate.getDurationSeconds(),
                candidate.getViewCount(),
                candidate.getLikeCount(),
                candidate.getCommentCount(),
                candidate.getWatchUrl(),
                candidate.getConfidence(),
                candidate.getClassificationReason(),
                candidate.getAnalysisState(),
                candidate.getAnalysisModel(),
                candidate.getPromptVersion(),
                candidate.getAnalysisConfidence(),
                candidate.getAnalysedAt(),
                candidate.getFailureDetails(),
                candidate.getSourceSnapshot() != null && com.vibematch.service.support.EmotionBlend.VERSION.equals(candidate.getMappingVersion())
                        ? candidate.getSourceSnapshot().contentScores() : java.util.Map.of(),
                !com.vibematch.service.support.EmotionBlend.VERSION.equals(candidate.getMappingVersion()));
    }
}
