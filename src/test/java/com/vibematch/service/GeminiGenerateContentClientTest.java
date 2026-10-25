package com.vibematch.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.net.SocketTimeoutException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class GeminiGenerateContentClientTest {
    private static final List<String> MODELS = List.of("gemini-3.8-flash", "gemini-3.6-flash", "gemini-3.5-flash-lite");
    private static final String BASE = "https://generativelanguage.googleapis.com/v1beta/models/";
    private static final Map<String, Object> REQUEST = Map.of("contents", List.of(Map.of("parts", List.of(Map.of("text", "fixture")))));
    private final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    private final MutableClock clock = new MutableClock();
    private final GeminiGenerateContentClient client = new GeminiGenerateContentClient(builder, "fixture-key", MODELS, Duration.ofSeconds(60), clock);

    @Test void usesThePrimaryWithoutCallingFallbacks() {
        expectSuccess(MODELS.getFirst());
        var result = client.generate(REQUEST);
        assertEquals(MODELS.getFirst(), result.model());
        assertEquals("{}", result.body());
        server.verify();
    }

    @Test void followsTheConfiguredOrderOncePerModelWithTheSameRequest() {
        expectFailure(MODELS.get(0), HttpStatus.SERVICE_UNAVAILABLE);
        expectFailure(MODELS.get(1), HttpStatus.BAD_GATEWAY);
        expectSuccess(MODELS.get(2));
        assertEquals(MODELS.get(2), client.generate(REQUEST).model());
        server.verify();
    }

    @Test void skipsARecentlyUnavailableModelAndTriesItAgainAfterCooldown() {
        expectFailure(MODELS.get(0), HttpStatus.SERVICE_UNAVAILABLE);
        expectSuccess(MODELS.get(1));
        expectSuccess(MODELS.get(1));
        expectSuccess(MODELS.get(0));
        assertEquals(MODELS.get(1), client.generate(REQUEST).model());
        assertEquals(MODELS.get(1), client.generate(REQUEST).model());
        clock.advance(Duration.ofSeconds(60));
        assertEquals(MODELS.get(0), client.generate(REQUEST).model());
        server.verify();
    }

    @Test void stopsAfterThreeFailuresAndMakesNoCallsWhileAllModelsCoolDown() {
        expectFailure(MODELS.get(0), HttpStatus.INTERNAL_SERVER_ERROR);
        expectFailure(MODELS.get(1), HttpStatus.SERVICE_UNAVAILABLE);
        expectFailure(MODELS.get(2), HttpStatus.GATEWAY_TIMEOUT);
        expectSuccess(MODELS.get(0));
        var failure = assertThrows(RestClientResponseException.class, () -> client.generate(REQUEST));
        assertEquals(504, failure.getStatusCode().value());
        assertThrows(GeminiGenerateContentClient.ModelsCoolingDownException.class, () -> client.generate(REQUEST));
        clock.advance(Duration.ofSeconds(61));
        assertEquals(MODELS.getFirst(), client.generate(REQUEST).model());
        server.verify();
    }

    @ParameterizedTest @ValueSource(ints = {400, 401, 402, 403, 404, 429})
    void stopsImmediatelyForQuotaConfigurationAndInvalidRequests(int status) {
        expectFailure(MODELS.getFirst(), HttpStatus.valueOf(status));
        var failure = assertThrows(RestClientResponseException.class, () -> client.generate(REQUEST));
        assertEquals(status, failure.getStatusCode().value());
        server.verify();
    }

    @Test void doesNotRepeatAnAmbiguousNetworkTimeout() {
        server.expect(requestTo(BASE + MODELS.getFirst() + ":generateContent"))
                .andRespond(withException(new SocketTimeoutException("fixture timeout")));
        assertThrows(ResourceAccessException.class, () -> client.generate(REQUEST));
        server.verify();
    }

    @Test void honorsCancellationBeforeAnotherProviderCall() {
        try {
            Thread.currentThread().interrupt();
            assertThrows(ResourceAccessException.class, () -> client.generate(REQUEST));
            assertTrue(Thread.currentThread().isInterrupted());
        } finally { Thread.interrupted(); }
        server.verify();
    }

    @Test void validatesAndDeduplicatesTheConfiguredChain() {
        var configured = new GeminiGenerateContentClient(RestClient.builder(), "fixture-key", MODELS.getFirst(),
                " gemini-3.8-flash, gemini-3.6-flash, gemini-3.5-flash-lite ", 60, 60);
        assertEquals(String.join(",", MODELS), configured.cacheIdentity());
        assertThrows(IllegalArgumentException.class, () -> new GeminiGenerateContentClient(
                RestClient.builder(), "fixture-key", "a", "b,c,d", 60, 60));
        assertThrows(IllegalArgumentException.class, () -> new GeminiGenerateContentClient(
                RestClient.builder(), "fixture-key", "", "", 60, 60));
        assertThrows(IllegalArgumentException.class, () -> new GeminiGenerateContentClient(
                RestClient.builder(), "fixture-key", "a", "", -1, 60));
    }

    private void expectFailure(String model, HttpStatus status) {
        server.expect(requestTo(BASE + model + ":generateContent"))
                .andExpect(header("x-goog-api-key", "fixture-key"))
                .andExpect(jsonPath("$.contents[0].parts[0].text").value("fixture"))
                .andRespond(withStatus(status));
    }
    private void expectSuccess(String model) {
        server.expect(requestTo(BASE + model + ":generateContent"))
                .andExpect(header("x-goog-api-key", "fixture-key"))
                .andExpect(jsonPath("$.contents[0].parts[0].text").value("fixture"))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
    }

    private static class MutableClock extends Clock {
        private Instant now = Instant.parse("2026-10-25T00:00:00Z");
        void advance(Duration duration) { now = now.plus(duration); }
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    }
}
