package com.vibematch.service.youtube;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import java.io.IOException;
import java.util.UUID;
/**
 * Adapts the shared analysis workflow into server-sent progress events.
 * <p>
 * Scoring and persistence remain in the candidate-analysis pipeline so streamed
 * and ordinary REST requests apply the same source and profile rules. Transport
 * cleanup closes the event stream independently of the persisted analysis state.
 * </p>
 *
 * @author Gabriel Chetty
 */
@Service
public class YoutubeStreamingAnalysisService {
    private final YoutubeCandidateAnalysisService analysis;
    public YoutubeStreamingAnalysisService(YoutubeCandidateAnalysisService analysis) { this.analysis = analysis; }
    public void analyseWithProgress(UUID id, SseEmitter emitter) { analyseWithProgress(id, emitter, false); }
    public void analyseWithProgress(UUID id, SseEmitter emitter, boolean refresh) {
        analysis.analyse(id, refresh, (event, data) -> {
            try { emitter.send(SseEmitter.event().name(event).data(data)); }
            catch (IOException | IllegalStateException ignored) { /* Analysis continues after disconnect. */ }
        });
    }
}
