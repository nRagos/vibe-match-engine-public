import axios from "axios";
import { CreateCampaignDTO }   from "../dto/CreateCampaignDTO";
import { CampaignResponseDTO } from "../dto/CampaignResponseDTO";
import { CreatorProfileDTO }   from "../dto/CreatorProfileDTO";

const API_BASE = "http://localhost:8080/api/v1";

// POST /api/v1/campaigns — called by NewCampaignPage on submit
export async function submitCampaign(formData) {
    const dto = new CreateCampaignDTO(formData);
    const response = await axios.post(`${API_BASE}/campaigns`, dto);
    return CampaignResponseDTO.from(response.data);
}

// GET /api/v1/campaigns — called by ViewCampaignsPage on mount
export async function fetchCampaigns() {
    const response = await axios.get(`${API_BASE}/campaigns`);
    return CampaignResponseDTO.fromList(response.data);
}

// GET /api/v1/campaigns/{id}/creators — called by CreatorShortlistPage when a campaign is opened
export async function fetchCreatorsForCampaign(campaignId) {
    const response = await axios.get(`${API_BASE}/campaigns/${campaignId}/creators`);
    return CreatorProfileDTO.fromList(response.data);
}

// POST /api/v1/campaigns/{id}/match — runs matching and returns the shortlist
export async function runMatchingForCampaign(campaignId) {
    const response = await axios.post(`${API_BASE}/campaigns/${campaignId}/match`);
    return CreatorProfileDTO.fromList(response.data);
}
