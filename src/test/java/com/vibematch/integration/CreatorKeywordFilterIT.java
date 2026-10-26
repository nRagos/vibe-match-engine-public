package com.vibematch.integration;

import com.vibematch.dto.youtube.YoutubeChannelSyncRequest;
import com.vibematch.dto.youtube.YoutubeChannelSyncResponse;
import com.vibematch.model.*;
import com.vibematch.model.enums.*;
import com.vibematch.repository.BrandRepository;
import com.vibematch.repository.CampaignRepository;
import com.vibematch.repository.CreatorRepository;
import com.vibematch.service.CreatorEmotionalProfileBuilder;
import com.vibematch.service.CreatorFilterService;
import com.vibematch.service.youtube.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Exercises saved metadata from real channel persistence through filtering and its HTTP endpoint.
 * All video metadata is synthetic; no YouTube or emotion-analysis client is invoked.
 *
 * @author Gabriel Chetty
 */
@SpringBootTest(properties = "gemini.api-key=test-gemini-key")
@AutoConfigureMockMvc
@ActiveProfiles("integration")
@Transactional
class CreatorKeywordFilterIT {
    private static final Set<FilterDimension> BOTH = Set.of(FilterDimension.CONTENT_CATEGORY, FilterDimension.FOLLOWER_RANGE);
    @Autowired CreatorFilterService filters;
    @Autowired YoutubeChannelSyncPersistenceService sync;
    @Autowired CreatorRepository creators;
    @Autowired CampaignRepository campaigns;
    @Autowired BrandRepository brands;
    @Autowired MockMvc mvc;

