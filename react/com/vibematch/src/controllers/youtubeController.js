/**
 * Provides the frontend API contracts used to discover YouTube Shorts and run
 * creator emotion analysis without leaking transport details into the page.
 *
 * @author Gabriel Chetty
 * @version 2.0
 * @since 2026-08-09
 */
import axios from "axios";
import { API_BASE } from "../config";

// Preparation only: the backend does not run an emotion provider yet.
export async function prepareYoutubeComments(candidateId) {
    const response = await axios.post(`${API_BASE}/youtube/short-candidates/${candidateId}/comments/prepare`);
    return response.data;
}

export async function fetchYoutubeCommentPreparation(candidateId, signal) {
    const response = await axios.get(`${API_BASE}/youtube/short-candidates/${candidateId}/comments/status`, { signal });
    return response.data;
}

// GET /api/v1/creators — searches the creator picker and unwraps its paged response
export async function fetchCreators(query = "") {
    const response = await axios.get(`${API_BASE}/creators`, {
        params: { query, page: 0, size: 50 },
    });
    return response.data.content ?? [];
}

// POST /api/v1/youtube/channels/sync — refreshes a channel and returns likely
// Shorts oldest first. creatorId links an existing creator; null starts a new one.
export async function syncYoutubeChannel({ handle, creatorId, displayName, maxVideos }) {
    const response = await axios.post(`${API_BASE}/youtube/channels/sync`, {
        handle,
        creatorId: creatorId || null,
        displayName: displayName?.trim() || null,
        maxVideos: Number(maxVideos),
    });
    return response.data;
}

// POST /api/v1/youtube/short-candidates/{id}/analyse — analyses one persisted
// candidate; kept as the single-item contract alongside the batch workflow
export async function analyseYoutubeCandidate(candidateId) {
    const response = await axios.post(
        `${API_BASE}/youtube/short-candidates/${candidateId}/analyse`,
    );
    return response.data;
}

// POST /api/v1/youtube/short-candidates/analyse-batch — analyses the selected
// candidates chronologically so the backend can rebuild one recency-weighted profile
export async function analyseYoutubeCandidates(candidateIds) {
    const response = await axios.post(
        `${API_BASE}/youtube/short-candidates/analyse-batch`,
        { candidateIds },
    );
    return response.data;
}

// A dropped stream switches to read-only polling. Never reopen this GET automatically:
// it starts analysis, and reopening a refresh could submit another provider job.
export function analyseWithStream(candidateId, callbacks, refresh = false) {
    const baseUrl = `${API_BASE}/youtube/short-candidates/${candidateId}`;
    const eventSource = new EventSource(`${baseUrl}/analyse-stream${refresh ? "?refresh=true" : ""}`);
    const closeTransport = eventSource.close.bind(eventSource);
    const statusRequest = new AbortController();
    let closed = false;
    let recovering = false;
    let pollTimer;
    let recoveryTimer;
    let requestedAt;

    function close() {
        if (closed) return;
        closed = true;
        clearTimeout(streamTimer);
        clearTimeout(pollTimer);
        clearTimeout(recoveryTimer);
        statusRequest.abort();
        closeTransport();
    }
    function fail(message) {
        if (closed) return;
        close();
        callbacks.onFailed?.({ message });
    }
    function complete(result) {
        if (closed) return;
        close();
        callbacks.onAggregationComplete?.(result);
    }
    async function pollStatus() {
        try {
            const { data } = await axios.get(`${baseUrl}/analysis`, { signal: statusRequest.signal, timeout: 10_000 });
            if (closed) return;
            if (data.analysisState === "ANALYSED" && data.result) {
                // A refresh must never recover the snapshot that preceded this request.
                if (refresh && !requestedAt) {
                    fail("The connection closed before the refresh could be confirmed. Reopen this video to check its saved analysis.");
                    return;
                }
                if (!refresh || Date.parse(data.result.analysedAt) >= Date.parse(requestedAt)) {
                    complete(data.result);
                    return;
                }
            }
            if (["FAILED", "INTERRUPTED"].includes(data.analysisState)
                    && (!refresh || !requestedAt || Date.parse(data.analysisStartedAt) >= Date.parse(requestedAt))) {
                fail(data.failureDetails || "Analysis was interrupted. Retry to resume the saved provider job.");
                return;
            }
        } catch (failure) {
            if (closed) return;
            if ([400, 401, 403, 404].includes(failure.response?.status)) {
                fail(apiErrorMessage(failure, "Could not check the saved analysis. Reopen this creator and try again."));
                return;
            }
            // Temporary network/server failures do not resubmit analysis or hide saved work.
        }
        if (!closed) pollTimer = setTimeout(pollStatus, 3_000);
    }
    function recover() {
        if (closed || recovering) return;
        recovering = true;
        closeTransport();
        clearTimeout(streamTimer);
        callbacks.onReconnecting?.();
        recoveryTimer = setTimeout(() => fail("The connection could not be restored. Retry to check or resume the saved analysis."), 600_000);
        void pollStatus();
    }
    const streamTimer = setTimeout(recover, 600_000);
    eventSource.close = close;
    const events = {
        "analysis-started": "onStarted",
        "gemini-complete": "onGeminiComplete",
        "gemini-skipped": "onGeminiSkipped",
        "imentiv-fallback-started": "onImentivFallbackStarted",
        "imentiv-visual-complete": "onImentivVisualComplete",
        "imentiv-visual-skipped": "onImentivVisualSkipped",
        "imentiv-complete": "onImentivComplete",
        "imentiv-skipped": "onImentivSkipped",
        "text-complete": "onTextComplete",
        "text-skipped": "onTextSkipped",
    };
    for (const [event, callback] of Object.entries(events)) {
        eventSource.addEventListener(event, e => {
            if (closed) return;
            const data = JSON.parse(e.data);
            if (event === "analysis-started") requestedAt = data.requestedAt;
            callbacks[callback]?.(data);
        });
    }
    eventSource.addEventListener("aggregation-complete", e => complete(JSON.parse(e.data)));
    eventSource.addEventListener("analysis-failed", e => {
        if (closed) return;
        close();
        callbacks.onFailed?.(JSON.parse(e.data));
    });
    eventSource.onerror = recover;
    return eventSource;
}
// prefer the backend's actionable detail, then its general message, before the
// caller's context-specific fallback
export function apiErrorMessage(error, fallback) {
    const detail = error?.response?.data?.detail
        ?? error?.response?.data?.error
        ?? error?.response?.data?.message;
    if (detail != null) return detail;
    if (!error?.response && (error?.code === "ERR_NETWORK" || error?.message === "Network Error")) {
        const localOrigin = API_BASE?.match(/^https?:\/\/(?:localhost|127\.0\.0\.1|\[::1\])(?::\d+)?(?=\/|$)/i)?.[0];
        if (import.meta.env.DEV && localOrigin) {
            return `Cannot reach the local backend at ${localOrigin}. Start the backend and check its startup log, then try again.`;
        }
        return "Cannot reach VibeMatch. Check your connection and try again.";
    }
    return fallback;
}

export async function fetchVideoTimeline(candidateId, signal) {
    return (await axios.get(`${API_BASE}/youtube/short-candidates/${candidateId}/timeline`, { signal })).data;
}
