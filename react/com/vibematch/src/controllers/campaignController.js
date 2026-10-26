import axios from "axios";
import { CreateCampaignDTO }   from "../dto/CreateCampaignDTO";
import { CampaignResponseDTO } from "../dto/CampaignResponseDTO";
import { CreatorProfileDTO }   from "../dto/CreatorProfileDTO";
import { API_BASE }            from "../config";

// POST /api/v1/campaigns — called by NewCampaignPage on submit
export async function submitCampaign(formData) {
    const dto = new CreateCampaignDTO(formData);
    const response = await axios.post(`${API_BASE}/campaigns`, dto);
    return CampaignResponseDTO.from(response.data);
}

// GET /api/v1/campaigns?page&size&query — one page at a time, so the backend only loads
// and maps the rows we're about to draw instead of every campaign that exists
export async function fetchCampaigns(page = 0, size = 20, query = "") {
    const response = await axios.get(`${API_BASE}/campaigns`, { params: { page, size, query } });
    const body = response.data;
    return {
        campaigns: CampaignResponseDTO.fromList(body.content ?? []),
        page: body.page ?? 0,
        size: body.size ?? size,
        totalElements: body.totalElements ?? 0,
        totalPages: body.totalPages ?? 0,
    };
}

// DELETE /api/v1/campaigns/{id} — removes the campaign and everything hanging off it
export async function deleteCampaign(campaignId) {
    await axios.delete(`${API_BASE}/campaigns/${campaignId}`);
}

// GET /api/v1/campaigns/{id}/creators — called by CreatorShortlistPage when a campaign is opened
export async function fetchCreatorsForCampaign(campaignId) {
    const response = await axios.get(`${API_BASE}/campaigns/${campaignId}/creators`);
    return CreatorProfileDTO.fromList(response.data);
}

// POST /api/v1/campaigns/{id}/filter-creators — must run before matching, /match 409s
// without its cached candidate list. null activeDimensions means "all of them"
export async function filterCreatorsForCampaign(campaignId, activeDimensions) {
    const response = await axios.post(
        `${API_BASE}/campaigns/${campaignId}/filter-creators`,
        { activeDimensions }
    );
    return response.data; // { candidateIds, matchCount, activeDimensions }
}

// POST /api/v1/campaigns/{id}/match — scores the filtered candidates, returns those over threshold
export async function runMatchingForCampaign(campaignId) {
    const response = await axios.post(`${API_BASE}/campaigns/${campaignId}/match`);
    return CreatorProfileDTO.fromList(response.data);
}

// POST /api/v1/campaigns/suggest-vibe — brief in, eight vibe weights out. a suggestion, not a lock
export async function suggestVibeWeights(description) {
    const response = await axios.post(`${API_BASE}/campaigns/suggest-vibe`, { description });
    return response.data; // { emotionalProfile: {...eight axes}, summary }
}
export async function reviewCampaignEmotions(id, emotionalProfile, campaignSuggestion = null) {
    const response = await axios.patch(`${API_BASE}/campaigns/${id}/emotional-profile`, { ...emotionalProfile, campaignSuggestion });
    return CampaignResponseDTO.from(response.data);
}
