package com.vibematch.integration;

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
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Full-context integration test for {@link CreatorFilterService}, run against a
 * real Hibernate-backed H2 database (the {@code integration} profile) instead of
 * mocks, so the {@code EXISTS}-subquery specifications in
 * {@link com.vibematch.repository.specifications.CreatorFilterSpecifications} are
 * actually translated and executed by Hibernate, and the Caffeine-backed
 * {@code campaign-candidates} cache from {@code application.yml} is exercised for
 * real rather than mocked out.
 * <p>
 * {@code ddl-auto=create-drop} creates the H2 schema once for the whole test class
 * run rather than per test method, so without isolation, creators saved by one test
 * remain visible to the next. The class is {@code @Transactional} so each
 * {@code @Test} method runs in its own transaction that Spring's test framework
 * rolls back afterward, keeping the two scenarios independent.
 * </p>
 *
 * @author Karabo Motsileng
 * @version 1.0
 * @since 2026-07-20
 */
@SpringBootTest(properties = "gemini.api-key=test-gemini-key")
@ActiveProfiles("integration")
@Transactional
class CreatorFilterServiceIT {

    @Autowired
    private CreatorFilterService creatorFilterService;

    @Autowired
    private CampaignRepository campaignRepository;

    @Autowired
    private BrandRepository brandRepository;

    @Autowired
    private CreatorRepository creatorRepository;

    @Test
    void filterAppliesToggleableDimensionsAndCachesResult() {
        Campaign campaign = saveCampaign("Campus Launch", true, "fashion");
        UUID campaignId = campaign.getId();

        Creator qualifying = saveCreator("Qualifying Creator", "fashion", 5_000L, true);
        Creator disqualified = saveCreator("Disqualified Creator", "tech", 200_000L, false);

        // Baseline only: both creators are present on the campaign's required
        // platform (Instagram), so neither is excluded yet.
        List<UUID> baseline = creatorFilterService.filter(campaignId, Set.of());
        assertEquals(2, baseline.size());
        assertEquals(Set.of(qualifying.getId(), disqualified.getId()), Set.copyOf(baseline));

        // All three toggleable dimensions active: the disqualified creator fails
        // category overlap, follower range, AND verification simultaneously.
        List<UUID> filtered = creatorFilterService.filter(campaignId, Set.of(
                FilterDimension.CONTENT_CATEGORY,
                FilterDimension.FOLLOWER_RANGE,
                FilterDimension.VERIFICATION_BADGE));
        assertEquals(1, filtered.size());
        assertEquals(List.of(qualifying.getId()), filtered);

        // filter() is @CachePut, so the cache now holds that same result — both
        // its size (matchCount) and its content.
        List<UUID> cached = creatorFilterService.getCachedCandidates(campaignId);
        assertEquals(filtered.size(), cached.size());
        assertEquals(filtered, cached);

        // A campaign that was never filtered has no cache entry.
        assertNull(creatorFilterService.getCachedCandidates(UUID.randomUUID()));
    }

    @Test
    void verificationDimensionHasNoEffectWhenCampaignDoesNotRequireIt() {
        // verificationBadgeRequired = false this time.
        Campaign campaign = saveCampaign("Non-Verified Launch", false, "tech");
        UUID campaignId = campaign.getId();

        Creator unverified = saveCreator("Unverified Creator", "tech", 5_000L, false);

        // VERIFICATION_BADGE is toggled on, but the campaign never asked for it,
        // so the unverified creator must still qualify.
        List<UUID> filtered = creatorFilterService.filter(campaignId, Set.of(
                FilterDimension.CONTENT_CATEGORY,
                FilterDimension.VERIFICATION_BADGE));
        assertEquals(List.of(unverified.getId()), filtered);
    }

    private Campaign saveCampaign(String name, boolean verificationBadgeRequired, String contentCategory) {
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
                .contentCategories(new ArrayList<>(List.of(contentCategory)))
                .verificationBadgeRequired(verificationBadgeRequired)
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

    private Creator saveCreator(String name, String contentCategory, long followerCount, boolean verified) {
        Creator creator = Creator.builder()
                .name(name)
                .contentCategories(new ArrayList<>(List.of(contentCategory)))
                .build();
        creator.addSocialMediaAccount(
                new InstagramAccount(name.toLowerCase().replace(" ", "_"), followerCount,
                        new BigDecimal("0.05"), verified));
        return creatorRepository.save(creator);
    }
}
