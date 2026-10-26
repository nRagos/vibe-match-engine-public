package com.vibematch.service.youtube;

import com.vibematch.dto.ContentEmotionOutput;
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
import com.vibematch.service.CreatorEmotionalProfileBuilder;
import com.vibematch.service.EmotionalProfileHandler;
import com.vibematch.service.mapper.GeminiEmotionAnalysisMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Transactional state and persistence boundary for YouTube emotion analysis.
 * <p>
 * The service atomically claims candidates, stores Gemini metadata and Plutchik
 * scores, updates the creator profile in the same completion transaction, and
 * exposes idempotent completed responses. Provider calls deliberately happen
 * outside these transactions through {@link YoutubeCandidateAnalysisService}.
 * </p>
 *
 * @author Gabriel Chetty
 * @version 2.0
 * @since 2026-08-09
 */
@Service
public class YoutubeAnalysisPersistenceService {

    /** Publication order used to protect mixed-source profile history. */
    private static final Comparator<YoutubeShortCandidate> CHRONOLOGICAL_ORDER =
            Comparator.comparing(YoutubeShortCandidate::getPublishedAt)
                    .thenComparing(YoutubeShortCandidate::getYoutubeVideoId);

    /** Recorded as the analysis model when Gemini failed and Imentiv audio supplied the scores. */
    static final String IMENTIV_FALLBACK_MODEL = "imentiv-audio";

    static final String GEMINI_UNAVAILABLE_WARNING =
            "Gemini visual analysis was unavailable; scores are derived from Imentiv audio analysis only.";

    static final String GEMINI_UNAVAILABLE_WITH_TEXT_WARNING =
            "Gemini visual analysis was unavailable; scores are blended from Imentiv audio and text analysis.";

    /** Recorded as the analysis model when only Imentiv text analysis supplied the scores. */
    static final String IMENTIV_TEXT_FALLBACK_MODEL = "imentiv-text";

    static final String GEMINI_UNAVAILABLE_TEXT_ONLY_WARNING =
            "Gemini visual and Imentiv audio analysis were unavailable; scores are derived from Imentiv text analysis only.";

    /** Stateless per-item aggregation shared with the creator profile, used for stored item scores. */
    private static final CreatorEmotionalProfileBuilder CONTENT_BLENDER = new CreatorEmotionalProfileBuilder();

    private final YoutubeShortCandidateRepository candidateRepository;
    private final CreatorRepository creatorRepository;
    private final EmotionalProfileHandler emotionalProfileHandler;
    private final GeminiEmotionAnalysisMapper geminiEmotionAnalysisMapper;
    private final Clock clock;

    /**
     * Creates the production persistence service using the system UTC clock.
     *
     * @param candidateRepository candidate state and analysis storage
     * @param creatorRepository creator row-lock and profile storage
     * @param emotionalProfileHandler shared creator profile update pipeline
     * @param geminiEmotionAnalysisMapper mapper for Gemini result contracts
     */
    @Autowired
    public YoutubeAnalysisPersistenceService(
            YoutubeShortCandidateRepository candidateRepository,
            CreatorRepository creatorRepository,
            EmotionalProfileHandler emotionalProfileHandler,
            GeminiEmotionAnalysisMapper geminiEmotionAnalysisMapper) {
        this(candidateRepository, creatorRepository, emotionalProfileHandler,
                geminiEmotionAnalysisMapper, Clock.systemUTC());
    }

    /** Creates a persistence service with an injectable clock for deterministic tests. */
    YoutubeAnalysisPersistenceService(
            YoutubeShortCandidateRepository candidateRepository,
            CreatorRepository creatorRepository,
            EmotionalProfileHandler emotionalProfileHandler,
            GeminiEmotionAnalysisMapper geminiEmotionAnalysisMapper,
            Clock clock) {
        this.candidateRepository = candidateRepository;
        this.creatorRepository = creatorRepository;
        this.emotionalProfileHandler = emotionalProfileHandler;
        this.geminiEmotionAnalysisMapper = geminiEmotionAnalysisMapper;
        this.clock = clock;
    }

    /**
     * Resolves the owning creator without loading the full candidate graph.
     *
     * @param candidateId candidate whose creator is required for locking
     * @return owning creator identifier
     * @throws YoutubeCandidateNotFoundException if the candidate does not exist
     */
    @Transactional(readOnly = true)
    public UUID getCreatorId(UUID candidateId) {
        return candidateRepository.findCreatorIdByCandidateId(candidateId)
                .orElseThrow(() -> new YoutubeCandidateNotFoundException(
                        "YouTube Short candidate not found: " + candidateId));
    }

    /**
     * Atomically transitions a pending or failed candidate to {@code ANALYSING}.
     * Already completed candidates return an idempotent claim instead.
     *
     * @param candidateId candidate to reserve for a provider call
     * @return provider input and whether a completed result already exists
     * @throws YoutubeCandidateNotFoundException if the candidate does not exist
     * @throws YoutubeConflictException if another analysis currently owns the claim
     */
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

