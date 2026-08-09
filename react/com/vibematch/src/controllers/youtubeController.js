/**
 * Provides the frontend API contracts used to discover YouTube Shorts and run
 * creator emotion analysis without leaking transport details into the page.
 *
 * @author Gabriel Chetty
 * @version 2.0
 * @since 2026-08-09
 */
import axios from "axios";

const API_BASE = "http://localhost:8080/api/v1";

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

// prefer the backend's actionable detail, then its general message, before the
// caller's context-specific fallback
export function apiErrorMessage(error, fallback) {
    return error?.response?.data?.detail
        ?? error?.response?.data?.message
        ?? fallback;
}
