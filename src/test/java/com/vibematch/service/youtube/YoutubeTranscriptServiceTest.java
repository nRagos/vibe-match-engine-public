package com.vibematch.service.youtube;

import com.vibematch.service.exception.EmotionAnalysisException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class YoutubeTranscriptServiceTest {

    private static final String URL = "https://www.youtube.com/shorts/abc123";

    private final RestClient.Builder builder = RestClient.builder().baseUrl("http://transcript.test");
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    private final YoutubeTranscriptService service = new YoutubeTranscriptService(builder.build());

    @Test
    void postsUrlAndReturnsTranscript() {
        server.expect(requestTo("http://transcript.test/api/v1/transcript"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.url").value(URL))
                .andExpect(jsonPath("$.write_file").value(false))
                .andRespond(withSuccess("""
                        {"video_id":"abc123","transcript":"  I love this camera.  ",
                         "has_speech":true,"warnings":[],"status":"success"}
                        """, MediaType.APPLICATION_JSON));

        assertEquals(Optional.of("I love this camera."), service.fetchTranscript(UUID.randomUUID(), URL));
        server.verify();
    }

    @Test
    void returnsEmptyWhenVideoHasNoSpeech() {
        server.expect(requestTo("http://transcript.test/api/v1/transcript"))
                .andRespond(withSuccess("""
                        {"transcript":"","has_speech":false,"warnings":[],"status":"empty"}
                        """, MediaType.APPLICATION_JSON));

        assertEquals(Optional.empty(), service.fetchTranscript(UUID.randomUUID(), URL));
    }

    @Test
    void serviceErrorBecomesEmotionAnalysisException() {
        server.expect(requestTo("http://transcript.test/api/v1/transcript"))
                .andRespond(withStatus(HttpStatus.BAD_GATEWAY));

        assertThrows(EmotionAnalysisException.class,
                () -> service.fetchTranscript(UUID.randomUUID(), URL));
    }

    @Test
    void blankBaseUrlDisablesTheService() {
        YoutubeTranscriptService disabled = new YoutubeTranscriptService(RestClient.builder(), "  ", 120);

        assertFalse(disabled.isEnabled());
        assertThrows(IllegalStateException.class, () -> disabled.fetchTranscript(UUID.randomUUID(), URL));
    }
}
