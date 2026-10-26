package com.vibematch.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.vibematch.dto.gemini.YoutubeVideoEmotionAnalysisResult;
import com.vibematch.service.exception.EmotionAnalysisException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.Map;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class GeminiYoutubeVideoAnalysisServiceTest {

    @Test void retainsFallbackModelSummaryAndEightEmotionTimeline() throws Exception {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var mapper = new ObjectMapper();
        var client = new GeminiGenerateContentClient(builder,"test-key",
                java.util.List.of("gemini-3.8-flash","gemini-3.6-flash","gemini-3.5-flash-lite"),
                java.time.Duration.ofSeconds(60),java.time.Clock.systemUTC());
        var service = new GeminiYoutubeVideoAnalysisService(mapper,client);
        var scores = Map.of("joy",.8,"trust",.4,"fear",0.,"surprise",.1,"sadness",0.,"disgust",0.,"anger",0.,"anticipation",.3);
        String payload = mapper.writeValueAsString(Map.of("scores",scores,"confidence",.9,"dominantEmotion","joy",
                "analysis",Map.of("summary","Cheerful delivery about a summer holiday."),
                "timeline",java.util.List.of(Map.of("startSeconds",0,"endSeconds",2,"scores",scores))));
        String response = mapper.writeValueAsString(Map.of("candidates",java.util.List.of(Map.of(
                "finishReason","STOP","content",Map.of("parts",java.util.List.of(Map.of("text",payload)))))));
        server.expect(org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo(
                "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent"))
                .andRespond(org.springframework.test.web.client.response.MockRestResponseCreators.withStatus(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE));
        server.expect(org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo(
                "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.6-flash:generateContent"))
                .andExpect(jsonPath("$.contents[0].parts[1].file_data.file_uri").value("https://youtu.be/fixture"))
                .andExpect(jsonPath("$.generationConfig.responseSchema.properties.scores.required.length()").value(8))
                .andRespond(withSuccess(response,MediaType.APPLICATION_JSON));
        var result = service.analyse(UUID.randomUUID(),"https://youtu.be/fixture",2);
        assertEquals("gemini-3.6-flash",result.model());
        assertEquals("Cheerful delivery about a summer holiday.",result.contentSummary());
        assertEquals(1,result.timeline().size());
        assertEquals(.8,result.timeline().getFirst().scores().joy());
        server.verify();
    }

    @Test void reportsUnavailableAndQuotaFailuresWithoutExposingProviderBodies() {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var service = new GeminiYoutubeVideoAnalysisService(builder, new ObjectMapper(), "test-key", "test-model");
        for (var status : java.util.List.of(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE, org.springframework.http.HttpStatus.TOO_MANY_REQUESTS)) {
            server.expect(method(org.springframework.http.HttpMethod.POST)).andRespond(
                    org.springframework.test.web.client.response.MockRestResponseCreators.withStatus(status)
                            .body("private upstream diagnostic").contentType(MediaType.APPLICATION_JSON));
        }
        var unavailable = assertThrows(com.vibematch.service.exception.EmotionAnalysisException.class,
                () -> service.analyse(UUID.randomUUID(), "https://youtu.be/fixture"));
        org.junit.jupiter.api.Assertions.assertTrue(unavailable.getMessage().contains("503"));
        org.junit.jupiter.api.Assertions.assertFalse(unavailable.getMessage().contains("private"));
        var quota = assertThrows(com.vibematch.service.exception.EmotionAnalysisException.class,
                () -> service.analyse(UUID.randomUUID(), "https://youtu.be/fixture"));
        org.junit.jupiter.api.Assertions.assertTrue(quota.getMessage().contains("quota"));
        server.verify();
    }

    @Test void rejectsMissingAndNullScoresRatherThanInventingMeasuredZeroes() throws Exception {
        var builder=RestClient.builder();var server=MockRestServiceServer.bindTo(builder).build();var mapper=new ObjectMapper();
        var service=new GeminiYoutubeVideoAnalysisService(builder,mapper,"test-key","test-model");
        var scores=new java.util.LinkedHashMap<String,Object>();
        for (var emotion:com.vibematch.model.enums.ProfileEmotions.values()) scores.put(emotion.name().toLowerCase(),0.0);
        for (boolean explicitNull:java.util.List.of(true,false)) {
            if (explicitNull) scores.put("joy",null);else scores.remove("joy");
            String payload=mapper.writeValueAsString(Map.of("scores",scores,"confidence",.5));
            String envelope=mapper.writeValueAsString(Map.of("candidates",java.util.List.of(Map.of("finishReason","STOP","content",Map.of("parts",java.util.List.of(Map.of("text",payload)))))));
            server.expect(method(org.springframework.http.HttpMethod.POST)).andRespond(withSuccess(envelope,MediaType.APPLICATION_JSON));
        }
        assertThrows(com.vibematch.service.exception.EmotionAnalysisException.class,()->service.analyse(UUID.randomUUID(),"https://youtu.be/fixture"));
        assertThrows(com.vibematch.service.exception.EmotionAnalysisException.class,()->service.analyse(UUID.randomUUID(),"https://youtu.be/fixture"));server.verify();
    }

    @Test
    void sendsYoutubeWatchUrlAsFileDataAndParsesStructuredScores() throws Exception {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        ObjectMapper objectMapper = new ObjectMapper();
        GeminiYoutubeVideoAnalysisService service =
                new GeminiYoutubeVideoAnalysisService(
                        builder,
                        objectMapper,
                        "test-key",
                        "gemini-3.8-flash");

        String generatedJson = objectMapper.writeValueAsString(Map.of(
                "scores", Map.of(
                        "joy", 0.8,
                        "trust", 0.5,
                        "fear", 0.0,
                        "surprise", 0.2,
                        "sadness", 0.0,
                        "disgust", 0.0,
                        "anger", 0.0,
                        "anticipation", 0.6),
                "dominantEmotion", "joy",
                "confidence", 0.9,
                "evidence", java.util.List.of("energetic delivery"),
                "warnings", java.util.List.of(),
                "analysis", Map.of("summary", "A creator unboxes a gadget and reacts with excitement.")));
        String envelope = objectMapper.writeValueAsString(Map.of(
                "candidates", java.util.List.of(Map.of(
                        "content", Map.of(
                                "parts", java.util.List.of(Map.of("text", generatedJson)))))));

        server.expect(org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo(
                        "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andExpect(jsonPath("$.generationConfig.temperature").doesNotExist())
                .andExpect(jsonPath("$.contents[0].parts[1].file_data.file_uri")
                        .value("https://www.youtube.com/watch?v=abc123"))
                .andExpect(jsonPath("$.contents[0].parts[1].file_data.mime_type").value("video/mp4"))
                .andExpect(jsonPath("$.generationConfig.responseSchema.properties.timeline.maxItems").doesNotExist())
                .andExpect(jsonPath("$.contents[0].role").value("user"))
                .andExpect(jsonPath("$.generationConfig.responseMimeType")
                        .value("application/json"))
                .andRespond(withSuccess(envelope, MediaType.APPLICATION_JSON));

        UUID candidateId = UUID.randomUUID();
        YoutubeVideoEmotionAnalysisResult result =
                service.analyse(candidateId, "https://www.youtube.com/watch?v=abc123");

        assertEquals(candidateId, result.contentId());
        assertEquals("gemini-3.8-flash", result.model());
        assertEquals(GeminiYoutubeVideoAnalysisService.PROMPT_VERSION, result.promptVersion());
        assertEquals(0.8, result.aggregateScores().joy(), 0.0001);
        assertEquals(0.9, result.confidence(), 0.0001);
        assertEquals("A creator unboxes a gadget and reacts with excitement.", result.contentSummary());
        server.verify();
    }

    @Test
    void usesFallbackModelOnceWhenPrimaryModelReturns503() throws Exception {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        ObjectMapper objectMapper = new ObjectMapper();
        GeminiYoutubeVideoAnalysisService service = new GeminiYoutubeVideoAnalysisService(
                builder, objectMapper, "test-key", "gemini-primary", "gemini-backup");

        server.expect(requestTo(containsString("/models/gemini-primary:generateContent")))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        server.expect(requestTo(containsString("/models/gemini-backup:generateContent")))
                .andRespond(withSuccess(minimalEnvelope(objectMapper), MediaType.APPLICATION_JSON));

        YoutubeVideoEmotionAnalysisResult result =
                service.analyse(UUID.randomUUID(), "https://www.youtube.com/watch?v=abc123");

        assertEquals("gemini-backup", result.model());
        server.verify();
    }

    @Test
    void primary503WithoutFallbackStillFails() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        GeminiYoutubeVideoAnalysisService service = new GeminiYoutubeVideoAnalysisService(
                builder, new ObjectMapper(), "test-key", "gemini-primary");

        server.expect(requestTo(containsString("/models/gemini-primary:generateContent")))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        assertThrows(
                EmotionAnalysisException.class,
                () -> service.analyse(UUID.randomUUID(), "https://www.youtube.com/watch?v=abc123"));
        server.verify();
    }

    private String minimalEnvelope(ObjectMapper objectMapper) throws Exception {
        String generatedJson = objectMapper.writeValueAsString(Map.of(
                "scores", Map.of(
                        "joy", 0.5, "trust", 0.0, "fear", 0.0, "surprise", 0.0,
                        "sadness", 0.0, "disgust", 0.0, "anger", 0.0, "anticipation", 0.0),
                "dominantEmotion", "joy",
                "confidence", 0.5,
                "evidence", java.util.List.of(),
                "warnings", java.util.List.of(),
                "analysis", Map.of("summary", "summary")));
        return objectMapper.writeValueAsString(Map.of(
                "candidates", java.util.List.of(Map.of(
                        "content", Map.of(
                                "parts", java.util.List.of(Map.of("text", generatedJson)))))));
    }

    @Test
    void rejectsNonYoutubeAndNonHttpsUrlsBeforeCallingGemini() {
        GeminiYoutubeVideoAnalysisService service =
                new GeminiYoutubeVideoAnalysisService(
                        RestClient.builder(),
                        new ObjectMapper(),
                        "test-key",
                        "gemini-test-model");

        assertThrows(
                IllegalArgumentException.class,
                () -> service.analyse(UUID.randomUUID(), "https://example.com/video.mp4"));
        assertThrows(
                IllegalArgumentException.class,
                () -> service.analyse(UUID.randomUUID(), "http://youtube.com/watch?v=abc"));
    }
}
