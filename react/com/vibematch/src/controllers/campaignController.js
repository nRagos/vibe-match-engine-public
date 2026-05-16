import axios from "axios";

const API_BASE = "http://localhost:8080/api/v1";

// sends the full campaign payload (brief + vibe profile) to the Spring Boot backend
// Spring Boot then persists the campaign and its emotional profile together
export async function submitCampaign(formData) {
    const payload = {
        // Step 1: campaign brief
        campaignName: formData.campaignName,
        brand: formData.brand,
        description: formData.description,
        launchDate: formData.launchDate,
        budget: formData.budget || null,    // null if left blank (T.B.A)
        region: formData.region,
        followerRange: formData.followerRange,
        platforms: formData.platforms,

        // Step 2: emotional profile — the match engine reads these as weights
        emotionalProfile: {
            excitement:   formData.excitement,
            serenity:     formData.serenity,
            empowerment:  formData.empowerment,
            playfulness:  formData.playfulness,
            warmth:       formData.warmth,
            authenticity: formData.authenticity,
            intensity:    formData.intensity,
            edginess:     formData.edginess,
            inspiration:  formData.inspiration,
            seriousness:  formData.seriousness,
        }
    };

    // TODO: uncomment when backend is ready
    // const response = await axios.post(`${API_BASE}/campaigns`, payload);
    // return response.data;

    console.log("submitCampaign payload:", payload);
}
