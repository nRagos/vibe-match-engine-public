package com.vibematch.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.vibematch.service.exception.SuggestionException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.http.*;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class GeminiCampaignVibeSuggestionServiceTest {
    private final ObjectMapper mapper = new ObjectMapper();
    private final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    private final GeminiCampaignVibeSuggestionService service = new GeminiCampaignVibeSuggestionService(builder,mapper,"fixture-key","gemini-3.8-flash");

    private String envelope(String payload, String finish) throws Exception {
        int split = payload.length()/2;
        return mapper.writeValueAsString(Map.of("modelVersion","provider-build", "candidates",List.of(Map.of("finishReason",finish,"content",Map.of("parts",List.of(
                Map.of("thought",true,"text","private thought"), Map.of("text",payload.substring(0,split),"thoughtSignature","metadata"),Map.of("text",payload.substring(split))))))));
    }
    private String validPayload() { return "{\"usable\":true,\"summary\":\"Calm reassurance\",\"rejectionReason\":\"\",\"weights\":{\"joy\":12.5,\"trust\":80,\"fear\":0,\"surprise\":0,\"sadness\":0,\"disgust\":0,\"anger\":0,\"anticipation\":5}}"; }
    @Test void acceptsProviderMetadataAndMultipleTextPartsAndCachesIdenticalBriefs() throws Exception {
        server.expect(requestTo("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent"))
                .andExpect(method(HttpMethod.POST)).andExpect(jsonPath("$.generationConfig.temperature").doesNotExist())
                .andExpect(jsonPath("$.generationConfig.responseSchema.properties.weights.properties.trust.maximum").value(100))
                .andRespond(withSuccess(envelope(validPayload(),"STOP"),MediaType.APPLICATION_JSON));
        var result = service.suggest("A reassuring home insurance campaign");
        assertTrue(result.isUsable()); assertEquals(80,result.getEmotionalProfile().getTrust());
        assertEquals(12.5,result.getEmotionalProfile().getJoy()); assertEquals(8,result.getEmotionalProfile().values().size());
        assertSame(result,service.suggest("A reassuring home insurance campaign")); server.verify();
    }
    @Test void rejectsPartialSuggestionsWithoutManufacturingMissingEmotions() throws Exception {
        String partial = validPayload().replace(",\"anticipation\":5","");
        server.expect(anything()).andRespond(withSuccess(envelope(partial,"STOP"),MediaType.APPLICATION_JSON));
        assertEquals("INVALID_PROVIDER_RESPONSE",assertThrows(SuggestionException.class,()->service.suggest("gym ad")).code);
    }
    @Test void rejectsTruncationAndMalformedJson() throws Exception {
        server.expect(anything()).andRespond(withSuccess(envelope(validPayload(),"MAX_TOKENS"),MediaType.APPLICATION_JSON));
        server.expect(anything()).andRespond(withSuccess(envelope("{broken","STOP"),MediaType.APPLICATION_JSON));
        assertThrows(SuggestionException.class,()->service.suggest("beach"));
        assertThrows(SuggestionException.class,()->service.suggest("winter")); server.verify();
    }
    @Test void handlesUnusableBriefWithoutReturningAnEditableProfile() throws Exception {
        server.expect(anything()).andRespond(withSuccess(envelope("{\"usable\":false,\"rejectionReason\":\"Describe the mood\"}","STOP"),MediaType.APPLICATION_JSON));
        var result=service.suggest("zxzxzx");assertFalse(result.isUsable());assertNull(result.getEmotionalProfile());
    }
    @Test void distinguishesQuotaAndModelConfigurationFailures() {
        server.expect(anything()).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
        server.expect(anything()).andRespond(withStatus(HttpStatus.NOT_FOUND));
        assertEquals("QUOTA_EXCEEDED",assertThrows(SuggestionException.class,()->service.suggest("beach")).code);
        assertEquals("PROVIDER_CONFIGURATION",assertThrows(SuggestionException.class,()->service.suggest("gym")).code);
    }
    @Test void missingCredentialsAreExplicit() {
        var missing = new GeminiCampaignVibeSuggestionService(RestClient.builder(),mapper,"","model");
        assertEquals("NOT_CONFIGURED",assertThrows(SuggestionException.class,()->missing.suggest("beach")).code);
    }
    @Test @EnabledIfEnvironmentVariable(named="VIBEMATCH_LIVE_SUGGESTION",matches="true")
    void realBriefReturnsEightEditableStrengths() {
        var live = new GeminiCampaignVibeSuggestionService(RestClient.builder(),mapper,System.getenv("GEMINI_API_KEY"),System.getenv().getOrDefault("GEMINI_MODEL","gemini-3.8-flash"));
        var result = live.suggest("A joyful summer beach campaign for a sunscreen brand, with reassuring safety advice and anticipation for a holiday.");
        assertTrue(result.isUsable());assertTrue(result.getEmotionalProfile().isValidTarget());assertEquals(8,result.getEmotionalProfile().values().size());
    }
}
