package com.vibematch.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ImentivTextEmotionServiceTest {

    @Test void mapsEachSentenceBeforeEqualWeightAveraging() {
        var builder = RestClient.builder();
        var server = org.springframework.test.web.client.MockRestServiceServer.bindTo(builder).build();
        var service = new ImentivTextEmotionService(builder,new ObjectMapper(),"fixture-key","https://api.imentiv.ai",0,10);
        server.expect(org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo("https://api.imentiv.ai/v2/texts"))
                .andRespond(org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess("{\"id\":\"fixture\"}",org.springframework.http.MediaType.APPLICATION_JSON));
        server.expect(org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo("https://api.imentiv.ai/v1/texts/fixture"))
                .andRespond(org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess("""
                    {"id":"fixture","status":"completed","segments":[
                      {"emotions":{"joy":0.8,"amusement":0.2,"love":0.8}},
                      {"emotions":{"joy":0.2,"amusement":0.8,"love":0.4}}
                    ]}
                    """,org.springframework.http.MediaType.APPLICATION_JSON));
        var result=service.analyseDetailed(UUID.randomUUID(),"A Gemini generated summary",Instant.now());
        assertEquals(.8,result.output().emotionScores().get(com.vibematch.model.enums.ProfileEmotions.JOY),1e-9);
        assertEquals(.3,result.output().emotionScores().get(com.vibematch.model.enums.ProfileEmotions.TRUST),1e-9);
        assertEquals(2,result.nativeObservations().size());server.verify();
    }

    private static final UUID CONTENT_ID = UUID.randomUUID();
    private static final Instant NOW = Instant.now();
    private static final String SAMPLE_TEXT =
            "I can't believe we finally did it! After months of hard work, "
            + "the team pulled off something truly incredible. I'm so proud.";

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final RestClient.Builder restClientBuilder = RestClient.builder();

    // ---------------------------------------------------------------
    //  Enablement contract
    // ---------------------------------------------------------------
    @Nested
    @DisplayName("Enablement contract")
    class EnablementTests {

        @Test
        @DisplayName("isEnabled returns false when API key is blank")
        void isEnabled_returnsFalse_whenApiKeyIsBlank() {
            ImentivTextEmotionService service = buildService("");

            assertFalse(service.isEnabled());
        }

        @Test
        @DisplayName("isEnabled returns false when API key is whitespace only")
        void isEnabled_returnsFalse_whenApiKeyIsWhitespace() {
            ImentivTextEmotionService service = buildService("   ");

            assertFalse(service.isEnabled());
        }

        @Test
        @DisplayName("isEnabled returns true when API key is present")
        void isEnabled_returnsTrue_whenApiKeyIsPresent() {
            ImentivTextEmotionService service = buildService("fake-key-for-test");

            assertTrue(service.isEnabled());
        }
    }

    // ---------------------------------------------------------------
    //  Input validation guards
    // ---------------------------------------------------------------
    @Nested
    @DisplayName("Input validation")
    class InputValidationTests {

        @Test
        @DisplayName("analyseText throws IllegalStateException when service is disabled")
        void analyseText_throwsIllegalStateException_whenDisabled() {
            ImentivTextEmotionService service = buildService("");

            IllegalStateException ex = assertThrows(
                    IllegalStateException.class,
                    () -> service.analyseText(CONTENT_ID, SAMPLE_TEXT, NOW));

            assertTrue(ex.getMessage().contains("disabled"),
                    "Exception message should mention the service is disabled");
        }

        @Test
        @DisplayName("analyseText throws NullPointerException when contentId is null")
        void analyseText_throwsNullPointerException_whenContentIdIsNull() {
            ImentivTextEmotionService service = buildService("fake-key-for-test");

            assertThrows(
                    NullPointerException.class,
                    () -> service.analyseText(null, SAMPLE_TEXT, NOW));
        }

        @Test
        @DisplayName("analyseText throws IllegalArgumentException when text is blank")
        void analyseText_throwsIllegalArgumentException_whenTextIsBlank() {
            ImentivTextEmotionService service = buildService("fake-key-for-test");

            assertThrows(
                    IllegalArgumentException.class,
                    () -> service.analyseText(CONTENT_ID, "", NOW));
        }

        @Test
        @DisplayName("analyseText throws IllegalArgumentException when text is null")
        void analyseText_throwsIllegalArgumentException_whenTextIsNull() {
            ImentivTextEmotionService service = buildService("fake-key-for-test");

            assertThrows(
                    IllegalArgumentException.class,
                    () -> service.analyseText(CONTENT_ID, null, NOW));
        }
    }

    // ---------------------------------------------------------------
    //  Helper
    // ---------------------------------------------------------------

    /**
     * Builds a service instance with the given API key. Uses a real
     * RestClient.Builder but never hits the network because the tests
     * either check guards that fire before any HTTP call, or the
     * service method throws UnsupportedOperationException.
     */
    private ImentivTextEmotionService buildService(String apiKey) {
        return new ImentivTextEmotionService(
                restClientBuilder,
                objectMapper,
                apiKey,
                "https://api.imentiv.ai",
                3000L,
                300L);
    }
}