        // The conditional update is the cross-transaction ownership check. Reading the
        // entity above is not sufficient when two requests race on the same candidate.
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

    /**
     * Persists a successful Gemini-only provider result and updates the creator profile
     * atomically.
     *
     * @param candidateId claimed candidate being completed
     * @param analysisResult validated Gemini analysis output
     * @return stored candidate result and refreshed creator profile
     * @throws YoutubeConflictException if the candidate is not claimed or would
     *         violate mixed-source chronological history
     */
    @Transactional
    public YoutubeAnalysisResponse complete(
            UUID candidateId,
            YoutubeVideoEmotionAnalysisResult analysisResult) {
        return complete(candidateId, analysisResult, null, null);
    }

    /**
     * Persists a successful provider result with an optional audio signal.
     *
     * @param candidateId claimed candidate being completed
     * @param analysisResult validated Gemini analysis output
     * @param audioOutput Imentiv audio-analysis signal for the same content item, or {@code null}
     * @return stored candidate result and refreshed creator profile
     * @throws YoutubeConflictException if the candidate is not claimed or would
     *         violate mixed-source chronological history
     */
    @Transactional
    public YoutubeAnalysisResponse complete(
            UUID candidateId,
            YoutubeVideoEmotionAnalysisResult analysisResult,
            @Nullable ContentEmotionOutput audioOutput) {
        return complete(candidateId, analysisResult, audioOutput, null);
    }

