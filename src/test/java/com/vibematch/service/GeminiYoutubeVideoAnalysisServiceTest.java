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
                        "gemini-test-model");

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

        server.expect(method(org.springframework.http.HttpMethod.POST))
                .andExpect(jsonPath("$.contents[0].parts[1].file_data.file_uri")
                        .value("https://www.youtube.com/watch?v=abc123"))
                .andExpect(jsonPath("$.generationConfig.responseMimeType")
                        .value("application/json"))
                .andExpect(jsonPath("$.generationConfig.responseSchema.properties.analysis.properties.summary.type")
                        .value("string"))
                .andRespond(withSuccess(envelope, MediaType.APPLICATION_JSON));

        UUID candidateId = UUID.randomUUID();
        YoutubeVideoEmotionAnalysisResult result =
                service.analyse(candidateId, "https://www.youtube.com/watch?v=abc123");

        assertEquals(candidateId, result.contentId());
        assertEquals("gemini-test-model", result.model());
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
