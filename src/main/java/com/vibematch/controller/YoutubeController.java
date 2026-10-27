package com.vibematch.controller;

import com.vibematch.dto.youtube.PagedResponse;
import com.vibematch.dto.youtube.YoutubeAnalysisResponse;
import com.vibematch.dto.youtube.YoutubeBatchAnalysisRequest;
import com.vibematch.dto.youtube.YoutubeBatchAnalysisResponse;
import com.vibematch.dto.youtube.YoutubeChannelSyncRequest;
import com.vibematch.dto.youtube.YoutubeChannelSyncResponse;
import com.vibematch.dto.youtube.YoutubeCommentsResponse;
import com.vibematch.dto.youtube.YoutubeShortCandidateResponse;
import com.vibematch.model.enums.YoutubeShortConfidence;
import com.vibematch.service.youtube.YoutubeCandidateBatchAnalysisService;
import com.vibematch.service.youtube.YoutubeCandidateQueryService;
import com.vibematch.service.youtube.YoutubeChannelSyncService;
import com.vibematch.service.youtube.YoutubeCommentService;
import com.vibematch.service.youtube.YoutubeStreamingAnalysisService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * REST boundary for YouTube channel discovery, Short-candidate queries, and emotion analysis.
 * <p>
 * The controller validates transport payloads and delegates workflow rules to the YouTube
 * services. Analysis requests use the same batch coordinator even when only one candidate
 * is supplied, preserving creator-level locking and chronological profile weighting across
 * both API shapes.
 * </p>
 *
 * @author Gabriel Chetty
 * @version 2.0
 * @since 2026-08-09
 */
@RestController
@RequestMapping("/api/v1/youtube")
public class YoutubeController {

    @org.springframework.beans.factory.annotation.Autowired
    private com.vibematch.service.youtube.YoutubeCandidateAnalysisService individualAnalysis;
    @org.springframework.beans.factory.annotation.Autowired
    private com.vibematch.service.youtube.YoutubeAnalysisPersistenceService analysisPersistence;

    @GetMapping("/short-candidates/{candidateId}/timeline")
    public com.vibematch.dto.youtube.VideoTimeline timeline(@PathVariable UUID candidateId) { return analysisPersistence.timeline(candidateId); }

    /** {@link SseEmitter} timeout: 10 minutes, generous enough for Imentiv's polling queue. */
    private static final long STREAM_TIMEOUT_MS = 600_000L;

    private final YoutubeChannelSyncService channelSyncService;
    private final YoutubeCandidateQueryService candidateQueryService;
    private final YoutubeCandidateBatchAnalysisService candidateBatchAnalysisService;
    private final YoutubeStreamingAnalysisService streamingAnalysisService;
    private final YoutubeCommentService commentService;

    /**
     * Creates the YouTube API boundary with its discovery, query, and analysis workflows.
     *
     * @param channelSyncService service that discovers and persists channel uploads
     * @param candidateQueryService service that reads persisted Short candidates
     * @param candidateBatchAnalysisService coordinator for ordered Gemini analysis
     * @param streamingAnalysisService coordinator for progress-streamed Gemini/Imentiv analysis
     * @param commentService service that retrieves public comments and replies
     */
    public YoutubeController(
            YoutubeChannelSyncService channelSyncService,
            YoutubeCandidateQueryService candidateQueryService,
            YoutubeCandidateBatchAnalysisService candidateBatchAnalysisService,
            YoutubeStreamingAnalysisService streamingAnalysisService,
            YoutubeCommentService commentService) {
        this.channelSyncService = channelSyncService;
        this.candidateQueryService = candidateQueryService;
        this.candidateBatchAnalysisService = candidateBatchAnalysisService;
        this.streamingAnalysisService = streamingAnalysisService;
        this.commentService = commentService;
    }

    /** Returns one page of public top-level comments for a YouTube video or Short. */
    @GetMapping("/videos/{videoId}/comments")
    public YoutubeCommentsResponse listComments(
            @PathVariable String videoId,
            @RequestParam(defaultValue = "100") int maxResults,
            @RequestParam(required = false) String pageToken) {
        return commentService.listComments(videoId, maxResults, pageToken);
    }

    /** Returns one page of replies, addressed by the top-level comment's commentId. */
    @GetMapping("/comments/{commentId}/replies")
    public YoutubeCommentsResponse listCommentReplies(
            @PathVariable String commentId,
            @RequestParam(defaultValue = "100") int maxResults,
            @RequestParam(required = false) String pageToken) {
        return commentService.listReplies(commentId, maxResults, pageToken);
    }

