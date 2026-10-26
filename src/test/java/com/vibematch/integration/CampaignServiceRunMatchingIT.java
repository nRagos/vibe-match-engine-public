package com.vibematch.integration;

import com.vibematch.model.Brand;
import com.vibematch.model.Campaign;
import com.vibematch.model.Creator;
import com.vibematch.model.EmotionVector;
import com.vibematch.model.EmotionalProfile;
import com.vibematch.model.InstagramAccount;
import com.vibematch.model.PlatformRequirement;
import com.vibematch.model.SocialMediaAccount;
import com.vibematch.model.TiktokAccount;
import com.vibematch.model.enums.CampaignStatus;
import com.vibematch.model.enums.FilterDimension;
import com.vibematch.model.enums.Platform;
import com.vibematch.repository.BrandRepository;
import com.vibematch.repository.CampaignRepository;
import com.vibematch.repository.CreatorRepository;
import com.vibematch.repository.VibeMatchScoreRepository;
import com.vibematch.service.CampaignService;
import com.vibematch.service.CreatorFilterService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Integration test for {@link CampaignService#runMatching}'s dependency on the
 * {@code campaign-candidates} cache populated by
 * {@link CreatorFilterService#filter}, run against a real Hibernate-backed H2
 * database and the real Caffeine cache (the {@code integration} profile) rather
 * than mocks.
 * <p>
 * {@link com.vibematch.service.CampaignServiceTest} covers the same two scenarios
 * with mocked repositories and a mocked cache; this test exists to prove the
 * dependency holds through the real Spring Data {@code Specification} queries and
 * the real cache, not just through stubbed collaborators.
 * </p>
 *
 * @author Karabo Motsileng
 * @version 1.0
 * @since 2026-07-21
 */
@SpringBootTest(properties = "gemini.api-key=test-gemini-key")
@ActiveProfiles("integration")
@Transactional
@org.springframework.test.context.jdbc.Sql("classpath:audience-test-schema.sql")
class CampaignServiceRunMatchingIT {

    @Autowired
    private CampaignService campaignService;

    @Autowired
    private CreatorFilterService creatorFilterService;

    @Autowired
    private CampaignRepository campaignRepository;

    @Autowired
    private BrandRepository brandRepository;

    @Autowired
    private CreatorRepository creatorRepository;

    @Autowired
    private VibeMatchScoreRepository vibeMatchScoreRepository;

    @Test
    void runMatchingThrowsWhenFilterHasNeverRun() {
        Campaign campaign = saveCampaign("Never Filtered Campaign");

        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> campaignService.runMatching(campaign.getId()));

        assertTrue(ex.getMessage().contains("Run filtering before matching"));
        // Not asserting campaign.getStatus() here: runMatching() calls
        // markAsMatching() on the loaded entity before checking the cache, so the
        // in-memory object (identity-mapped to the same persistence context as
        // this test, since both share one @Transactional) already reflects that
        // mutation even though the surrounding transaction never commits it.
        assertEquals(0, vibeMatchScoreRepository.countByCampaignId(campaign.getId()));
    }

    @Test
    void runMatchingScoresOnlyCandidatesFilterCachedAndMovesCampaignToReviewing() {
        Campaign campaign = saveCampaign("Filtered Then Matched Campaign");
        UUID campaignId = campaign.getId();

        Creator onInstagram = saveCreatorWithAccount("Instagram Creator",
                new InstagramAccount("ig_run_matching", 5_000L, BigDecimal.ZERO, false));
        Creator onTiktokOnly = saveCreatorWithAccount("TikTok Only Creator",
                new TiktokAccount("tt_run_matching", 5_000L, BigDecimal.ZERO, false));

        // The campaign only requires Instagram, so the baseline platform-presence
        // filter (always applied, even with no toggleable dimensions active)
        // excludes the TikTok-only creator before matching ever runs.
        creatorFilterService.filter(campaignId, Set.of());

        campaignService.runMatching(campaignId);

        Campaign reloaded = campaignRepository.findById(campaignId).orElseThrow();
        assertEquals(CampaignStatus.REVIEWING, reloaded.getStatus());

        assertEquals(1, vibeMatchScoreRepository.countByCampaignId(campaignId));
        assertTrue(vibeMatchScoreRepository.findByCreatorId(onInstagram.getId()).stream()
                .anyMatch(score -> score.getCampaign().getId().equals(campaignId)));
        assertTrue(vibeMatchScoreRepository.findByCreatorId(onTiktokOnly.getId()).isEmpty());
    }

    @Test
    void rerunningMatchingRemovesScoresForCreatorsExcludedByCurrentFilters() {
        Campaign campaign = saveCampaign("Refiltered Campaign");
        UUID campaignId = campaign.getId();

        Creator fashionCreator = saveCreatorWithAccount("Fashion Creator",
                new InstagramAccount("ig_fashion_refilter", 5_000L, BigDecimal.ZERO, false));
        Creator techCreator = saveCreatorWithAccount("Tech Creator",
                new InstagramAccount("ig_tech_refilter", 5_000L, BigDecimal.ZERO, false));
        techCreator.getContentCategories().clear();
        techCreator.getContentCategories().add("tech");
        creatorRepository.save(techCreator);

        creatorFilterService.filter(campaignId, Set.of());
        campaignService.runMatching(campaignId);
        assertEquals(2, vibeMatchScoreRepository.countByCampaignId(campaignId));

        creatorFilterService.filter(campaignId, Set.of(FilterDimension.CONTENT_CATEGORY));
        campaignService.runMatching(campaignId);

        assertEquals(1, vibeMatchScoreRepository.countByCampaignId(campaignId));
        assertTrue(vibeMatchScoreRepository.findByCreatorId(fashionCreator.getId()).stream()
                .anyMatch(score -> score.getCampaign().getId().equals(campaignId)));
        assertTrue(vibeMatchScoreRepository.findByCreatorId(techCreator.getId()).isEmpty());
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
                        .emotionalModel(com.vibematch.service.CreatorEmotionalProfileBuilder.EMOTIONAL_MODEL_VERSION)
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

    private Creator saveCreatorWithAccount(String name, SocialMediaAccount account) {
        Creator creator = Creator.builder()
                .name(name)
                .emotionalProfile(EmotionalProfile.builder().emotionalModel(com.vibematch.service.CreatorEmotionalProfileBuilder.EMOTIONAL_MODEL_VERSION)
                        .emotions(new EmotionVector(.8,.2,0,0,0,0,0,0)).build())
                .contentCategories(new ArrayList<>(List.of("fashion")))
                .build();
        creator.addSocialMediaAccount(account);
        return creatorRepository.save(creator);
    }
}