    /**
     * Persists a successful provider result and updates the creator profile atomically.
     * <p>
     * All non-null signal outputs (visual, audio, text) are collected and passed to
     * {@link EmotionalProfileHandler#handleCreatorContentAnalysis} as a single content
     * item with multiple signal channels.
     * </p>
     * <p>
     * The candidate's stored scores are the blend of every supplied signal, matching what
     * the creator profile receives. At least one signal is required.
     * </p>
     *
     * @param candidateId claimed candidate being completed
     * @param analysisResult validated Gemini analysis output, or {@code null} if Gemini failed
     * @param audioOutput Imentiv audio-analysis signal for the same content item, or {@code null}
     * @param textOutput Imentiv text-analysis signal for the same content item, or {@code null}
     * @return stored candidate result and refreshed creator profile
     * @throws YoutubeConflictException if the candidate is not claimed or would
     *         violate mixed-source chronological history
     */
    @Transactional
    public YoutubeAnalysisResponse complete(
            UUID candidateId,
            @Nullable YoutubeVideoEmotionAnalysisResult analysisResult,
            @Nullable ContentEmotionOutput audioOutput,
            @Nullable ContentEmotionOutput textOutput) {
        if (analysisResult == null && audioOutput == null && textOutput == null) {
            throw new IllegalArgumentException(
                    "At least one of the Gemini result or the Imentiv audio or text output is required.");
        }
        UUID creatorId = candidateRepository.findCreatorIdByCandidateId(candidateId)
                .orElseThrow(() -> new YoutubeCandidateNotFoundException(
                        "YouTube Short candidate not found: " + candidateId));
        Creator creator = creatorRepository.findByIdForUpdate(creatorId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Creator not found: " + creatorId));
        YoutubeShortCandidate candidate = detailed(candidateId);
        if (candidate.getAnalysisState() != YoutubeAnalysisState.ANALYSING) {
            throw new YoutubeConflictException(
                    "Candidate is not in the ANALYSING state: " + candidateId);
        }
        ensureChronologicalInsertion(creator, candidate);

        candidate.getAnalysisEvidence().clear();
        candidate.getAnalysisWarnings().clear();
        candidate.setFailureDetails(null);

        List<ContentEmotionOutput> outputs = new ArrayList<>();
        if (analysisResult != null) {
            candidate.setAnalysisModel(analysisResult.model());
            candidate.setPromptVersion(analysisResult.promptVersion());
            candidate.setAnalysisConfidence(analysisResult.confidence());
            candidate.getAnalysisEvidence().addAll(analysisResult.evidence());
            candidate.getAnalysisWarnings().addAll(analysisResult.warnings());
            outputs.add(geminiEmotionAnalysisMapper.toVisualAnalysisOutput(
                    analysisResult, candidate.getPublishedAt()));
        } else {
            candidate.setAnalysisModel(audioOutput != null ? IMENTIV_FALLBACK_MODEL : IMENTIV_TEXT_FALLBACK_MODEL);
            candidate.setPromptVersion(null);
            candidate.setAnalysisConfidence(null);
            candidate.getAnalysisWarnings().add(audioOutput == null
                    ? GEMINI_UNAVAILABLE_TEXT_ONLY_WARNING
                    : textOutput == null
                            ? GEMINI_UNAVAILABLE_WARNING
                            : GEMINI_UNAVAILABLE_WITH_TEXT_WARNING);
        }
        if (audioOutput != null) {
            outputs.add(audioOutput);
        }
        if (textOutput != null) {
            outputs.add(textOutput);
        }
        storeBlendedScores(candidate, outputs);
        emotionalProfileHandler.handleCreatorContentAnalysis(creator, outputs);

        candidate.setAnalysisState(YoutubeAnalysisState.ANALYSED);
        candidate.setAnalysedAt(Instant.now(clock));
        creatorRepository.save(creator);
        candidateRepository.save(candidate);
        return toResponse(candidate, storedScores(candidate));
    }

    /**
     * Stores the content item's blended scores: the same per-axis weighted mean of the
     * visual, audio, and text signals that the creator profile receives, so the item's
     * stored result never understates what went into the profile. Axes no signal measured
     * (trust and anticipation with audio alone) are stored as null, not 0.0.
     */
    private void storeBlendedScores(YoutubeShortCandidate candidate, List<ContentEmotionOutput> outputs) {
        EmotionVector blended = CONTENT_BLENDER.aggregateEmotionOutputs(outputs);
        Map<ProfileEmotions, Double> scores = new EnumMap<>(ProfileEmotions.class);
        for (ProfileEmotions emotion : ProfileEmotions.values()) {
            boolean measured = outputs.stream()
                    .anyMatch(output -> output.emotionScores().get(emotion) != null);
            scores.put(emotion, measured ? blended.getWeight(emotion) : null);
        }
        candidate.setJoy(scores.get(ProfileEmotions.JOY));
        candidate.setTrust(scores.get(ProfileEmotions.TRUST));
        candidate.setFear(scores.get(ProfileEmotions.FEAR));
        candidate.setSurprise(scores.get(ProfileEmotions.SURPRISE));
        candidate.setSadness(scores.get(ProfileEmotions.SADNESS));
        candidate.setDisgust(scores.get(ProfileEmotions.DISGUST));
        candidate.setAnger(scores.get(ProfileEmotions.ANGER));
        candidate.setAnticipation(scores.get(ProfileEmotions.ANTICIPATION));
    }

    /**
     * Rejects backdated YouTube insertion only when the profile contains history
     * that cannot be reconstructed from stored YouTube candidates.
     */
    private void ensureChronologicalInsertion(
            Creator creator,
            YoutubeShortCandidate candidate) {
        long analysedYoutubeCount = candidateRepository.countByCreatorIdAndAnalysisState(
                creator.getId(),
                YoutubeAnalysisState.ANALYSED);
        if (creator.getAnalysedContentCount() == analysedYoutubeCount) {
            return;
        }

        candidateRepository
                .findFirstByYoutubeAccount_Creator_IdAndAnalysisStateOrderByPublishedAtDescYoutubeVideoIdDesc(
                        creator.getId(),
                        YoutubeAnalysisState.ANALYSED)
                .filter(latest -> CHRONOLOGICAL_ORDER.compare(candidate, latest) < 0)
                .ifPresent(latest -> {
                    throw new YoutubeConflictException(
                            "An older YouTube Short cannot be inserted after newer analysed content "
                                    + "because this creator profile also contains non-YouTube history.");
                });
    }

    /**
     * Records a provider failure only while the caller still owns the analysis claim.
     * Missing or concurrently completed candidates are intentionally left untouched.
     *
     * @param candidateId candidate whose attempt failed
     * @param failure error whose concise message should be retained
     */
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

    /**
     * Returns the stored response for a completed candidate without another Gemini call.
     *
     * @param candidateId completed candidate identifier
     * @return stored analysis together with the current creator profile
     * @throws YoutubeConflictException if analysis has not completed
     */
    @Transactional(readOnly = true)
    public YoutubeAnalysisResponse getCompletedResult(UUID candidateId) {
        YoutubeShortCandidate candidate = detailed(candidateId);
        if (candidate.getAnalysisState() != YoutubeAnalysisState.ANALYSED) {
            throw new YoutubeConflictException("Candidate has not completed analysis.");
        }
        return toResponse(candidate, storedScores(candidate));
    }

    /** Loads a candidate with the account, creator, evidence, and warning collections. */
    private YoutubeShortCandidate detailed(UUID candidateId) {
        return candidateRepository.findDetailedById(candidateId)
                .orElseThrow(() -> new YoutubeCandidateNotFoundException(
                        "YouTube Short candidate not found: " + candidateId));
    }

    /** Maps persisted analysis and current creator-profile state to the API response. */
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

    /** Returns every profile emotion under the lower-case keys expected by the frontend. */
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

    /** Reconstructs the eight provider scores, treating legacy null columns as zero. */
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

    /** Converts a nullable stored score into the primitive response contract. */
    private double value(Double value) {
        return value == null ? 0.0 : value;
    }

    /** Produces a bounded diagnostic suitable for the candidate database column. */
    private String truncateFailure(Throwable failure) {
        String message = failure == null ? "Unknown analysis failure" : failure.getMessage();
        if (message == null || message.isBlank()) {
            message = failure == null ? "Unknown analysis failure" : failure.getClass().getSimpleName();
        }
        return message.length() <= 2000 ? message : message.substring(0, 2000);
    }
}
