package com.vibematch.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.http.client.MockClientHttpResponse;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import javax.net.ssl.SSLHandshakeException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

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

    @Test void usesABackupForAModelQuotaAndHonorsItsRetryDelay() {
        expectQuota(quota(MODELS.getFirst(), "generate_content_free_tier_requests", "120.5s"), null);
        expectSuccess(MODELS.get(1));
        expectSuccess(MODELS.get(1));
        expectSuccess(MODELS.getFirst());
        assertEquals(MODELS.get(1), client.generate(REQUEST).model());
        clock.advance(Duration.ofSeconds(120));
        assertEquals(MODELS.get(1), client.generate(REQUEST).model());
        clock.advance(Duration.ofMillis(500));
        assertEquals(MODELS.getFirst(), client.generate(REQUEST).model());
        server.verify();
    }

    @ParameterizedTest @ValueSource(strings = {"180", "Sun, 25 Oct 2026 00:03:00 GMT"})
    void respectsTheLongerRetryAfterHeader(String retryAfter) {
        expectQuota(quota(MODELS.getFirst(), "generate_content_paid_tier_input_token_count", "90s"), retryAfter);
        expectSuccess(MODELS.get(1));
        expectSuccess(MODELS.get(1));
        expectSuccess(MODELS.getFirst());
        client.generate(REQUEST);
        clock.advance(Duration.ofSeconds(179));
        assertEquals(MODELS.get(1), client.generate(REQUEST).model());
        clock.advance(Duration.ofSeconds(1));
        assertEquals(MODELS.getFirst(), client.generate(REQUEST).model());
        server.verify();
    }

    @Test void keepsAValidModelQuotaWhenAnOptionalRetryHeaderIsMalformed() {
        expectQuota(quota(MODELS.getFirst(), "generate_content_free_tier_requests", "120s"), "later");
        expectSuccess(MODELS.get(1));
        assertEquals(MODELS.get(1), client.generate(REQUEST).model());
        server.verify();
    }

    @Test void boundsQuotaFailuresToTheConfiguredThreeModels() {
        for (String model : MODELS) {
            server.expect(requestTo(BASE + model + ":generateContent"))
                    .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS)
                            .body(quota(model, "generate_content_free_tier_requests", "3600s"))
                            .contentType(MediaType.APPLICATION_JSON));
        }
        assertThrows(RestClientResponseException.class, () -> client.generate(REQUEST));
        assertThrows(GeminiGenerateContentClient.ModelsCoolingDownException.class, () -> client.generate(REQUEST));
        server.verify();
    }

    @ParameterizedTest @ValueSource(strings = {"success", "server failure", "transport failure"})
    void overlappingResponsesCannotEraseOrShortenAQuotaCooldown(String lateResponse) throws Exception {
        var primaryOnly = new GeminiGenerateContentClient(builder, "fixture-key", List.of(MODELS.getFirst()),
                Duration.ofSeconds(60), clock);
        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        server.expect(requestTo(BASE + MODELS.getFirst() + ":generateContent")).andRespond(request -> {
            entered.countDown();
            try {
                assertTrue(release.await(10, TimeUnit.SECONDS), "The overlapping request was not released.");
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new InterruptedIOException("Fixture request interrupted");
            }
            return switch (lateResponse) {
                case "success" -> withSuccess("{}", MediaType.APPLICATION_JSON).createResponse(request);
                case "server failure" -> withStatus(HttpStatus.SERVICE_UNAVAILABLE).createResponse(request);
                default -> throw new SocketTimeoutException("fixture overlapping timeout");
            };
        });
        expectQuota(quota(MODELS.getFirst(), "generate_content_free_tier_requests", "3600s"), null);
        expectSuccess(MODELS.getFirst());
        var executor = Executors.newSingleThreadExecutor();
        try {
            var late = executor.submit(() -> primaryOnly.generate(REQUEST));
            assertTrue(entered.await(10, TimeUnit.SECONDS), "The first request did not start.");
            var quotaFailure = assertThrows(RestClientResponseException.class, () -> primaryOnly.generate(REQUEST));
            assertEquals(429, quotaFailure.getStatusCode().value());
            release.countDown();
            if (lateResponse.equals("success")) {
                assertEquals(MODELS.getFirst(), late.get(10, TimeUnit.SECONDS).model());
            } else {
                var failure = assertThrows(ExecutionException.class, () -> late.get(10, TimeUnit.SECONDS));
                if (lateResponse.equals("server failure")) {
                    assertInstanceOf(RestClientResponseException.class, failure.getCause());
                } else {
                    assertInstanceOf(ResourceAccessException.class, failure.getCause());
                }
            }
            clock.advance(Duration.ofSeconds(61));
            assertThrows(GeminiGenerateContentClient.ModelsCoolingDownException.class, () -> primaryOnly.generate(REQUEST));
            clock.advance(Duration.ofSeconds(3539));
            assertEquals(MODELS.getFirst(), primaryOnly.generate(REQUEST).model());
            server.verify();
        } finally {
            release.countDown();
            executor.shutdownNow();
        }
    }

    @ParameterizedTest @ValueSource(strings = {"billing_spend", "project_requests", "generate_content_search_requests"})
    void doesNotSwitchModelsForSpendingOrUnrelatedQuotas(String metric) {
        expectQuota(quota(MODELS.getFirst(), metric, "60s"), null);
        assertThrows(RestClientResponseException.class, () -> client.generate(REQUEST));
        server.verify();
    }

    @ParameterizedTest @ValueSource(strings = {"", "another-model"})
    void requiresTheQuotaToIdentifyTheRequestedModel(String model) {
        expectQuota(quota(model, "generate_content_free_tier_requests", "60s"), null);
        assertThrows(RestClientResponseException.class, () -> client.generate(REQUEST));
        server.verify();
    }

    @Test void doesNotSwitchModelsWhenAResponseAlsoContainsAProjectWideQuota() {
        String body = quota(MODELS.getFirst(), "generate_content_free_tier_requests", "60s")
                .replace("\"violations\":[", "\"violations\":[{\"quotaMetric\":\"billing_spend\"},");
        expectQuota(body, null);
        assertThrows(RestClientResponseException.class, () -> client.generate(REQUEST));
        server.verify();
    }

    private static String quota(String model, String metric, String delay) {
        return """
                {"error":{"status":"RESOURCE_EXHAUSTED","details":[
                  {"@type":"type.googleapis.com/google.rpc.QuotaFailure","violations":[
                    {"quotaMetric":"generativelanguage.googleapis.com/%s","quotaDimensions":{"model":"%s"}}]},
                  {"@type":"type.googleapis.com/google.rpc.RetryInfo","retryDelay":"%s"}]}}
                """.formatted(metric, model, delay);
    }

    private void expectQuota(String body, String retryAfter) {
        var response = withStatus(HttpStatus.TOO_MANY_REQUESTS).body(body).contentType(MediaType.APPLICATION_JSON);
        if (retryAfter != null) response.header("Retry-After", retryAfter);
        server.expect(requestTo(BASE + MODELS.getFirst() + ":generateContent")).andRespond(response);
    }

    @Test void fallsBackAfterARequestTimeout() {
        server.expect(requestTo(BASE + MODELS.getFirst() + ":generateContent"))
                .andRespond(withException(new SocketTimeoutException("fixture timeout")));
        expectSuccess(MODELS.get(1));
        assertEquals(MODELS.get(1), client.generate(REQUEST).model());
        server.verify();
    }

    @Test void fallsBackWhenReadingTheResponseBodyTimesOut() {
        server.expect(requestTo(BASE + MODELS.getFirst() + ":generateContent"))
                .andRespond(request -> new MockClientHttpResponse(new byte[0], HttpStatus.OK) {
                    @Override public InputStream getBody() {
                        return new InputStream() {
                            @Override public int read() throws SocketTimeoutException {
                                throw new SocketTimeoutException("fixture body timeout");
                            }
                        };
                    }
                });
        expectSuccess(MODELS.get(1));
        assertEquals(MODELS.get(1), client.generate(REQUEST).model());
        server.verify();
    }

    @Test void boundsConnectionFailuresAndCoolsDownTheEntireChain() {
        for (String model : MODELS) server.expect(requestTo(BASE + model + ":generateContent"))
                .andRespond(withException(new ConnectException("fixture connection failure")));
        assertThrows(ResourceAccessException.class, () -> client.generate(REQUEST));
        assertThrows(GeminiGenerateContentClient.ModelsCoolingDownException.class, () -> client.generate(REQUEST));
        server.verify();
    }

    @Test void doesNotRetryTlsVerificationFailures() {
        server.expect(requestTo(BASE + MODELS.getFirst() + ":generateContent"))
                .andRespond(withException(new SSLHandshakeException("fixture certificate failure")));
        assertThrows(ResourceAccessException.class, () -> client.generate(REQUEST));
        server.verify();
    }

    @Test void doesNotRetryInterruptedRequests() {
        server.expect(requestTo(BASE + MODELS.getFirst() + ":generateContent"))
                .andRespond(withException(new InterruptedIOException("fixture interruption")));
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