    @ParameterizedTest
    @ValueSource(strings = {"title", "description", "tag"})
    void searchesEachSavedVideoFieldBeforeAnyAnalysis(String source) throws Exception {
        var imported = sample(key(), source.equals("title") ? "#FASHION tips" : "Unrelated title",
                source.equals("description") ? "Everyday FASHION ideas" : null,
                source.equals("tag") ? List.of("Fashion") : List.of());
        assertTrue(creators.findById(imported.creatorId()).orElseThrow().getContentCategories().isEmpty());
        var campaign = campaign(Set.of("fashion"));

        mvc.perform(post("/api/v1/campaigns/{id}/filter-creators", campaign.getId())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.matchCount").value(1))
                .andExpect(jsonPath("$.candidateIds[0]").value(imported.creatorId().toString()));
        assertEquals(List.of(imported.creatorId()), filters.getCachedCandidates(campaign.getId()));
    }

    @Test
    void matchesLegacyCategoriesWithoutCaseOrPaddingRestrictions() {
        var campaign = campaign(Set.of("fashion"));
        var creator = creators.save(Creator.builder().name("Manual creator")
                .contentCategories(new ArrayList<>(List.of("  FASHION tips  "))).build());
        creator.addSocialMediaAccount(new YoutubeAccount("@manual", 5000L, BigDecimal.ZERO, false));
        creators.saveAndFlush(creator);
        assertEquals(List.of(creator.getId()), filters.filter(campaign.getId(), BOTH));
        // Old records with categories but no keyword collection remain usable.
        campaign.getKeywords().clear();
        campaigns.saveAndFlush(campaign);
        assertEquals(List.of(creator.getId()), filters.filter(campaign.getId(), BOTH));
    }

    @Test
    void matchesAnyKeywordAndDoesNotDuplicateCreatorsAcrossFields() {
        var fashion = sample(key(), "Fashion tips", "Fashion advice", List.of("fashion", "FASHION"));
        var travel = sample(key(), "Daily vlog", null, List.of("travel"));
        sample(key(), "Gaming highlights", null, List.of("gaming"));
        var campaign = campaign(Set.of("fashion", "travel"));
        assertEquals(Set.of(fashion.creatorId(), travel.creatorId()), Set.copyOf(filters.filter(campaign.getId(), BOTH)));
        assertEquals(2, filters.filter(campaign.getId(), BOTH).size());
    }

    @Test
    void rejectsSubstringsAndPhrasesThatOnlyExistAcrossDifferentFields() {
        sample(key(), "Party outfit", "Daily routine", List.of("gaming"));
        assertTrue(filters.filter(campaign(Set.of("art")).getId(), BOTH).isEmpty());
        sample(key(), "Skin", "Care", List.of("routine"));
        var phrase = campaign(Set.of("skin care"));
        assertTrue(filters.filter(phrase.getId(), BOTH).isEmpty());
        var valid = sample(key(), "SKIN\n CARE routine", null, List.of());
        assertEquals(List.of(valid.creatorId()), filters.filter(phrase.getId(), BOTH));
    }

    @Test
    void emptyOrDisabledKeywordsRetainPlatformAndFollowerChecks() {
        var inRange = sample(key(), "Unrelated video", null, List.of());
        var outOfRange = creators.save(Creator.builder().name("Too large").build());
        outOfRange.addSocialMediaAccount(new YoutubeAccount("@large", 200000L, BigDecimal.ZERO, false));
        creators.saveAndFlush(outOfRange);
        var otherPlatform = creators.save(Creator.builder().name("Other platform").build());
        otherPlatform.addSocialMediaAccount(new InstagramAccount("@instagram", 5000L, BigDecimal.ZERO, false));
        creators.saveAndFlush(otherPlatform);
        assertEquals(List.of(inRange.creatorId()), filters.filter(campaign(Set.of()).getId(), BOTH));
        var keywords = campaign(Set.of("fashion"));
        assertTrue(filters.filter(keywords.getId(), BOTH).isEmpty());
        assertEquals(List.of(inRange.creatorId()), filters.filter(keywords.getId(), Set.of(FilterDimension.FOLLOWER_RANGE)));
        assertEquals(Set.of(inRange.creatorId(), outOfRange.getId()), Set.copyOf(filters.filter(keywords.getId(), Set.of())));
    }

    @Test
    void synchronisingChangedMetadataInvalidatesBothPositiveAndNegativeCachedResults() {
        String key = key();
        var imported = sample(key, "Gaming", null, List.of());
        var campaign = campaign(Set.of("fashion"));
        assertTrue(filters.filter(campaign.getId(), BOTH).isEmpty());
        assertNotNull(filters.getCachedCandidates(campaign.getId()));
        sample(key, "Fashion tips", null, List.of());
        assertNull(filters.getCachedCandidates(campaign.getId()));
        assertEquals(List.of(imported.creatorId()), filters.filter(campaign.getId(), BOTH));
        sample(key, "Gaming", null, List.of());
        assertNull(filters.getCachedCandidates(campaign.getId()));
        assertTrue(filters.filter(campaign.getId(), BOTH).isEmpty());
    }

    private Campaign campaign(Set<String> keywords) {
        var brand = brands.save(Brand.builder().name("Keyword brand").industry("Lifestyle").build());
        var campaign = Campaign.builder().name("Keyword campaign").brand(brand)
                .objective("Awareness").proposition("Campaign intent").status(CampaignStatus.APPROVED)
                .targetEmotionalProfile(EmotionalProfile.builder()
                        .emotionalModel(CreatorEmotionalProfileBuilder.EMOTIONAL_MODEL_VERSION)
                        .emotions(new EmotionVector(.8, .4, 0, 0, 0, 0, 0, .1)).build())
                .keywords(new java.util.HashSet<>(keywords)).contentCategories(new ArrayList<>(keywords))
                .vibeMatchThreshold(new BigDecimal("0.70")).platformRequirements(new ArrayList<>()).build();
        campaign.getPlatformRequirements().add(PlatformRequirement.builder().campaign(campaign).platform(Platform.YOUTUBE)
                .minFollowersOrSubscribers(1000.0).maxFollowersOrSubscribers(10000.0)
                .minEngagementRate(BigDecimal.ZERO).required(true).build());
        return campaigns.saveAndFlush(campaign);
    }

    private YoutubeChannelSyncResponse sample(String key, String title, String description, List<String> tags) {
        Instant now = Instant.parse("2026-10-26T10:00:00Z");
        var video = new YoutubeVideoSnapshot("video-" + key, title, description, tags,
                null, now.minusSeconds(60), 30, 100L, 10L, 1L, "public", "none");
        var channel = new YoutubeChannelSnapshot("UC" + key, "Creator", "@creator" + key,
                null, "UU" + key, 5000, false, 10000, 10);
        return sync.persist(new YoutubeChannelSyncRequest("@creator" + key, null, "Creator", 10), "creator" + key,
                new YoutubeChannelScan(channel, List.of(video)),
                List.of(new ClassifiedYoutubeVideo(video, new YoutubeShortClassification(YoutubeShortConfidence.HIGH, "Test metadata"))), now);
    }

    private String key() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }
}
