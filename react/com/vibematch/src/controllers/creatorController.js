import axios from "axios";
import { CreatorEmotionHeatmapDTO } from "../dto/CreatorEmotionHeatmapDTO";

const API_BASE = import.meta.env.VITE_API_BASE;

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
