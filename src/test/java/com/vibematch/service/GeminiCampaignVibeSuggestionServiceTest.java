package com.vibematch.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.vibematch.service.exception.SuggestionException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.http.*;
import org.springframework.mock.http.client.MockClientHttpResponse;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import java.io.InputStream;
import java.net.SocketTimeoutException;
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
    private String validPayload() throws Exception {
        var payload = (com.fasterxml.jackson.databind.node.ObjectNode) mapper.readTree("{\"usable\":true,\"summary\":\"Calm reassurance\",\"rejectionReason\":\"\",\"weights\":{\"joy\":12.5,\"trust\":80,\"fear\":0,\"surprise\":0,\"sadness\":0,\"disgust\":0,\"anger\":0,\"anticipation\":5}}");
        var rationales = payload.putObject("rationales");
        for (var emotion : com.vibematch.model.enums.ProfileEmotions.values()) rationales.putObject(emotion.name().toLowerCase(Locale.ROOT))
                .put("reason", "An interpretation of the campaign context.").put("briefCue", "").put("inferred", true);
        return mapper.writeValueAsString(payload);
    }
    @Test void acceptsProviderMetadataAndMultipleTextPartsAndCachesIdenticalBriefs() throws Exception {
        server.expect(requestTo("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent"))
                .andExpect(method(HttpMethod.POST)).andExpect(jsonPath("$.generationConfig.temperature").doesNotExist())
                .andExpect(jsonPath("$.generationConfig.responseSchema.properties.weights.properties.trust.maximum").value(100))
                .andRespond(withSuccess(envelope(validPayload(),"STOP"),MediaType.APPLICATION_JSON));
        var result = service.suggest("A reassuring home insurance campaign");
        assertTrue(result.isUsable()); assertEquals(80,result.getEmotionalProfile().getTrust());
        assertEquals(12.5,result.getEmotionalProfile().getJoy()); assertEquals(8,result.getEmotionalProfile().values().size());
        assertEquals("provider-build",result.getModel());
        assertEquals(8, result.getRationales().size());
        assertNotNull(result.getGeneratedAt());
        assertEquals(GeminiCampaignVibeSuggestionService.PROMPT_VERSION, result.getPromptVersion());
        assertSame(result,service.suggest("A reassuring home insurance campaign")); server.verify();
    }
    @Test void rejectsPartialSuggestionsWithoutManufacturingMissingEmotions() throws Exception {
        String partial = validPayload().replace(",\"anticipation\":5","");
        server.expect(anything()).andRespond(withSuccess(envelope(partial,"STOP"),MediaType.APPLICATION_JSON));
        assertEquals("INVALID_PROVIDER_RESPONSE",assertThrows(SuggestionException.class,()->service.suggest("gym ad")).code);
    }
    @Test void rejectsMissingReasonsAndInventedBriefCues() throws Exception {
        var payload = (com.fasterxml.jackson.databind.node.ObjectNode) mapper.readTree(validPayload());
        payload.remove("rationales");
        server.expect(anything()).andRespond(withSuccess(envelope(mapper.writeValueAsString(payload),"STOP"),MediaType.APPLICATION_JSON));
        payload = (com.fasterxml.jackson.databind.node.ObjectNode) mapper.readTree(validPayload());
        ((com.fasterxml.jackson.databind.node.ObjectNode) payload.path("rationales").path("trust"))
                .put("inferred", false).put("briefCue", "words absent from the brief");
        server.expect(anything()).andRespond(withSuccess(envelope(mapper.writeValueAsString(payload),"STOP"),MediaType.APPLICATION_JSON));
        assertEquals("INVALID_PROVIDER_RESPONSE", assertThrows(SuggestionException.class, () -> service.suggest("beach")).code);
        assertEquals("INVALID_PROVIDER_RESPONSE", assertThrows(SuggestionException.class, () -> service.suggest("gym")).code);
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
    @Test void reportsObservedUnavailableResponseAndAllowsAnExplicitRetry() throws Exception {
        String fixture;
        try (var stream = Objects.requireNonNull(getClass().getResourceAsStream("/fixtures/gemini/campaign-unavailable.json"))) {
            fixture = new String(stream.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        }
        server.expect(method(HttpMethod.POST)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE)
                .contentType(MediaType.APPLICATION_JSON).body(fixture));
        server.expect(method(HttpMethod.POST)).andRespond(withSuccess(envelope(validPayload(),"STOP"),MediaType.APPLICATION_JSON));
        var failure = assertThrows(SuggestionException.class,()->service.suggest("A reassuring home insurance campaign"));
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE,failure.status);
        assertEquals("PROVIDER_UNAVAILABLE",failure.code);
        assertTrue(failure.getMessage().contains("HTTP 503"));
        assertTrue(failure.getMessage().contains("Your strengths have been kept."));
        assertFalse(failure.getMessage().contains("Spikes in demand"));
        assertTrue(service.suggest("A reassuring home insurance campaign").isUsable());
        server.verify();
    }
    @Test void distinguishesUpstreamTimeoutFromAnUnavailableProvider() {
        server.expect(method(HttpMethod.POST)).andRespond(withStatus(HttpStatus.GATEWAY_TIMEOUT));
        var failure = assertThrows(SuggestionException.class,()->service.suggest("A joyful beach campaign"));
        assertEquals(HttpStatus.GATEWAY_TIMEOUT,failure.status);
        assertEquals("PROVIDER_TIMEOUT",failure.code);
        assertTrue(failure.getMessage().contains("HTTP 504"));
        server.verify();
    }
    @Test void cachesTheActualFallbackModelAndDoesNotRetryMalformedSuccesses() throws Exception {
        var client = new GeminiGenerateContentClient(builder,"fixture-key",List.of("gemini-3.8-flash","gemini-3.6-flash","gemini-3.5-flash-lite"),java.time.Duration.ZERO,java.time.Clock.systemUTC());
        var fallbackService = new GeminiCampaignVibeSuggestionService(mapper,client);
        var payload = (com.fasterxml.jackson.databind.node.ObjectNode) mapper.readTree(envelope(validPayload(),"STOP"));
        payload.remove("modelVersion");
        server.expect(requestTo("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent"))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        server.expect(requestTo("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.6-flash:generateContent"))
                .andRespond(withSuccess(mapper.writeValueAsString(payload),MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent"))
                .andRespond(withSuccess(envelope("{broken","STOP"),MediaType.APPLICATION_JSON));
        var result = fallbackService.suggest("A joyful beach campaign");
        assertEquals("gemini-3.6-flash",result.getModel());
        assertSame(result,fallbackService.suggest("A joyful beach campaign"));
        assertEquals("INVALID_PROVIDER_RESPONSE",assertThrows(SuggestionException.class,()->fallbackService.suggest("A different brief")).code);
        server.verify();
    }
    @Test void reportsCooldownWithoutMoreProviderRequests() {
        var client = new GeminiGenerateContentClient(builder,"fixture-key",List.of("gemini-3.8-flash","gemini-3.6-flash","gemini-3.5-flash-lite"),java.time.Duration.ofSeconds(60),java.time.Clock.systemUTC());
        var fallbackService = new GeminiCampaignVibeSuggestionService(mapper,client);
        for (int i=0;i<3;i++) server.expect(method(HttpMethod.POST)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        assertEquals("PROVIDER_UNAVAILABLE",assertThrows(SuggestionException.class,()->fallbackService.suggest("A joyful beach campaign")).code);
        var failure = assertThrows(SuggestionException.class,()->fallbackService.suggest("A different brief"));
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE,failure.status);
        assertEquals("PROVIDER_UNAVAILABLE",failure.code);
        assertTrue(failure.getMessage().contains("cooling down"));
        server.verify();
    }

    @Test void exhaustedResponseBodyTimeoutsRemainAProviderTimeout() {
        var models = List.of("gemini-3.8-flash", "gemini-3.6-flash", "gemini-3.5-flash-lite");
        var client = new GeminiGenerateContentClient(builder, "fixture-key", models,
                java.time.Duration.ofSeconds(60), java.time.Clock.systemUTC());
        var fallbackService = new GeminiCampaignVibeSuggestionService(mapper, client);
        for (String model : models) {
            server.expect(requestTo("https://generativelanguage.googleapis.com/v1beta/models/" + model + ":generateContent"))
                    .andRespond(request -> new MockClientHttpResponse(new byte[0], HttpStatus.OK) {
                        @Override public InputStream getBody() {
                            return new InputStream() {
                                @Override public int read() throws SocketTimeoutException {
                                    throw new SocketTimeoutException("fixture body timeout");
                                }
                            };
                        }
                    });
        }
        var failure = assertThrows(SuggestionException.class,
                () -> fallbackService.suggest("A joyful beach campaign"));
        assertEquals(HttpStatus.GATEWAY_TIMEOUT, failure.status);
        assertEquals("PROVIDER_TIMEOUT", failure.code);
        assertTrue(failure.getMessage().contains("strengths have been kept"));
        assertEquals("PROVIDER_UNAVAILABLE", assertThrows(SuggestionException.class,
                () -> fallbackService.suggest("A different brief")).code);
        server.verify();
    }
    @Test void missingCredentialsAreExplicit() {
        var missing = new GeminiCampaignVibeSuggestionService(builder,mapper,"","model");
        assertEquals("NOT_CONFIGURED",assertThrows(SuggestionException.class,()->missing.suggest("beach")).code);
        server.verify();
    }
    @Test @EnabledIfEnvironmentVariable(named="VIBEMATCH_LIVE_SUGGESTION",matches="true")
    void realBriefReturnsEightEditableStrengths() {
        var live = new GeminiCampaignVibeSuggestionService(RestClient.builder(),mapper,System.getenv("GEMINI_API_KEY"),System.getenv().getOrDefault("GEMINI_MODEL","gemini-3.8-flash"));
        var result = live.suggest("A joyful summer beach campaign for a sunscreen brand, with reassuring safety advice and anticipation for a holiday.");
        assertTrue(result.isUsable());assertTrue(result.getEmotionalProfile().isValidTarget());assertEquals(8,result.getEmotionalProfile().values().size());
    }
}
