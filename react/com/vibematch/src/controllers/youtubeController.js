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

// GET /api/v1/youtube/short-candidates/{id}/analyse-stream: real time progress for the
// same Gemini-first analysis and Imentiv fallback used by the synchronous endpoints.
// Returns the open EventSource so the caller can close it once it is no longer needed.
export function analyseWithStream(candidateId, callbacks, refresh = false) {
    const url = `${API_BASE}/youtube/short-candidates/${candidateId}/analyse-stream${refresh ? "?refresh=true" : ""}`;
    const eventSource = new EventSource(url);

    eventSource.addEventListener("analysis-started", (e) => {
        callbacks.onStarted?.(JSON.parse(e.data));
    });

    eventSource.addEventListener("gemini-complete", (e) => {
        callbacks.onGeminiComplete?.(JSON.parse(e.data));
    });

    eventSource.addEventListener("gemini-skipped", (e) => {
        callbacks.onGeminiSkipped?.(JSON.parse(e.data));
    });

    eventSource.addEventListener("imentiv-fallback-started", (e) => {
        callbacks.onImentivFallbackStarted?.(JSON.parse(e.data));
    });

    eventSource.addEventListener("imentiv-visual-complete", (e) => {
        callbacks.onImentivVisualComplete?.(JSON.parse(e.data));
    });

    eventSource.addEventListener("imentiv-visual-skipped", (e) => {
        callbacks.onImentivVisualSkipped?.(JSON.parse(e.data));
    });

    eventSource.addEventListener("imentiv-complete", (e) => {
        callbacks.onImentivComplete?.(JSON.parse(e.data));
    });

    eventSource.addEventListener("imentiv-skipped", (e) => {
        callbacks.onImentivSkipped?.(JSON.parse(e.data));
    });

    eventSource.addEventListener("text-complete", (e) => {
        callbacks.onTextComplete?.(JSON.parse(e.data));
    });

    eventSource.addEventListener("text-skipped", (e) => {
        callbacks.onTextSkipped?.(JSON.parse(e.data));
    });

    eventSource.addEventListener("aggregation-complete", (e) => {
        callbacks.onAggregationComplete?.(JSON.parse(e.data));
    });

    eventSource.addEventListener("analysis-failed", (e) => {
        callbacks.onFailed?.(JSON.parse(e.data));
        eventSource.close();
    });

    eventSource.onerror = () => {
        callbacks.onFailed?.({ message: "Connection to analysis stream lost." });
        eventSource.close();
    };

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
