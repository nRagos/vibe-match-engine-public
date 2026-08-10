import axios from "axios";
import { CreatorEmotionHeatmapDTO } from "../dto/CreatorEmotionHeatmapDTO";
import { CreatorProfileDTO } from "../dto/CreatorProfileDTO";

const API_BASE = "http://localhost:8080/api/v1";

// GET /api/v1/creators/{id}/emotion-heatmap — called by CreatorProfilePage on mount
export async function fetchCreatorEmotionHeatmap(creatorId) {
    const response = await axios.get(`${API_BASE}/creators/${creatorId}/emotion-heatmap`);
    return CreatorEmotionHeatmapDTO.from(response.data);
}

// GET /api/v1/creators/{id}/content — their analysed shorts, newest first
export async function fetchCreatorContent(creatorId, limit = 12) {
    const response = await axios.get(`${API_BASE}/creators/${creatorId}/content`, { params: { limit } });
    return response.data;
}

// GET /api/v1/creators/browse?page&size&query - one page at a time, same deal as campaigns
export async function fetchCreatorsPage(page = 0, size = 20, query = "") {
    const response = await axios.get(`${API_BASE}/creators/browse`, { params: { page, size, query } });
    const body = response.data;
    return {
        creators: CreatorProfileDTO.fromList(body.content ?? []),
        page: body.page ?? 0,
        size: body.size ?? size,
        totalElements: body.totalElements ?? 0,
        totalPages: body.totalPages ?? 0,
    };
}