    /**
     * Synchronises a YouTube channel and persists the uploads classified as Short candidates.
     *
     * @param request validated channel identity, creator association, and scan depth
     * @return the persisted channel snapshot and discovered Short candidates
     */
    @PostMapping("/channels/sync")
    public YoutubeChannelSyncResponse syncChannel(
            @Valid @RequestBody YoutubeChannelSyncRequest request) {
        return channelSyncService.sync(request);
    }

    /**
     * Lists candidates for one YouTube account at or above the requested confidence level.
     *
     * @param accountId persisted YouTube account identifier
     * @param minConfidence minimum classification confidence to include
     * @param page zero-based result page
     * @param size requested page size
     * @return the requested page of Short candidates
     */
    @GetMapping("/accounts/{accountId}/short-candidates")
    public PagedResponse<YoutubeShortCandidateResponse> listCandidates(
            @PathVariable UUID accountId,
            @RequestParam(defaultValue = "MEDIUM") YoutubeShortConfidence minConfidence,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return candidateQueryService.list(accountId, minConfidence, page, size);
    }

    /**
     * Returns one persisted Short candidate by its internal identifier.
     *
     * @param candidateId candidate identifier
     * @return the candidate exposed to the creator-analysis UI
     */
    @GetMapping("/short-candidates/{candidateId}")
    public YoutubeShortCandidateResponse getCandidate(@PathVariable UUID candidateId) {
        return candidateQueryService.get(candidateId);
    }

    /**
     * Analyses one candidate through the ordered batch workflow.
     * <p>
     * Routing the single-item endpoint through the batch coordinator keeps its locking,
     * idempotency, and creator-profile weighting semantics identical to a batch request.
     * </p>
     *
     * @param candidateId candidate to analyse
     * @return the completed analysis and resulting creator emotion profile
     */
    @PostMapping("/short-candidates/{candidateId}/analyse")
    public YoutubeAnalysisResponse analyseCandidate(@PathVariable UUID candidateId, @RequestParam(defaultValue = "false") boolean refresh) {
        return refresh ? individualAnalysis.analyse(candidateId, true) : candidateBatchAnalysisService.analyse(List.of(candidateId)).latestAnalysis();
    }

    /**
     * Analyses candidates from one YouTube account in chronological order.
     * <p>
     * The service de-duplicates identifiers, serialises work per creator, and completes the
     * newest content last so the profile updater's recency weighting remains deterministic.
     * </p>
     *
     * @param request validated candidate identifiers belonging to one account
     * @return ordered per-candidate results plus the latest completed analysis
     */
    @PostMapping("/short-candidates/analyse-batch")
    public YoutubeBatchAnalysisResponse analyseCandidates(
            @Valid @RequestBody YoutubeBatchAnalysisRequest request) {
        return candidateBatchAnalysisService.analyse(request.candidateIds());
    }

    /**
     * Analyses one candidate the same way as {@link #analyseCandidate}, but streams progress
     * as server-sent events instead of returning a single response once everything completes.
     * <p>
     * This is in addition to, not a replacement for, the synchronous POST endpoint above;
     * both wait for Gemini before choosing companion sources or full Imentiv fallback,
     * and persist the same result.
     * Events: {@code analysis-started}, {@code gemini-complete} or {@code gemini-skipped},
     * {@code imentiv-complete} or
     * {@code imentiv-skipped}, plus the corresponding text events. Full fallback adds
     * {@code imentiv-fallback-started} and {@code imentiv-visual-complete} or
     * {@code imentiv-visual-skipped}, then {@code aggregation-complete}, or {@code analysis-failed}
     * in place of whichever events had not yet been sent when a fatal error occurred.
     * </p>
     *
     * @param candidateId candidate to analyse
     * @return an open event stream; the connection closes once analysis completes or fails
     */
    @GetMapping("/short-candidates/{candidateId}/analyse-stream")
    public SseEmitter analyseStream(@PathVariable UUID candidateId, @RequestParam(defaultValue = "false") boolean refresh) {
        SseEmitter emitter = new SseEmitter(STREAM_TIMEOUT_MS);

        CompletableFuture.runAsync(() -> {
            try {
                emitter.send(SseEmitter.event()
                        .name("analysis-started")
                        .data(Map.of(
                                "candidateId", candidateId.toString(),
                                "models", List.of("gemini", "imentiv"))));

                streamingAnalysisService.analyseWithProgress(candidateId, emitter, refresh);

                emitter.complete();
            } catch (Exception ex) {
                try {
                    String message = com.vibematch.service.youtube.AnalysisFailureDetails.message(ex);
                    emitter.send(SseEmitter.event().name("analysis-failed").data(Map.of("error", message)));
                    emitter.complete();
                } catch (Exception disconnected) { emitter.completeWithError(disconnected); }
            }
        });

        return emitter;
    }
}
