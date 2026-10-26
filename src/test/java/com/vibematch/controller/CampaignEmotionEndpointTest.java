package com.vibematch.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.vibematch.dto.EmotionalProfileDTO;
import com.vibematch.exception.ApiExceptionHandler;
import com.vibematch.model.*;
import com.vibematch.model.enums.CampaignStatus;
import com.vibematch.repository.*;
import com.vibematch.service.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import java.util.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class CampaignEmotionEndpointTest {
    private final UUID id = UUID.randomUUID();
    private final CampaignRepository campaigns = mock(CampaignRepository.class);
    private final VibeMatchScoreRepository scores = mock(VibeMatchScoreRepository.class);
    private final CreatorFilterService filters = mock(CreatorFilterService.class);
    private final ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();
    private MockMvc mvc;
    private Campaign campaign;
    private final EmotionalProfileDTO profile = new EmotionalProfileDTO(75.25,40.0,0.0,0.0,0.0,0.0,0.0,10.0);

    @BeforeEach void setUp() {
        var service = new CampaignService(campaigns, mock(BrandRepository.class), mock(CreatorRepository.class), scores, mock(VibeMatchService.class), filters);
        mvc = MockMvcBuilders.standaloneSetup(new CampaignController(service, filters, mock(GeminiCampaignVibeSuggestionService.class)))
                .setControllerAdvice(new ApiExceptionHandler()).setMessageConverters(new MappingJackson2HttpMessageConverter(mapper)).build();
        campaign = Campaign.builder().id(id).name("Summer").status(CampaignStatus.REVIEWING)
                .targetEmotionalProfile(EmotionalProfile.builder().emotionalModel(CreatorEmotionalProfileBuilder.EMOTIONAL_MODEL_VERSION).emotions(profile.toVector()).build()).build();
        when(campaigns.existsById(id)).thenReturn(true);
        when(campaigns.findByIdForUpdate(id)).thenReturn(Optional.of(campaign));
        when(campaigns.save(any())).thenAnswer(call -> call.getArgument(0));
    }

    @Test void keepsTheExistingFlatPatchContractAndReturnsUpdatedDecimalValues() throws Exception {
        var body = new LinkedHashMap<String,Object>(profile.values()); body.put("joy", 80.125);
        mvc.perform(patch("/api/v1/campaigns/{id}/emotional-profile", id).contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(body)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.emotionalProfile.joy").value(80.125))
                .andExpect(jsonPath("$.status").value("APPROVED")).andExpect(jsonPath("$.creatorCount").value(0));
        verify(scores).deleteByCampaignId(id);
    }

    @ParameterizedTest @EnumSource(value = CampaignStatus.class, names = {"PENDING_APPROVAL","MATCHING","FINALISED","ARCHIVED"})
    void returnsConflictForReadOnlyCampaigns(CampaignStatus status) throws Exception {
        campaign.setStatus(status);
        mvc.perform(patch("/api/v1/campaigns/{id}/emotional-profile", id).contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(profile.values())))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error").value(org.hamcrest.Matchers.containsString("APPROVED or REVIEWING")));
        verifyNoInteractions(scores, filters);
    }

    @Test void rejectsIncompleteOutOfRangeAndAllZeroProfiles() throws Exception {
        var invalid = new LinkedHashMap<String,Object>(profile.values()); invalid.put("joy", 100.01);
        var zero = new EmotionalProfileDTO(0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0).values();
        for (var body : List.of(Map.of("joy", 10.0), invalid, zero)) {
            mvc.perform(patch("/api/v1/campaigns/{id}/emotional-profile", id).contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(body)))
                    .andExpect(status().isBadRequest());
        }
        verify(campaigns, never()).findByIdForUpdate(any());
    }
}
