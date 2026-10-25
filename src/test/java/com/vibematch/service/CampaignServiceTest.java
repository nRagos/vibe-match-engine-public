package com.vibematch.service;

import com.vibematch.model.Brand;
import com.vibematch.model.Campaign;
import com.vibematch.model.Creator;
import com.vibematch.model.EmotionVector;
import com.vibematch.model.EmotionalProfile;
import com.vibematch.model.VibeMatchScore;
import com.vibematch.model.enums.CampaignStatus;
import com.vibematch.repository.BrandRepository;
import com.vibematch.repository.CampaignRepository;
import com.vibematch.repository.CreatorRepository;
import com.vibematch.repository.VibeMatchScoreRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CampaignServiceTest {

    private CampaignRepository campaignRepository;
    private CreatorRepository creatorRepository;
    private VibeMatchScoreRepository vibeMatchScoreRepository;
    private CreatorFilterService creatorFilterService;
    private RecordingVibeMatchService vibeMatchService;
    private CampaignService campaignService;

    @BeforeEach
    void setUp() {
        campaignRepository = mock(CampaignRepository.class);
        BrandRepository brandRepository = mock(BrandRepository.class);
        creatorRepository = mock(CreatorRepository.class);
        vibeMatchScoreRepository = mock(VibeMatchScoreRepository.class);
        creatorFilterService = mock(CreatorFilterService.class);
        vibeMatchService = new RecordingVibeMatchService();

        campaignService = new CampaignService(
                campaignRepository,
                brandRepository,
                creatorRepository,
                vibeMatchScoreRepository,
                vibeMatchService,
                creatorFilterService);
    }

    @Test
    void runMatchingScoresOnlyCachedCandidatesAndMovesCampaignToReviewing() {
        UUID campaignId = UUID.randomUUID();
        Campaign campaign = Campaign.builder()
                .id(campaignId)
                .name("Campus Launch")
                .status(CampaignStatus.APPROVED)
                .objective("Awareness")
                .proposition("Fresh energy")
                .brand(Brand.builder().name("Vibe").industry("Lifestyle").build())
                .targetEmotionalProfile(EmotionalProfile.builder()
                        .emotionalModel("PLUTCHIK")
                        .emotions(new EmotionVector(1, 0, 0, 0, 0, 0, 0, 0))
                        .build())
                .vibeMatchThreshold(new BigDecimal("0.70"))
                .contentCategories(new ArrayList<>())
                .platformRequirements(new ArrayList<>())
                .build();
        Creator first = Creator.builder().id(UUID.randomUUID()).name("First").emotionalProfile(currentProfile()).build();
        Creator second = Creator.builder().id(UUID.randomUUID()).name("Second").emotionalProfile(currentProfile()).build();
        List<UUID> cachedCandidateIds = List.of(first.getId(), second.getId());

        when(campaignRepository.findByIdWithEmotionalProfile(campaignId)).thenReturn(Optional.of(campaign));
        when(creatorFilterService.getCachedCandidates(campaignId)).thenReturn(cachedCandidateIds);
        when(creatorRepository.findWithEmotionalProfileByIdIn(cachedCandidateIds)).thenReturn(List.of(first, second));
        when(vibeMatchScoreRepository.findQualifyingScoresByCampaignId(campaignId)).thenReturn(List.of());

        campaignService.runMatching(campaignId);

        assertEquals(CampaignStatus.REVIEWING, campaign.getStatus());
        assertEquals(List.of(first, second), vibeMatchService.scoredCreators);
        assertEquals(List.of(campaign, campaign), vibeMatchService.scoredCampaigns);
        verify(campaignRepository).save(campaign);
        verify(vibeMatchScoreRepository).deleteByCampaignId(campaignId);
        verify(vibeMatchScoreRepository).findQualifyingScoresByCampaignId(campaignId);
    }

    @Test
    void runMatchingThrowsWhenNoFilterResultsAreCached() {
        UUID campaignId = UUID.randomUUID();
        Campaign campaign = Campaign.builder()
                .id(campaignId)
                .name("Campus Launch")
                .status(CampaignStatus.APPROVED)
                .objective("Awareness")
                .proposition("Fresh energy")
                .brand(Brand.builder().name("Vibe").industry("Lifestyle").build())
                .targetEmotionalProfile(EmotionalProfile.builder()
                        .emotionalModel("PLUTCHIK")
                        .emotions(new EmotionVector(1, 0, 0, 0, 0, 0, 0, 0))
                        .build())
                .vibeMatchThreshold(new BigDecimal("0.70"))
                .contentCategories(new ArrayList<>())
                .platformRequirements(new ArrayList<>())
                .build();

        when(campaignRepository.findByIdWithEmotionalProfile(campaignId)).thenReturn(Optional.of(campaign));
        when(creatorFilterService.getCachedCandidates(campaignId)).thenReturn(null);

        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> campaignService.runMatching(campaignId));

        assertTrue(ex.getMessage().contains("Run filtering before matching"));
        assertTrue(vibeMatchService.scoredCreators.isEmpty());
        verify(vibeMatchScoreRepository, never()).deleteByCampaignId(campaignId);
        verify(creatorRepository, never()).findWithEmotionalProfileByIdIn(anyList());
    }

    private EmotionalProfile currentProfile() {
        return EmotionalProfile.builder().emotionalModel(CreatorEmotionalProfileBuilder.EMOTIONAL_MODEL_VERSION)
            .emotions(new EmotionVector(1, 0, 0, 0, 0, 0, 0, 0)).build();
    }

    private static class RecordingVibeMatchService extends VibeMatchService {

        private final List<Creator> scoredCreators = new ArrayList<>();
        private final List<Campaign> scoredCampaigns = new ArrayList<>();

        RecordingVibeMatchService() {
            super(null);
        }

        @Override
        public VibeMatchScore calculateAndSave(Creator creator, Campaign campaign) {
            scoredCreators.add(creator);
            scoredCampaigns.add(campaign);
            return VibeMatchScore.builder()
                    .creator(creator)
                    .campaign(campaign)
                    .build();
        }
    }
}
