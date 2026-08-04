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

@Service
public class YoutubeCandidateQueryService {

    private final YoutubeShortCandidateRepository candidateRepository;

    public YoutubeCandidateQueryService(YoutubeShortCandidateRepository candidateRepository) {
        this.candidateRepository = candidateRepository;
    }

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

    // everything a creator has had analysed, for their profile page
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

    @Transactional(readOnly = true)
    public YoutubeShortCandidateResponse get(UUID candidateId) {
        YoutubeShortCandidate candidate = candidateRepository.findDetailedById(candidateId)
                .orElseThrow(() -> new YoutubeCandidateNotFoundException(
                        "YouTube Short candidate not found: " + candidateId));
        return toResponse(candidate);
    }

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
                candidate.getFailureDetails());
    }
}
