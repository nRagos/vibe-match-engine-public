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
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.ExpectedCount.never;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

/** One primary model and at most one backup, tried once and only on HTTP 503. */
class GeminiGenerateContentClientTest {
    private static final String PRIMARY = "gemini-3.7-flash", BACKUP = "gemini-3.6-flash";
    private static final String BASE = "https://generativelanguage.googleapis.com/v1beta/models/";
    private static final Map<String, Object> REQUEST = Map.of("contents", List.of(Map.of("parts", List.of(Map.of("text", "fixture")))));
    private final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

    private GeminiGenerateContentClient client(String... models) {
        return new GeminiGenerateContentClient(builder, "fixture-key", List.of(models), Duration.ofSeconds(60), Clock.systemUTC());
    }

    @Test void usesThePrimaryWithoutCallingTheBackup() {
        var client = client(PRIMARY, BACKUP);
        expectSuccess(PRIMARY);
        var result = client.generate(REQUEST);
        assertEquals(PRIMARY, result.model());
        assertEquals("{}", result.body());
        server.verify();
    }

    @Test void triesTheBackupOnceWhenThePrimaryReturns503() {
        var client = client(PRIMARY, BACKUP);
        expectFailure(PRIMARY, HttpStatus.SERVICE_UNAVAILABLE);
        expectSuccess(BACKUP);
        assertEquals(BACKUP, client.generate(REQUEST).model());
        server.verify();
    }

    @Test void aFailingBackupIsNotRetried() {
        var client = client(PRIMARY, BACKUP);
        expectFailure(PRIMARY, HttpStatus.SERVICE_UNAVAILABLE);
        expectFailure(BACKUP, HttpStatus.SERVICE_UNAVAILABLE);
        var failure = assertThrows(RestClientResponseException.class, () -> client.generate(REQUEST));
        assertEquals(503, failure.getStatusCode().value());
        server.verify();
    }

    @Test void a503WithoutABackupIsReturnedToTheCaller() {
        var client = client(PRIMARY);
        expectFailure(PRIMARY, HttpStatus.SERVICE_UNAVAILABLE);
        assertEquals(503, assertThrows(RestClientResponseException.class, () -> client.generate(REQUEST)).getStatusCode().value());
        server.verify();
    }

    @ParameterizedTest
    @ValueSource(ints = {400, 401, 429, 500, 502, 504})
    void otherProviderErrorsNeverUseTheBackup(int status) {
        var client = client(PRIMARY, BACKUP);
        expectFailure(PRIMARY, HttpStatus.valueOf(status));
        server.expect(never(), requestTo(BASE + BACKUP + ":generateContent"));
        assertEquals(status, assertThrows(RestClientResponseException.class, () -> client.generate(REQUEST)).getStatusCode().value());
        server.verify();
    }

    @Test void aTimeoutIsReturnedToTheCallerWithoutUsingTheBackup() {
        var client = client(PRIMARY, BACKUP);
        server.expect(requestTo(BASE + PRIMARY + ":generateContent")).andRespond(request -> {
            throw new SocketTimeoutException("fixture timeout");
        });
        server.expect(never(), requestTo(BASE + BACKUP + ":generateContent"));
        assertThrows(ResourceAccessException.class, () -> client.generate(REQUEST));
        server.verify();
    }

    @Test void onlyTheFirstConfiguredFallbackIsUsed() {
        var client = client(PRIMARY, BACKUP, "gemini-3.5-flash-lite");
        assertEquals(PRIMARY + "," + BACKUP, client.cacheIdentity());
        expectFailure(PRIMARY, HttpStatus.SERVICE_UNAVAILABLE);
        expectFailure(BACKUP, HttpStatus.SERVICE_UNAVAILABLE);
        assertThrows(RestClientResponseException.class, () -> client.generate(REQUEST));
        server.verify();
    }

    @Test void validatesAndDeduplicatesTheConfiguredModels() {
        var configured = new GeminiGenerateContentClient(RestClient.builder(), "fixture-key", PRIMARY,
                " " + BACKUP + ", " + PRIMARY + " ", 60, 300);
        assertEquals(PRIMARY + "," + BACKUP, configured.cacheIdentity());
        var primaryOnly = new GeminiGenerateContentClient(RestClient.builder(), "fixture-key", PRIMARY, "", 60, 300);
        assertEquals(PRIMARY, primaryOnly.cacheIdentity());
        assertThrows(IllegalArgumentException.class, () -> client("bad model"));
        assertThrows(IllegalArgumentException.class, () -> new GeminiGenerateContentClient(RestClient.builder(), "fixture-key", PRIMARY, "", 60, 0));
    }

    @Test void requiresAnApiKey() {
        var unconfigured = new GeminiGenerateContentClient(builder, " ", List.of(PRIMARY), Duration.ZERO, Clock.systemUTC());
        assertFalse(unconfigured.isConfigured());
        assertThrows(IllegalStateException.class, () -> unconfigured.generate(REQUEST));
    }

    private void expectSuccess(String model) {
        server.expect(requestTo(BASE + model + ":generateContent")).andExpect(method(org.springframework.http.HttpMethod.POST))
                .andExpect(header("x-goog-api-key", "fixture-key")).andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
    }

    private void expectFailure(String model, HttpStatus status) {
        server.expect(requestTo(BASE + model + ":generateContent")).andRespond(withStatus(status));
    }
}
