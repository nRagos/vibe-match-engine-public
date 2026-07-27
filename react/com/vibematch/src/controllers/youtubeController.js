import axios from "axios";

const API_BASE = "http://localhost:8080/api/v1";

export async function fetchCreators(query = "") {
    const response = await axios.get(`${API_BASE}/creators`, {
        params: { query, page: 0, size: 50 },
    });
    return response.data.content ?? [];
}

export async function syncYoutubeChannel({ handle, creatorId, displayName, maxVideos }) {
    const response = await axios.post(`${API_BASE}/youtube/channels/sync`, {
        handle,
        creatorId: creatorId || null,
        displayName: displayName?.trim() || null,
        maxVideos: Number(maxVideos),
    });
    return response.data;
}

export async function analyseYoutubeCandidate(candidateId) {
    const response = await axios.post(
        `${API_BASE}/youtube/short-candidates/${candidateId}/analyse`,
    );
    return response.data;
}

export function apiErrorMessage(error, fallback) {
    return error?.response?.data?.detail
        ?? error?.response?.data?.message
        ?? fallback;
}
