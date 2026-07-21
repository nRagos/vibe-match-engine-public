package com.vibematch.repository.specifications;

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
import com.vibematch.model.enums.Platform;
import com.vibematch.repository.BrandRepository;
import com.vibematch.repository.CampaignRepository;
import com.vibematch.repository.CreatorRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Unit tests for each {@link CreatorFilterSpecifications} factory method in
 * isolation, against a real Hibernate-backed H2 database.
 * <p>
 * {@code @DataJpaTest} wraps every test method in a transaction that Spring rolls
 * back automatically, so — unlike {@code CreatorFilterServiceIntegrationTest},
 * which needed an explicit {@code @Transactional} to avoid cross-test data
 * leakage — no extra isolation setup is required here.
 * </p>
 * <p>
 * {@code @AutoConfigureTestDatabase(replace = NONE)} keeps {@code @DataJpaTest}
 * from substituting its own anonymous embedded database; instead it uses exactly
 * what the {@code integration} profile configures ({@code application-integration.yml}:
 * H2 with {@code ddl-auto=create-drop}, Flyway disabled), consistent with every
 * other integration test in this project.
 * </p>
 *
 * @author Karabo Motsileng
 * @version 1.0
 * @since 2026-07-21
 */
@DataJpaTest
@ActiveProfiles("integration")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class CreatorFilterSpecificationsTest {

    @Autowired
    private CreatorRepository creatorRepository;

    @Autowired
    private CampaignRepository campaignRepository;

    @Autowired
    private BrandRepository brandRepository;

    @Test
    void hasPresenceOnAnyRequiredPlatformMatchesOnlyCreatorsOnThosePlatforms() {
        Creator onInstagram = saveCreatorWithAccount("Instagram Creator",
                new InstagramAccount("ig", 5_000L, BigDecimal.ZERO, false));
        Creator onTiktokOnly = saveCreatorWithAccount("TikTok Creator",
                new TiktokAccount("tt", 5_000L, BigDecimal.ZERO, false));

        Specification<Creator> spec = CreatorFilterSpecifications.hasPresenceOnAnyRequiredPlatform(
                Set.of(Platform.INSTAGRAM));

        assertEquals(Set.of(onInstagram.getId()), idsOf(creatorRepository.findAll(spec)));
    }

    @Test
    void hasPresenceOnAnyRequiredPlatformWithEmptySetImposesNoRestriction() {
        Creator onInstagram = saveCreatorWithAccount("Instagram Creator 2",
                new InstagramAccount("ig2", 5_000L, BigDecimal.ZERO, false));
        Creator onTiktokOnly = saveCreatorWithAccount("TikTok Creator 2",
                new TiktokAccount("tt2", 5_000L, BigDecimal.ZERO, false));

        Specification<Creator> spec = CreatorFilterSpecifications.hasPresenceOnAnyRequiredPlatform(Set.of());

        assertEquals(Set.of(onInstagram.getId(), onTiktokOnly.getId()), idsOf(creatorRepository.findAll(spec)));
    }

    @Test
    void hasCategoryOverlapMatchesOnlySharedCategories() {
        Creator fashionCreator = saveCreatorWithCategory("Fashion Creator", "fashion");
        Creator techCreator = saveCreatorWithCategory("Tech Creator", "tech");

        Specification<Creator> spec = CreatorFilterSpecifications.hasCategoryOverlap(Set.of("fashion"));

        assertEquals(Set.of(fashionCreator.getId()), idsOf(creatorRepository.findAll(spec)));
    }

    @Test
    void hasAnyVerifiedAccountMatchesOnlyVerifiedCreatorsRegardlessOfPlatform() {
        Creator verifiedOnTiktok = saveCreatorWithAccount("Verified Creator",
                new TiktokAccount("verified_tt", 5_000L, BigDecimal.ZERO, true));
        Creator unverified = saveCreatorWithAccount("Unverified Creator",
                new InstagramAccount("unverified_ig", 5_000L, BigDecimal.ZERO, false));

        Specification<Creator> spec = CreatorFilterSpecifications.hasAnyVerifiedAccount();

        assertEquals(Set.of(verifiedOnTiktok.getId()), idsOf(creatorRepository.findAll(spec)));
    }

    @Test
    void meetsFollowerRangeOnRequiredPlatformsMatchesOnlyAccountsWithinThatPlatformsRange() {
        Campaign campaign = saveCampaignWithInstagramRequirement(1_000.0, 100_000.0);
        Creator inRange = saveCreatorWithAccount("In Range Creator",
                new InstagramAccount("in_range", 5_000L, BigDecimal.ZERO, false));
        Creator outOfRange = saveCreatorWithAccount("Out Of Range Creator",
                new InstagramAccount("out_of_range", 200_000L, BigDecimal.ZERO, false));
        Creator wrongPlatform = saveCreatorWithAccount("Wrong Platform Creator",
                new TiktokAccount("wrong_platform", 5_000L, BigDecimal.ZERO, false));

        Specification<Creator> spec = CreatorFilterSpecifications.meetsFollowerRangeOnRequiredPlatforms(
                campaign.getId());

        assertEquals(Set.of(inRange.getId()), idsOf(creatorRepository.findAll(spec)));
    }

    private Set<UUID> idsOf(List<Creator> creators) {
        return creators.stream().map(Creator::getId).collect(Collectors.toSet());
    }

    private Creator saveCreatorWithAccount(String name, SocialMediaAccount account) {
        Creator creator = Creator.builder().name(name).build();
        creator.addSocialMediaAccount(account);
        return creatorRepository.save(creator);
    }

    private Creator saveCreatorWithCategory(String name, String category) {
        Creator creator = Creator.builder()
                .name(name)
                .contentCategories(new ArrayList<>(List.of(category)))
                .build();
        return creatorRepository.save(creator);
    }

    private Campaign saveCampaignWithInstagramRequirement(double minFollowers, double maxFollowers) {
        Brand brand = brandRepository.save(Brand.builder()
                .name("Spec Test Brand")
                .industry("Lifestyle")
                .campaigns(new ArrayList<>())
                .build());

        Campaign campaign = Campaign.builder()
                .name("Spec Test Campaign")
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
                .minFollowersOrSubscribers(minFollowers)
                .maxFollowersOrSubscribers(maxFollowers)
                .minEngagementRate(BigDecimal.ZERO)
                .required(true)
                .build();
        campaign.getPlatformRequirements().add(instagramRequirement);

        return campaignRepository.save(campaign);
    }
}
