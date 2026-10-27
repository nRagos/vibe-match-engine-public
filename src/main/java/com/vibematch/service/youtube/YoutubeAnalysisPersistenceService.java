package com.vibematch.service.youtube;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.vibematch.dto.*;
import com.vibematch.dto.gemini.*;
import com.vibematch.dto.youtube.*;
import com.vibematch.dto.imentiv.*;
import com.vibematch.model.*;
import com.vibematch.model.enums.*;
import com.vibematch.repository.*;
import com.vibematch.service.*;
import com.vibematch.service.mapper.GeminiEmotionAnalysisMapper;
import com.vibematch.service.support.*;
import jakarta.persistence.*;
import org.springframework.beans.factory.annotation.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.*;
import java.util.*;

/**
 * Owns short transactions for claiming, completing, and rebuilding video analysis.
 * <p>
 * Attempt identifiers fence superseded workers while creator locking serialises
 * profile updates. Successful source snapshots, timeline data, rebuilt strengths,
 * and evidence coverage are persisted together, and obsolete campaign scores are
 * invalidated. Provider calls stay outside these database transactions.
 * </p>
 *
 * @author Gabriel Chetty
 */
@Service
public class YoutubeAnalysisPersistenceService {
    private final YoutubeShortCandidateRepository candidateRepository;
    private final CreatorRepository creatorRepository;
    private final EmotionalProfileHandler handler;
    private final Clock clock;
    @PersistenceContext private EntityManager entityManager;
    @Autowired(required=false) private VibeMatchScoreRepository scoreRepository;
    @Autowired(required=false) private CreatorFilterService filterService;
    @Value("${youtube.analysis.refresh-daily-limit:5}") private int refreshDailyLimit = 5;
    private final ObjectMapper mapper = new ObjectMapper();
    @Autowired
    public YoutubeAnalysisPersistenceService(YoutubeShortCandidateRepository candidates, CreatorRepository creators,
            EmotionalProfileHandler handler, GeminiEmotionAnalysisMapper ignored) { this(candidates, creators, handler, ignored, Clock.systemUTC()); }
    YoutubeAnalysisPersistenceService(YoutubeShortCandidateRepository candidates, CreatorRepository creators,
            EmotionalProfileHandler handler, GeminiEmotionAnalysisMapper ignored, Clock clock) {
        this.candidateRepository = candidates; this.creatorRepository = creators; this.handler = handler; this.clock = clock;
    }
    @Transactional(readOnly=true)
    public UUID getCreatorId(UUID id) {
        return candidateRepository.findCreatorIdByCandidateId(id).orElseThrow(() -> new YoutubeCandidateNotFoundException("YouTube Short not found: " + id));
    }
    private YoutubeShortCandidate detailed(UUID id) {
        return candidateRepository.findDetailedById(id).orElseThrow(() -> new YoutubeCandidateNotFoundException("YouTube Short not found: " + id));
    }
    private YoutubeShortCandidate refreshForUpdate(YoutubeShortCandidate candidate) {
        // An open request EntityManager may still hold the version from before an
        // Imentiv worker saved its job ID. Refresh under the lock before checking
        // the attempt fence or changing any fields.
        if (entityManager != null) entityManager.refresh(candidate, LockModeType.PESSIMISTIC_WRITE);
        return candidate;
    }
    @Transactional
    public YoutubeAnalysisClaim claim(UUID id) { return claim(id, false); }
    @Transactional
    public YoutubeAnalysisClaim claim(UUID id, boolean refresh) { return claim(id, refresh, clock.instant()); }
    @Transactional
    public YoutubeAnalysisClaim claim(UUID id, boolean refresh, Instant requestedAt) {
        YoutubeShortCandidate candidate = refreshForUpdate(candidateRepository.findById(id)
                .orElseThrow(() -> new YoutubeCandidateNotFoundException("YouTube Short not found")));
        if (candidate.getAnalysisState() == YoutubeAnalysisState.ANALYSING && candidate.getAnalysisStartedAt() != null
                && candidate.getAnalysisStartedAt().isAfter(clock.instant().minusSeconds(600)))
            throw new YoutubeConflictException("This video is already being analysed. Reopen it to check progress.");
        if (candidate.getAnalysisState() == YoutubeAnalysisState.ANALYSED && (!refresh || (candidate.getAnalysedAt() != null && candidate.getAnalysedAt().isAfter(requestedAt)))) {
            return new YoutubeAnalysisClaim(id, candidate.getWatchUrl(), candidate.getPublishedAt(), true, candidate.getDurationSeconds(), candidate.getAttemptId());
        }
        if (refresh && refreshDailyLimit <= 0) throw new YoutubeQuotaExceededException("Analysis refreshes are disabled.");
        if (refresh && entityManager != null) {
            var accepted = entityManager.createNativeQuery("INSERT INTO youtube_analysis_refresh_budget(budget_date, attempts) VALUES (:day, 1) "
                    + "ON CONFLICT (budget_date) DO UPDATE SET attempts = youtube_analysis_refresh_budget.attempts + 1 "
                    + "WHERE youtube_analysis_refresh_budget.attempts < :limit RETURNING attempts")
                    .setParameter("day", LocalDate.now(clock)).setParameter("limit", refreshDailyLimit).getResultList();
            if (refreshDailyLimit <= 0 || accepted.isEmpty()) throw new YoutubeQuotaExceededException("Today's analysis refresh allowance is exhausted. Try tomorrow.");
        }
        if (ProfileEvidence.isComplete(candidate.getSourceSnapshot())) {
            candidate.setPreviousAnalysis(candidate.getSourceSnapshot());
            candidate.setPreviousAnalysedAt(candidate.getAnalysedAt());
        }
        candidate.setAttemptId(UUID.randomUUID()); candidate.setAnalysisState(YoutubeAnalysisState.ANALYSING);
        candidate.setAnalysisStartedAt(clock.instant()); candidate.setFailureDetails(null);
        candidateRepository.saveAndFlush(candidate);
        return new YoutubeAnalysisClaim(id, candidate.getWatchUrl(), candidate.getPublishedAt(), false, candidate.getDurationSeconds(), candidate.getAttemptId());
    }
    @Transactional
    public YoutubeAnalysisResponse complete(UUID id, YoutubeVideoEmotionAnalysisResult gemini) { return complete(id, gemini, null, null); }
    @Transactional
    public YoutubeAnalysisResponse complete(UUID id, YoutubeVideoEmotionAnalysisResult gemini, ContentEmotionOutput audio) { return complete(id, gemini, audio, null); }
    @Transactional
    public YoutubeAnalysisResponse complete(UUID id, YoutubeVideoEmotionAnalysisResult gemini, ContentEmotionOutput audio, ContentEmotionOutput text) {
        return completeDetailed(id, gemini, audio == null ? null : new ProviderEmotionResult(audio, null, List.of(), List.of()),
                text == null ? null : new ProviderEmotionResult(text, null, List.of(), List.of()), null);
    }
    @Transactional
    public YoutubeAnalysisResponse completeDetailed(UUID id, YoutubeVideoEmotionAnalysisResult gemini,
            ProviderEmotionResult audio, ProviderEmotionResult text, UUID attemptId) {
        return completeDetailed(id, gemini, audio, text, attemptId, "GEMINI_SUMMARY");
    }
    @Transactional
    public YoutubeAnalysisResponse completeDetailed(UUID id, YoutubeVideoEmotionAnalysisResult gemini,
            ProviderEmotionResult audio, ProviderEmotionResult text, UUID attemptId, String textInputKind) {
        return completeDetailed(id, gemini, null, audio, text, List.of(), attemptId, textInputKind);
    }
    @Transactional
    public YoutubeAnalysisResponse completeDetailed(UUID id, YoutubeVideoEmotionAnalysisResult gemini,
            ProviderEmotionResult visual, ProviderEmotionResult audio, ProviderEmotionResult text,
            List<ImentivVisualFrame> frames, UUID attemptId, String textInputKind) {
        if (gemini == null && (visual == null || visual.output() == null)
                && (audio == null || audio.output() == null) && (text == null || text.output() == null))
            throw new IllegalArgumentException("At least one provider must supply an emotion reading.");
        UUID creatorId = getCreatorId(id);
        Creator creator = creatorRepository.findByIdForUpdate(creatorId).orElseThrow(() -> new IllegalArgumentException("Creator not found"));
        YoutubeShortCandidate candidate = refreshForUpdate(detailed(id));
        if (candidate.getAnalysisState() != YoutubeAnalysisState.ANALYSING || (attemptId != null && !attemptId.equals(candidate.getAttemptId())))
            throw new YoutubeConflictException("This analysis attempt has expired.");
        var snapshot = EmotionBlend.snapshot(gemini, visual, audio, text, textInputKind);
        try {
            if (mapper.writeValueAsBytes(snapshot).length > 24576) snapshot = snapshot.withoutNativeObservations();
        } catch (Exception ex) { throw new IllegalArgumentException("Could not serialize analysis snapshot", ex); }
        candidate.setSourceSnapshot(snapshot); candidate.setMappingVersion(EmotionBlend.VERSION);
        var timeline = EmotionBlend.timeline(candidate.getDurationSeconds(), gemini == null ? List.of() : gemini.timeline(),
                audio == null ? List.of() : audio.audioSegments(), frames);
        try { if (mapper.writeValueAsBytes(timeline).length <= 54000) candidate.setTimelineSnapshot(timeline);
              else candidate.setTimelineSnapshot(VideoTimeline.missing(candidate.getDurationSeconds())); }
        catch (Exception ignored) { candidate.setTimelineSnapshot(VideoTimeline.missing(candidate.getDurationSeconds())); }
        var scores = snapshot.contentScores();
        candidate.setJoy(scores.get("joy")); candidate.setTrust(scores.get("trust")); candidate.setFear(scores.get("fear")); candidate.setSurprise(scores.get("surprise"));
        candidate.setSadness(scores.get("sadness")); candidate.setDisgust(scores.get("disgust")); candidate.setAnger(scores.get("anger")); candidate.setAnticipation(scores.get("anticipation"));
        candidate.setAnalysisModel(gemini == null ? visual == null ? "imentiv-fallback" : "imentiv-video-fallback" : gemini.model());
        candidate.setPromptVersion(gemini == null ? visual == null ? EmotionBlend.VERSION : "imentiv-video-fallback-v1" : gemini.promptVersion());
        candidate.setAnalysisConfidence(gemini == null ? null : gemini.confidence());
        candidate.getAnalysisEvidence().clear(); if (gemini != null) candidate.getAnalysisEvidence().addAll(gemini.evidence());
        candidate.getAnalysisWarnings().clear(); if (gemini != null) candidate.getAnalysisWarnings().addAll(gemini.warnings());
        if (gemini == null) candidate.getAnalysisWarnings().add("Video analysis was unavailable; saved readings use the available Imentiv sources. Missing emotions remain unmeasured.");
        if (visual != null) {
            candidate.getAnalysisWarnings().remove("Video analysis was unavailable; saved readings use the available Imentiv sources. Missing emotions remain unmeasured.");
            candidate.getAnalysisWarnings().add("Gemini was unavailable. Imentiv visual readings describe detected facial expressions; voice and text describe vocal delivery and spoken words.");
            if (visual.output() != null && (frames == null || frames.isEmpty())) candidate.getAnalysisWarnings().add(
                    "Facial emotion readings are available for the video, but verified facial timestamps are unavailable. The timeline contains only available timed voice readings.");
        }
        if (!ProfileEvidence.isComplete(snapshot)) candidate.getAnalysisWarnings().add(
                "This reading is partial and cannot replace a complete eight-emotion profile. Previous complete profile evidence is retained with its original time.");
        candidate.setAnalysedAt(clock.instant()); candidate.setFailureDetails(null); candidate.setAnalysisState(YoutubeAnalysisState.ANALYSED);
        candidateRepository.saveAndFlush(candidate);
        List<YoutubeShortCandidate> history = new ArrayList<>(candidateRepository.findAnalysedForProfileRebuild(creatorId, YoutubeAnalysisState.ANALYSED));
        history.removeIf(c -> c.getId().equals(id)); history.add(candidate);
        history = new ArrayList<>(ProfileEvidence.contributingVideos(history));
        var readings = history.stream().map(c -> ContentEmotionOutput.defaultImportance(c.getId().toString(), ContentSignalType.VISUAL_ANALYSIS,
                c.getPublishedAt(), EmotionProfiles.typed(ProfileEvidence.snapshotForProfile(c).contentScores()))).toList();
        boolean rebuilt = !readings.isEmpty() && (ProfileEvidence.isComplete(snapshot) || !EmotionProfiles.isCurrent(creator.getEmotionalProfile()));
        if (rebuilt) handler.rebuildCreatorProfile(creator, readings);
        if (rebuilt && creator.getEmotionalProfile() != null) creator.getEmotionalProfile().setEvidenceCoverage(ProfileEvidence.coverage(history));
        creatorRepository.save(creator);
        if (rebuilt && scoreRepository != null) scoreRepository.deleteByCreatorId(creatorId);
        if (rebuilt && filterService != null) filterService.evictAllCachedCandidates();
        return response(candidate);
    }
    @Transactional
    public void markFailed(UUID id, Throwable failure) { markFailed(id, null, failure); }
    @Transactional
    public void markFailed(UUID id, UUID attempt, Throwable failure) {
        candidateRepository.findById(id).ifPresent(candidate -> {
            refreshForUpdate(candidate);
            if (candidate.getAnalysisState() == YoutubeAnalysisState.ANALYSING && (attempt == null || attempt.equals(candidate.getAttemptId()))) {
                candidate.setAnalysisState(YoutubeAnalysisState.FAILED);
                candidate.setFailureDetails(AnalysisFailureDetails.message(failure));
                candidateRepository.save(candidate);
            }
        });
    }
    @Transactional
    public void retainVoiceTimeline(UUID id, UUID attempt, ProviderEmotionResult audio) {
        if (audio == null || audio.output() == null || audio.audioSegments() == null || audio.audioSegments().isEmpty()) return;
        var candidate = refreshForUpdate(candidateRepository.findById(id).orElseThrow());
        if (candidate.getAnalysisState() != YoutubeAnalysisState.FAILED || !Objects.equals(attempt, candidate.getAttemptId())) return;
        var previous = candidate.getTimelineSnapshot();
        if (previous != null && "READY".equals(previous.status()) && EmotionBlend.VERSION.equals(previous.mappingVersion())) return;
        var timed = EmotionBlend.timeline(candidate.getDurationSeconds(), List.of(), audio.audioSegments());
        if (!"READY".equals(timed.status())) return;
        var partial = new VideoTimeline("PARTIAL", timed.mappingVersion(), timed.durationSeconds(), timed.intervalSeconds(), timed.intervals());
        try { if (mapper.writeValueAsBytes(partial).length > 54000) return; }
        catch (Exception invalid) { return; }
        // Visualization only: never replace content scores, source snapshots,
        // mapping eligibility, or the creator profile with a partial analysis.
        candidate.setTimelineSnapshot(partial); candidateRepository.saveAndFlush(candidate);
    }
    @Transactional(readOnly=true)
    public YoutubeAnalysisResponse getCompletedResult(UUID id) {
        var candidate = detailed(id);
        if (candidate.getAnalysisState() != YoutubeAnalysisState.ANALYSED) throw new YoutubeConflictException("Analysis has not completed.");
        return response(candidate);
    }
    @Transactional(readOnly=true)
    public YoutubeAnalysisStatusResponse analysisStatus(UUID id) {
        var candidate = detailed(id);
        String state = candidate.getAnalysisState().name();
        if (candidate.getAnalysisState() == YoutubeAnalysisState.ANALYSING && (candidate.getAnalysisStartedAt() == null
                || !candidate.getAnalysisStartedAt().isAfter(clock.instant().minusSeconds(600)))) state = "INTERRUPTED";
        return new YoutubeAnalysisStatusResponse(id, state, candidate.getAnalysisStartedAt(), candidate.getFailureDetails(),
                candidate.getAnalysisState() == YoutubeAnalysisState.ANALYSED ? response(candidate) : null);
    }
    @Transactional
    public void recordAudioJobId(UUID id, UUID attempt, String jobId) {
        if (jobId == null || jobId.isBlank() || jobId.length() > 128) throw new IllegalArgumentException("Invalid audio job identifier");
        var candidate = refreshForUpdate(candidateRepository.findById(id).orElseThrow());
        if (candidate != null && Objects.equals(attempt, candidate.getAttemptId())) {
            candidate.setImentivAudioJobId(jobId); candidateRepository.saveAndFlush(candidate);
        }
    }
    @Transactional(readOnly=true)
    public String existingAudioJobId(UUID id) {
        var candidate = detailed(id);
        if (candidate.getImentivAudioJobId() != null) return candidate.getImentivAudioJobId();
        var snapshot = candidate.getSourceSnapshot();
        if (snapshot == null || snapshot.sources() == null) return null;
        var source = snapshot.sources().get("imentivAudio");
        return source != null && "READY".equals(source.status()) ? source.providerId() : null;
    }
    @Transactional(readOnly=true)
    public ImentivVideoJob existingVideoJob(UUID id) {
        var candidate = detailed(id);
        if (candidate.getImentivVideoJobMetadata() != null) return candidate.getImentivVideoJobMetadata();
        return candidate.getImentivVideoJobId() == null ? null
                : new ImentivVideoJob(candidate.getImentivVideoJobId(), null, null, "SUBMITTED", null, null);
    }
    @Transactional
    public void recordVideoJob(UUID id, UUID attempt, ImentivVideoJob job) {
        if (job == null || job.videoId() != null && (job.videoId().isBlank() || job.videoId().length() > 128))
            throw new IllegalArgumentException("Invalid video job identifier");
        var candidate = refreshForUpdate(candidateRepository.findById(id).orElseThrow());
        if (candidate.getAnalysisState() != YoutubeAnalysisState.ANALYSING || !Objects.equals(attempt, candidate.getAttemptId()))
            throw new YoutubeConflictException("This analysis attempt has expired; its provider job cannot overwrite a newer attempt.");
        candidate.setImentivVideoJobId(job.videoId()); candidate.setImentivVideoJobMetadata(job);
        candidateRepository.saveAndFlush(candidate);
    }
    @Transactional(readOnly=true)
    public VideoTimeline timeline(UUID id) {
        var candidate = detailed(id);
        var stored = candidate.getTimelineSnapshot();
        boolean usable = stored != null && EmotionBlend.VERSION.equals(stored.mappingVersion())
                && (EmotionBlend.VERSION.equals(candidate.getMappingVersion()) || "PARTIAL".equals(stored.status()));
        var timeline = usable ? stored : VideoTimeline.missing(candidate.getDurationSeconds());
        String state = candidate.getAnalysisState().name();
        if (candidate.getAnalysisState() == YoutubeAnalysisState.ANALYSING && (candidate.getAnalysisStartedAt() == null
                || !candidate.getAnalysisStartedAt().isAfter(clock.instant().minusSeconds(600)))) state = "INTERRUPTED";
        return timeline.withAnalysisStatus(state, candidate.getFailureDetails());
    }
    private YoutubeAnalysisResponse response(YoutubeShortCandidate candidate) {
        var creator = candidate.getYoutubeAccount().getCreator();
        var snapshot = candidate.getSourceSnapshot();
        var scores = new PlutchikScores(z(candidate.getJoy()),z(candidate.getTrust()),z(candidate.getFear()),z(candidate.getSurprise()),
                z(candidate.getSadness()),z(candidate.getDisgust()),z(candidate.getAnger()),z(candidate.getAnticipation()));
        var profile = creator.getEmotionalProfile();
        Map<String, Double> creatorScores = !EmotionProfiles.isCurrent(profile) ? EmotionBlend.missing() : EmotionProfiles.named(profile.getEmotions().getEmotionWeights());
        long pending = candidateRepository.countAwaitingRefresh(creator.getId(), EmotionBlend.VERSION);
        return new YoutubeAnalysisResponse(candidate.getId(), candidate.getAnalysisState(), candidate.getAnalysisModel(), candidate.getPromptVersion(), scores,
                z(candidate.getAnalysisConfidence()), List.copyOf(candidate.getAnalysisEvidence()), List.copyOf(candidate.getAnalysisWarnings()), candidate.getAnalysedAt(),
                creator.getId(), creator.getAnalysedContentCount(), creatorScores,
                snapshot == null ? Map.of() : snapshot.providerScores(), snapshot == null ? EmotionBlend.missing() : snapshot.contentScores(),
                snapshot == null ? Map.of("gemini", "LEGACY", "imentivAudio", "LEGACY", "imentivText", "LEGACY") : snapshot.sourceStatuses(),
                snapshot == null ? Map.of() : snapshot.effectiveWeights(), snapshot == null ? null : snapshot.mappingVersion(), pending);
    }
    private static double z(Double value) { return value == null ? 0 : value; }
}
