package com.vibematch.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.vibematch.dto.EmotionalProfileDTO;
import com.vibematch.model.*;
import com.vibematch.repository.CreatorRepository;
import com.vibematch.service.*;
import com.vibematch.service.youtube.YoutubeDataApiClient;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Real local controllers/services/database; all inference and external data clients are replaced with mocks. */
@SpringBootTest(properties = {"gemini.api-key=", "imentiv.api-key=", "youtube.api-key="})
@AutoConfigureMockMvc
@ActiveProfiles("integration")
@Transactional
@org.springframework.test.context.jdbc.Sql("classpath:audience-test-schema.sql")
class NonAiWorkflowTest {
    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper mapper;
    @Autowired private CreatorRepository creators;
    @Autowired private jakarta.persistence.EntityManager entities;
    @MockitoBean private GeminiGenerateContentClient gemini;
    @MockitoBean private ImentivAudioEmotionService audio;
    @MockitoBean private ImentivTextEmotionService text;
    @MockitoBean private YoutubeDataApiClient youtube;

    @BeforeEach void resetProviderObservations() { clearInvocations(gemini,audio,text,youtube); }
    @AfterEach void noExternalAnalysisOrDataCalls() { verifyNoInteractions(gemini,audio,text,youtube); }

    // MockMvc otherwise shares one persistence context across all requests in this rollback-only test.
    // Flush and detach at mutation boundaries to exercise the persistence behaviour of separate HTTP requests.
    private void requestCompleted() { entities.flush(); entities.clear(); }

    private Map<String,Object> manualCampaign() {
        Map<String,Object> body = new LinkedHashMap<>();
        body.put("campaignName","QA Summer"); body.put("brand","QA Brand"); body.put("description","Manually configured QA campaign");
        body.put("launchDate",LocalDate.now().plusDays(14).toString()); body.put("vibeThreshold",70);
        body.put("platformRequirements",List.of(Map.of("platform","YouTube","followerMin",0,"followerMax",1000000)));
        body.put("keywords",List.of()); body.put("emotionalProfile",new EmotionalProfileDTO(80.0,40.0,0.0,0.0,0.0,0.0,0.0,10.0).values());
        return body;
    }

    @Test void manualCreateBrowseFilterMatchEditAndDeleteWorkWithoutAi() throws Exception {
        var creator = Creator.builder().name("QA Creator").emotionalProfile(EmotionalProfile.builder()
                .emotionalModel(CreatorEmotionalProfileBuilder.EMOTIONAL_MODEL_VERSION)
                .emotions(new EmotionalProfileDTO(80.0,40.0,0.0,0.0,0.0,0.0,0.0,10.0).toVector()).updatedAt(Instant.now()).build()).build();
        creator.addSocialMediaAccount(new YoutubeAccount("@qa-creator",12000L,BigDecimal.ZERO,false));
        creator = creators.saveAndFlush(creator);
        var response = mvc.perform(post("/api/v1/campaigns").contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(manualCampaign())))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.campaignSuggestion.origin").value("MANUAL")).andReturn();
        String id = mapper.readTree(response.getResponse().getContentAsString()).path("id").asText();
        requestCompleted();
        mvc.perform(get("/api/v1/campaigns").param("query","QA Summer")).andExpect(status().isOk()).andExpect(jsonPath("$.content[0].id").value(id));
        mvc.perform(get("/api/v1/creators/browse").param("query","QA Creator")).andExpect(status().isOk()).andExpect(jsonPath("$.content[0].name").value("QA Creator"));
        mvc.perform(get("/api/v1/creators/{id}",creator.getId())).andExpect(status().isOk()).andExpect(jsonPath("$.name").value("QA Creator"));
        mvc.perform(get("/api/v1/creators/{id}/emotion-heatmap",creator.getId())).andExpect(status().isOk());
        mvc.perform(get("/api/v1/creators/{id}/content",creator.getId())).andExpect(status().isOk()).andExpect(content().json("[]"));
        mvc.perform(post("/api/v1/campaigns/{id}/filter-creators",id).contentType(MediaType.APPLICATION_JSON).content("{\"activeDimensions\":[]}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.matchCount").value(1));
        mvc.perform(post("/api/v1/campaigns/{id}/match",id)).andExpect(status().isOk()).andExpect(jsonPath("$[0].vibeMatchScore").value(100.0));
        requestCompleted();
        mvc.perform(get("/api/v1/campaigns/{id}/creators",id)).andExpect(status().isOk()).andExpect(jsonPath("$[0].name").value("QA Creator"));
        mvc.perform(get("/api/v1/stats/dashboard")).andExpect(status().isOk()).andExpect(jsonPath("$.creatorsTracked").value(1));
        var changed = new EmotionalProfileDTO(65.125,40.0,0.0,0.0,0.0,0.0,0.0,10.0);
        mvc.perform(patch("/api/v1/campaigns/{id}/emotional-profile",id).contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(changed.values())))
                .andExpect(status().isOk()).andExpect(jsonPath("$.creatorCount").value(0)).andExpect(jsonPath("$.emotionalProfile.joy").value(65.125));
        requestCompleted();
        mvc.perform(get("/api/v1/campaigns/{id}/creators",id)).andExpect(status().isOk()).andExpect(content().json("[]"));
        mvc.perform(delete("/api/v1/campaigns/{id}",id)).andExpect(status().isNoContent());
        requestCompleted();
        assertTrue(creators.existsById(creator.getId()));
        mvc.perform(delete("/api/v1/creators/{id}",creator.getId())).andExpect(status().isNoContent());
        requestCompleted();
        assertFalse(creators.existsById(creator.getId()));
    }

    @Test void invalidManualCampaignsReturnUsefulClientErrors() throws Exception {
        var body = manualCampaign(); body.put("campaignName"," ");
        mvc.perform(post("/api/v1/campaigns").contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(body))).andExpect(status().isBadRequest());
        body = manualCampaign(); body.put("campaignName","x".repeat(256));
        mvc.perform(post("/api/v1/campaigns").contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(body))).andExpect(status().isBadRequest());
        body = manualCampaign(); body.put("brand","x".repeat(256));
        mvc.perform(post("/api/v1/campaigns").contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(body))).andExpect(status().isBadRequest());
        for (var range : List.of(Map.of("platform","YouTube","followerMin",-1,"followerMax",100),
                Map.of("platform","YouTube","followerMin",200,"followerMax",100))) {
            body = manualCampaign(); body.put("platformRequirements",List.of(range));
            mvc.perform(post("/api/v1/campaigns").contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(body))).andExpect(status().isBadRequest());
        }
    }

    @Test void unknownCreatorsAndCampaignsReturnNotFound() throws Exception {
        mvc.perform(get("/api/v1/creators/{id}",UUID.randomUUID())).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/campaigns/not-a-uuid/creators")).andExpect(status().isNotFound());
    }
}
