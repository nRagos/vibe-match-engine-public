package com.vibematch.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.vibematch.dto.*;
import com.vibematch.model.*;
import com.vibematch.repository.*;
import org.junit.jupiter.api.Test;
import java.time.Instant;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CampaignExplainabilityTest {
    private final CampaignRepository campaigns=mock(CampaignRepository.class);
    private final BrandRepository brands=mock(BrandRepository.class);
    private final VibeMatchScoreRepository scores=mock(VibeMatchScoreRepository.class);
    private final CreatorFilterService filters=mock(CreatorFilterService.class);
    private final CampaignService service=new CampaignService(campaigns,brands,mock(CreatorRepository.class),scores,mock(VibeMatchService.class),filters);
    private final ObjectMapper mapper=new ObjectMapper().findAndRegisterModules();

    private CampaignSuggestion suggestion() {
        var profile=new EmotionalProfileDTO(75.0,25.0,0.0,0.0,0.0,0.0,0.0,0.0);
        Map<String,EmotionRationale> reasons=new LinkedHashMap<>();
        profile.values().keySet().forEach(key -> reasons.put(key,new EmotionRationale("Interpretation of the cheerful brief.","",true)));
        return new CampaignSuggestion("AI","A cheerful beach campaign",profile.values(),"Joyful reassurance",reasons,"test-model","test-prompt",Instant.parse("2026-10-25T12:30:00Z"));
    }
    private void stubCreation() {
        when(brands.findByName("Brand")).thenReturn(Optional.of(Brand.builder().name("Brand").build()));
        when(campaigns.save(any())).thenAnswer(call -> call.getArgument(0));
    }
    @Test void savesOriginalSuggestionWhileKeepingTheManagersEditedStrengths() throws Exception {
        stubCreation();
        var request=CreateCampaignDTO.builder().campaignName("Beach").brand("Brand")
                .emotionalProfile(new EmotionalProfileDTO(90.0,25.0,0.0,0.0,0.0,0.0,0.0,0.0)).campaignSuggestion(suggestion()).build();
        var response=service.createCampaign(request);
        var reopened=mapper.readValue(mapper.writeValueAsString(response),CampaignResponseDTO.class);
        assertEquals(90,reopened.getEmotionalProfile().getJoy());
        assertEquals(75,reopened.getCampaignSuggestion().emotionalProfile().get("joy"));
        assertTrue(reopened.getCampaignSuggestion().isValid());
        assertEquals(suggestion(),reopened.getCampaignSuggestion());
    }
    @Test void manualCampaignsAreDistinguishedFromLegacyCampaigns() {
        stubCreation();
        var response=service.createCampaign(CreateCampaignDTO.builder().campaignName("Manual").brand("Brand")
                .emotionalProfile(new EmotionalProfileDTO(80.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0)).build());
        assertEquals("MANUAL",response.getCampaignSuggestion().origin());
        assertNull(Campaign.builder().build().getCampaignSuggestion());
    }
    @Test void flatPatchBodyAcceptsOptionalRationaleAndInvalidatesScores() throws Exception {
        var original=suggestion();
        var body=new LinkedHashMap<String,Object>(original.emotionalProfile());
        body.put("joy",90.0);body.put("campaignSuggestion",original);
        var request=mapper.readValue(mapper.writeValueAsString(body),CampaignEmotionReviewDTO.class);
        var id=UUID.randomUUID();
        var campaign=Campaign.builder().id(id).name("Beach").status(com.vibematch.model.enums.CampaignStatus.REVIEWING).targetEmotionalProfile(EmotionalProfile.builder()
                .emotions(new EmotionalProfileDTO(10.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0).toVector()).build()).build();
        when(campaigns.findByIdForUpdate(id)).thenReturn(Optional.of(campaign));
        when(campaigns.save(any())).thenAnswer(call -> call.getArgument(0));
        var response=service.reviewEmotionalProfile(id,request);
        assertEquals(original,response.getCampaignSuggestion());
        assertEquals(90,response.getEmotionalProfile().getJoy());
        verify(scores).deleteByCampaignId(id);verify(filters).evictCachedCandidates(id);
        body.remove("campaignSuggestion");
        var oldClient=mapper.readValue(mapper.writeValueAsString(body),CampaignEmotionReviewDTO.class);
        assertEquals(original,service.reviewEmotionalProfile(id,oldClient).getCampaignSuggestion());
    }
    @Test void validatesRationaleMetadataAndKeepsModelAndTimeThroughJsonRoundTrips() throws Exception {
        var validator=jakarta.validation.Validation.buildDefaultValidatorFactory();
        try {
            assertTrue(validator.getValidator().validate(suggestion()).isEmpty());
            var invalid=new CampaignSuggestion("AI",suggestion().brief(),suggestion().emotionalProfile(),suggestion().summary(),Map.of(),"model","prompt",Instant.now());
            assertFalse(validator.getValidator().validate(invalid).isEmpty());
            assertEquals(suggestion(),mapper.readValue(mapper.writeValueAsString(suggestion()),CampaignSuggestion.class));
        } finally { validator.close(); }
    }
}
