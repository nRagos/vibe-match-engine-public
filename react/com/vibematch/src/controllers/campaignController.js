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

// POST /api/v1/campaigns/{id}/filter-creators — narrows creators down to the ones
// eligible for this campaign. has to run before matching: the backend caches the
// candidate list and /match reads it, 409ing if there's nothing cached.
// pass null for activeDimensions to mean "all of them" (that's the backend default)
export async function filterCreatorsForCampaign(campaignId, activeDimensions) {
    const response = await axios.post(
        `${API_BASE}/campaigns/${campaignId}/filter-creators`,
        { activeDimensions }
    );
    return response.data; // { candidateIds, matchCount, activeDimensions }
}

// POST /api/v1/campaigns/{id}/match — scores the last filtered candidates and
// returns the ones clearing the campaign's threshold
export async function runMatchingForCampaign(campaignId) {
    const response = await axios.post(`${API_BASE}/campaigns/${campaignId}/match`);
    return CreatorProfileDTO.fromList(response.data);
}

// POST /api/v1/campaigns/suggest-vibe — turns a plain-language brief into the twelve
// vibe weights. suggestion only: StepTwo drops them onto the sliders and the manager
// is free to drag anything afterwards.
export async function suggestVibeWeights(description) {
    const response = await axios.post(`${API_BASE}/campaigns/suggest-vibe`, { description });
    return response.data; // { emotionalProfile: {...twelve axes}, summary }
}