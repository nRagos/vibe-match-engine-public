package com.vibematch.service;

import com.vibematch.dto.*;
import com.vibematch.model.*;
import com.vibematch.model.enums.CampaignStatus;
import com.vibematch.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CampaignEmotionEditingTest {
    private final CampaignRepository campaigns = mock(CampaignRepository.class);
    private final VibeMatchScoreRepository scores = mock(VibeMatchScoreRepository.class);
    private final CreatorFilterService filters = mock(CreatorFilterService.class);
    private final CampaignService service = new CampaignService(campaigns, mock(BrandRepository.class), mock(CreatorRepository.class), scores, mock(VibeMatchService.class), filters);
    private final UUID id = UUID.randomUUID();
    private final Instant previousTime = Instant.parse("2026-10-25T12:30:00Z");
    private final EmotionalProfileDTO strengths = new EmotionalProfileDTO(75.25,40.0,0.0,0.0,0.0,0.0,0.0,10.0);
    private Campaign campaign;

    @BeforeEach void setUp() {
        campaign = Campaign.builder().id(id).name("Summer").status(CampaignStatus.REVIEWING).updatedAt(previousTime)
                .vibeMatchThreshold(new BigDecimal(".7")).targetEmotionalProfile(EmotionalProfile.builder()
                        .emotionalModel(CreatorEmotionalProfileBuilder.EMOTIONAL_MODEL_VERSION).emotions(strengths.toVector()).updatedAt(previousTime).build()).build();
        when(campaigns.findByIdForUpdate(id)).thenReturn(Optional.of(campaign));
        when(campaigns.save(any())).thenAnswer(call -> call.getArgument(0));
        when(scores.countByCampaignIdAndMeetsThresholdTrue(id)).thenReturn(8L);
    }

    @Test void changedStrengthsClearMatchesAndReturnTheCampaignToApproved() {
        var response = service.reviewEmotionalProfile(id, new EmotionalProfileDTO(80.125,40.0,0.0,0.0,0.0,0.0,0.0,10.0));
        assertEquals(80.125, response.getEmotionalProfile().getJoy());
        assertEquals(40, response.getEmotionalProfile().getTrust());
        assertEquals("APPROVED", response.getStatus()); assertEquals(0, response.getCreatorCount());
        assertNotEquals(previousTime, campaign.getUpdatedAt());
        assertEquals(campaign.getUpdatedAt(), campaign.getTargetEmotionalProfile().getUpdatedAt());
        assertEquals(new BigDecimal(".7"), campaign.getVibeMatchThreshold());
        verify(scores).deleteByCampaignId(id); verify(filters).evictCachedCandidates(id);
    }

    @Test void unchangedCurrentStrengthsPreserveMatchesStatusAndTimestamps() {
        var response = service.reviewEmotionalProfile(id, strengths);
        assertEquals(8, response.getCreatorCount()); assertEquals("REVIEWING", response.getStatus());
        assertEquals(previousTime, campaign.getUpdatedAt());
        assertEquals(previousTime, campaign.getTargetEmotionalProfile().getUpdatedAt());
        verify(campaigns, never()).save(any()); verify(scores, never()).deleteByCampaignId(any()); verifyNoInteractions(filters);
    }

    @Test void suggestionOnlyChangesPreserveTheExistingScoresAndProfileTime() throws Exception {
        var mapper = new com.fasterxml.jackson.databind.ObjectMapper().findAndRegisterModules();
        var body = new LinkedHashMap<String,Object>(strengths.values());
        body.put("campaignSuggestion", CampaignSuggestion.manual());
        var request = mapper.readValue(mapper.writeValueAsString(body), CampaignEmotionReviewDTO.class);
        var response = service.reviewEmotionalProfile(id, request);
        assertEquals(CampaignSuggestion.manual(), response.getCampaignSuggestion());
        assertEquals(8, response.getCreatorCount()); assertEquals("REVIEWING", response.getStatus());
        assertEquals(previousTime, campaign.getTargetEmotionalProfile().getUpdatedAt());
        verify(scores, never()).deleteByCampaignId(any()); verifyNoInteractions(filters);
    }

    @Test void legacyReviewInvalidatesEvenWhenTheStrengthsAreUnchanged() {
        campaign.setEmotionReviewRequired(true);
        var response = service.reviewEmotionalProfile(id, strengths);
        assertFalse(response.isEmotionReviewRequired()); assertEquals("APPROVED", response.getStatus());
        assertEquals(0, response.getCreatorCount());
        verify(scores).deleteByCampaignId(id); verify(filters).evictCachedCandidates(id);
    }

    @ParameterizedTest @EnumSource(value = CampaignStatus.class, names = {"PENDING_APPROVAL","MATCHING","FINALISED","ARCHIVED"})
    void rejectsReadOnlyStatusesWithoutChangingAnything(CampaignStatus status) {
        campaign.setStatus(status);
        assertThrows(IllegalStateException.class, () -> service.reviewEmotionalProfile(id, strengths));
        verify(campaigns, never()).save(any()); verifyNoInteractions(scores, filters);
        assertEquals(previousTime, campaign.getUpdatedAt());
    }

    @ParameterizedTest @EnumSource(value = CampaignStatus.class, names = {"APPROVED","REVIEWING"})
    void acceptsBothEditableStatuses(CampaignStatus status) {
        campaign.setStatus(status);
        assertDoesNotThrow(() -> service.reviewEmotionalProfile(id, strengths));
    }

    @Test void roundTrippingFloatingPointStrengthsDoesNotInvalidateScores() {
        campaign.getTargetEmotionalProfile().getEmotions().setWeight(com.vibematch.model.enums.ProfileEmotions.JOY, .123456789);
        var roundTrip = EmotionalProfileDTO.fromVector(campaign.getTargetEmotionalProfile().getEmotions());
        assertEquals(8, service.reviewEmotionalProfile(id, roundTrip).getCreatorCount());
        verify(scores, never()).deleteByCampaignId(any());
    }
}
