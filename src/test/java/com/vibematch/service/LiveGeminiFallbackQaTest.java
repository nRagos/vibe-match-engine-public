package com.vibematch.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.cdimascio.dotenv.Dotenv;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.client.MockClientHttpResponse;
import org.springframework.web.client.RestClient;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Opt-in small live requests. Controlled failures are explicitly separated from real availability.
 *
 * @author Gabriel Chetty
 */
@EnabledIfEnvironmentVariable(named = "VIBEMATCH_FINAL_QA_LIVE", matches = "true")
class LiveGeminiFallbackQaTest {
    private final ObjectMapper mapper = new ObjectMapper();
    private final Dotenv dotenv = Dotenv.configure().ignoreIfMissing().load();

    private List<String> models() {
        return List.of(value("GEMINI_MODEL", "gemini-3.7-flash"), "gemini-3.6-flash", "gemini-3.5-flash-lite");
    }
    private String value(String name, String fallback) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) value = dotenv.get(name);
        return value == null || value.isBlank() ? fallback : value;
    }
    private Map<String, Object> request() {
        return Map.of("contents", List.of(Map.of("role", "user", "parts", List.of(Map.of("text", "Return the JSON object {\"ok\":true}.")))),
                "generationConfig", Map.of("responseMimeType", "application/json", "maxOutputTokens", 512));
    }
    private void assertResponse(GeminiGenerateContentClient.GeneratedContent result) throws Exception {
        var parts = mapper.readTree(result.body()).at("/candidates/0/content/parts");
        StringBuilder text = new StringBuilder();
        for (var part : parts) if (!part.path("thought").asBoolean(false)) text.append(part.path("text").asText());
        assertTrue(mapper.readTree(text.toString()).path("ok").asBoolean());
    }
    private void record(String name, Object result) throws Exception {
        Files.createDirectories(Path.of("target/final-qa"));
        mapper.writerWithDefaultPrettyPrinter().writeValue(Path.of("target/final-qa/" + name + ".json").toFile(), result);
    }

    @Test void realConfiguredChainReturnsAValidResponse() throws Exception {
        List<String> models = models();
        List<String> attempts = new ArrayList<>();
        var builder = RestClient.builder().requestInterceptor((request, body, execution) -> {
            attempts.add(request.getURI().getPath()); return execution.execute(request, body);
        });
        var client = new GeminiGenerateContentClient(builder, value("GEMINI_API_KEY", ""), models.getFirst(),
                String.join(",", models.subList(1, models.size())), 0, 60);
        var result = client.generate(request());
        assertResponse(result);
        assertTrue(models.contains(result.model()));
        record("gemini-chain-live", Map.of("selectedModel", result.model(), "attempts", attempts, "faultInjected", false));
    }

    @Test void firstTwoControlledOutagesReachTheRealThirdModel() throws Exception {
        List<String> models = models();
        List<String> attempts = new ArrayList<>();
        var builder = RestClient.builder().requestInterceptor((request, body, execution) -> {
            String path = request.getURI().getPath(); attempts.add(path);
            if (!path.contains("/" + models.get(2) + ":"))
                return new MockClientHttpResponse("{\"error\":{\"code\":503,\"status\":\"UNAVAILABLE\"}}".getBytes(StandardCharsets.UTF_8), HttpStatus.SERVICE_UNAVAILABLE);
            return execution.execute(request, body);
        });
        var client = new GeminiGenerateContentClient(builder, value("GEMINI_API_KEY", ""), models.getFirst(),
                String.join(",", models.subList(1, models.size())), 0, 60);
        var result = client.generate(request());
        assertResponse(result);
        assertEquals(models.get(2), result.model());
        assertEquals(3, attempts.size());
        for (int index = 0; index < models.size(); index++) assertTrue(attempts.get(index).contains(models.get(index)));
        record("gemini-third-model-live", Map.of("selectedModel", result.model(), "attempts", attempts, "firstTwoFailuresInjected", true));
    }
}
