package com.vibematch.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.vibematch.model.Brand;
import com.vibematch.model.Campaign;
import com.vibematch.model.Creator;
import com.vibematch.model.EmotionVector;
import com.vibematch.model.EmotionalProfile;
import com.vibematch.model.InstagramAccount;
import com.vibematch.model.PlatformRequirement;
import com.vibematch.model.enums.CampaignStatus;
import com.vibematch.model.enums.FilterDimension;
import com.vibematch.model.enums.Platform;
import com.vibematch.repository.BrandRepository;
import com.vibematch.repository.CampaignRepository;
import com.vibematch.repository.CreatorRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * HTTP-level integration test for {@code POST /api/v1/campaigns/{id}/filter-creators},
 * driven through {@link MockMvc} against a real Hibernate-backed H2 database (the
 * {@code integration} profile) rather than mocking {@code CreatorFilterService}.
 * <p>
 * Covers the same request-shape questions Postman-based manual verification did in
 * earlier steps — omitted vs. explicit {@code activeDimensions}, and a nonexistent
 * campaign id — but as a repeatable automated test.
 * </p>
 *
 * @author Karabo Motsileng
 * @version 1.0
 * @since 2026-07-21
 */
@SpringBootTest(properties = "gemini.api-key=test-gemini-key")
@AutoConfigureMockMvc
@ActiveProfiles("integration")
@Transactional
class FilterCreatorsEndpointIT {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private CampaignRepository campaignRepository;

    @Autowired
    private BrandRepository brandRepository;

    @Autowired
    private CreatorRepository creatorRepository;

    @Test
    void omittedActiveDimensionsDefaultsToBoth() throws Exception {
        Campaign campaign = saveCampaign("Omitted Dimensions Campaign");
        Creator qualifying = saveCreator("Qualifying Creator", 5_000L);

        mockMvc.perform(post("/api/v1/campaigns/{id}/filter-creators", campaign.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.candidateIds", hasSize(1)))
                .andExpect(jsonPath("$.candidateIds[0]").value(qualifying.getId().toString()))
                .andExpect(jsonPath("$.matchCount").value(1))
                .andExpect(jsonPath("$.activeDimensions", hasSize(2)))
                .andExpect(jsonPath("$.activeDimensions", containsInAnyOrder(
                        "CONTENT_CATEGORY", "FOLLOWER_RANGE")));
    }

    @Test
    void explicitActiveDimensionsSubsetIsEchoedBackAndApplied() throws Exception {
        Campaign campaign = saveCampaign("Explicit Dimensions Campaign");
        saveCreator("Wrong Category Creator", 5_000L, "tech");

        String body = objectMapper.writeValueAsString(
                new FilterRequestBody(List.of(FilterDimension.CONTENT_CATEGORY)));

        // Campaign requires "fashion" (see saveCampaign), and the only seeded
        // creator is "tech", so the CONTENT_CATEGORY dimension excludes them.
        mockMvc.perform(post("/api/v1/campaigns/{id}/filter-creators", campaign.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.candidateIds", hasSize(0)))
                .andExpect(jsonPath("$.matchCount").value(0))
                .andExpect(jsonPath("$.activeDimensions", hasSize(1)))
                .andExpect(jsonPath("$.activeDimensions[0]").value("CONTENT_CATEGORY"));
    }

    @Test
    void nonexistentCampaignReturns404WithJsonBody() throws Exception {
        UUID missingId = UUID.randomUUID();

        mockMvc.perform(post("/api/v1/campaigns/{id}/filter-creators", missingId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("Campaign not found: " + missingId));
    }

    private Campaign saveCampaign(String name) {
        Brand brand = brandRepository.save(Brand.builder()
                .name(name + " Brand")
                .industry("Lifestyle")
                .campaigns(new ArrayList<>())
                .build());

        Campaign campaign = Campaign.builder()
                .name(name)
                .status(CampaignStatus.APPROVED)
                .objective("Awareness")
                .proposition("Fresh energy")
                .brand(brand)
                .targetEmotionalProfile(EmotionalProfile.builder()
                        .emotionalModel("PLUTCHIK")
                        .emotions(new EmotionVector(1, 0, 0, 0, 0, 0, 0, 0))
                        .build())
                .vibeMatchThreshold(new BigDecimal("0.70"))
                .contentCategories(new ArrayList<>(List.of("fashion")))
                .platformRequirements(new ArrayList<>())
                .build();

        PlatformRequirement instagramRequirement = PlatformRequirement.builder()
                .campaign(campaign)
                .platform(Platform.INSTAGRAM)
                .minFollowersOrSubscribers(1_000.0)
                .maxFollowersOrSubscribers(100_000.0)
                .minEngagementRate(BigDecimal.ZERO)
                .required(true)
                .build();
        campaign.getPlatformRequirements().add(instagramRequirement);

        return campaignRepository.save(campaign);
    }

    private Creator saveCreator(String name, long followerCount) {
        return saveCreator(name, followerCount, "fashion");
    }

    private Creator saveCreator(String name, long followerCount, String contentCategory) {
        Creator creator = Creator.builder()
                .name(name)
                .contentCategories(new ArrayList<>(List.of(contentCategory)))
                .build();
        creator.addSocialMediaAccount(
                new InstagramAccount(name.toLowerCase().replace(" ", "_"), followerCount,
                        new BigDecimal("0.05"), false));
        return creatorRepository.save(creator);
    }

    /** Mirrors {@code FilterRequestDTO}'s JSON shape for request-body construction. */
    private record FilterRequestBody(List<FilterDimension> activeDimensions) {
    }
}
