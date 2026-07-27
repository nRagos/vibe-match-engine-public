package com.vibematch.service.youtube;

import com.vibematch.dto.gemini.PlutchikScores;
import com.vibematch.dto.gemini.YoutubeVideoEmotionAnalysisResult;
import com.vibematch.dto.youtube.YoutubeAnalysisResponse;
import com.vibematch.model.Creator;
import com.vibematch.model.EmotionVector;
import com.vibematch.model.YoutubeShortCandidate;
import com.vibematch.model.enums.ProfileEmotions;
import com.vibematch.model.enums.YoutubeAnalysisState;
import com.vibematch.repository.CreatorRepository;
import com.vibematch.repository.YoutubeShortCandidateRepository;
import com.vibematch.service.EmotionalProfileHandler;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class YoutubeAnalysisPersistenceService {

    private final YoutubeShortCandidateRepository candidateRepository;
    private final CreatorRepository creatorRepository;
    private final EmotionalProfileHandler emotionalProfileHandler;
    private final Clock clock;

    @Autowired
    public YoutubeAnalysisPersistenceService(
            YoutubeShortCandidateRepository candidateRepository,
            CreatorRepository creatorRepository,
            EmotionalProfileHandler emotionalProfileHandler) {
        this(candidateRepository, creatorRepository, emotionalProfileHandler, Clock.systemUTC());
    }

    YoutubeAnalysisPersistenceService(
            YoutubeShortCandidateRepository candidateRepository,
            CreatorRepository creatorRepository,
            EmotionalProfileHandler emotionalProfileHandler,
            Clock clock) {
        this.candidateRepository = candidateRepository;
        this.creatorRepository = creatorRepository;
        this.emotionalProfileHandler = emotionalProfileHandler;
        this.clock = clock;
    }

    @Transactional
    public YoutubeAnalysisClaim claim(UUID candidateId) {
        YoutubeShortCandidate existing = candidateRepository.findById(candidateId)
                .orElseThrow(() -> new YoutubeCandidateNotFoundException(
                        "YouTube Short candidate not found: " + candidateId));

        if (existing.getAnalysisState() == YoutubeAnalysisState.ANALYSED) {
            return new YoutubeAnalysisClaim(
                    existing.getId(),
                    existing.getWatchUrl(),
                    existing.getPublishedAt(),
                    true);
        }
        if (existing.getAnalysisState() == YoutubeAnalysisState.ANALYSING) {
            throw new YoutubeConflictException("This YouTube candidate is already being analysed.");
        }

        int claimed = candidateRepository.claimForAnalysis(
                candidateId,
                YoutubeAnalysisState.ANALYSING,
                List.of(YoutubeAnalysisState.PENDING, YoutubeAnalysisState.FAILED),
                Instant.now(clock));
        if (claimed == 0) {
            YoutubeAnalysisState currentState = candidateRepository.findById(candidateId)
                    .map(YoutubeShortCandidate::getAnalysisState)
                    .orElseThrow(() -> new YoutubeCandidateNotFoundException(
                            "YouTube Short candidate not found: " + candidateId));
            if (currentState == YoutubeAnalysisState.ANALYSED) {
                return new YoutubeAnalysisClaim(
                        existing.getId(),
                        existing.getWatchUrl(),
                        existing.getPublishedAt(),
                        true);
            }
            throw new YoutubeConflictException("This YouTube candidate is already being analysed.");
        }

        return new YoutubeAnalysisClaim(
                existing.getId(),
                existing.getWatchUrl(),
                existing.getPublishedAt(),
                false);
    }

    @Transactional
    public YoutubeAnalysisResponse complete(
            UUID candidateId,
            YoutubeVideoEmotionAnalysisResult analysisResult) {
        YoutubeShortCandidate candidate = detailed(candidateId);
        if (candidate.getAnalysisState() != YoutubeAnalysisState.ANALYSING) {
            throw new YoutubeConflictException(
                    "Candidate is not in the ANALYSING state: " + candidateId);
        }

        PlutchikScores scores = analysisResult.aggregateScores().clamp();
        candidate.setAnalysisModel(analysisResult.model());
        candidate.setPromptVersion(analysisResult.promptVersion());
        candidate.setAnalysisConfidence(analysisResult.confidence());
        candidate.setJoy(scores.joy());
        candidate.setTrust(scores.trust());
        candidate.setFear(scores.fear());
        candidate.setSurprise(scores.surprise());
        candidate.setSadness(scores.sadness());
        candidate.setDisgust(scores.disgust());
        candidate.setAnger(scores.anger());
        candidate.setAnticipation(scores.anticipation());
        candidate.getAnalysisEvidence().clear();
        candidate.getAnalysisEvidence().addAll(analysisResult.evidence());
        candidate.getAnalysisWarnings().clear();
        candidate.getAnalysisWarnings().addAll(analysisResult.warnings());
        candidate.setFailureDetails(null);

        Creator creator = candidate.getYoutubeAccount().getCreator();
        emotionalProfileHandler.handleGeminiYoutubeVideoAnalysis(
                creator,
                analysisResult,
                candidate.getPublishedAt());

        candidate.setAnalysisState(YoutubeAnalysisState.ANALYSED);
        candidate.setAnalysedAt(Instant.now(clock));
        creatorRepository.save(creator);
        candidateRepository.save(candidate);
        return toResponse(candidate, scores);
    }

    @Transactional
    public void markFailed(UUID candidateId, Throwable failure) {
        YoutubeShortCandidate candidate = candidateRepository.findById(candidateId)
                .orElse(null);
        if (candidate == null || candidate.getAnalysisState() != YoutubeAnalysisState.ANALYSING) {
            return;
        }
        candidate.setAnalysisState(YoutubeAnalysisState.FAILED);
        candidate.setFailureDetails(truncateFailure(failure));
        candidateRepository.save(candidate);
    }

    @Transactional(readOnly = true)
    public YoutubeAnalysisResponse getCompletedResult(UUID candidateId) {
        YoutubeShortCandidate candidate = detailed(candidateId);
        if (candidate.getAnalysisState() != YoutubeAnalysisState.ANALYSED) {
            throw new YoutubeConflictException("Candidate has not completed analysis.");
        }
        return toResponse(candidate, storedScores(candidate));
    }

    private YoutubeShortCandidate detailed(UUID candidateId) {
        return candidateRepository.findDetailedById(candidateId)
                .orElseThrow(() -> new YoutubeCandidateNotFoundException(
                        "YouTube Short candidate not found: " + candidateId));
    }

    private YoutubeAnalysisResponse toResponse(
            YoutubeShortCandidate candidate,
            PlutchikScores scores) {
        Creator creator = candidate.getYoutubeAccount().getCreator();
        return new YoutubeAnalysisResponse(
                candidate.getId(),
                candidate.getAnalysisState(),
                candidate.getAnalysisModel(),
                candidate.getPromptVersion(),
                scores,
                candidate.getAnalysisConfidence() == null ? 0.0 : candidate.getAnalysisConfidence(),
                List.copyOf(candidate.getAnalysisEvidence()),
                List.copyOf(candidate.getAnalysisWarnings()),
                candidate.getAnalysedAt(),
                creator.getId(),
                creator.getAnalysedContentCount(),
                creatorEmotionMap(creator));
    }

    private Map<String, Double> creatorEmotionMap(Creator creator) {
        EnumMap<ProfileEmotions, Double> values = new EnumMap<>(ProfileEmotions.class);
        if (creator.getEmotionalProfile() != null
                && creator.getEmotionalProfile().getEmotions() != null) {
            EmotionVector vector = creator.getEmotionalProfile().getEmotions();
            for (ProfileEmotions emotion : ProfileEmotions.values()) {
                values.put(emotion, vector.getWeight(emotion));
            }
        }

        Map<String, Double> response = new java.util.LinkedHashMap<>();
        values.forEach((emotion, value) ->
                response.put(emotion.name().toLowerCase(), value));
        return response;
    }

    private PlutchikScores storedScores(YoutubeShortCandidate candidate) {
        return new PlutchikScores(
                value(candidate.getJoy()),
                value(candidate.getTrust()),
                value(candidate.getFear()),
                value(candidate.getSurprise()),
                value(candidate.getSadness()),
                value(candidate.getDisgust()),
                value(candidate.getAnger()),
                value(candidate.getAnticipation()));
    }

    private double value(Double value) {
        return value == null ? 0.0 : value;
    }

    private String truncateFailure(Throwable failure) {
        String message = failure == null ? "Unknown analysis failure" : failure.getMessage();
        if (message == null || message.isBlank()) {
            message = failure == null ? "Unknown analysis failure" : failure.getClass().getSimpleName();
        }
        return message.length() <= 2000 ? message : message.substring(0, 2000);
    }
}
