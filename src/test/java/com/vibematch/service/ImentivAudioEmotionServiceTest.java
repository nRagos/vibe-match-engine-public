package com.vibematch.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.vibematch.service.exception.EmotionAnalysisException;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class ImentivAudioEmotionServiceTest {
    @Test void retainsTheSubmittedJobBeforeStoppingPollsAfterVideoFailure() {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var service = new ImentivAudioEmotionService(builder, new ObjectMapper(), "test-key", "https://imentiv.test", 3000, 300);
        server.expect(org.springframework.test.web.client.match.MockRestRequestMatchers.method(org.springframework.http.HttpMethod.POST))
                .andRespond(withSuccess("{\"id\":\"retained-job\",\"status\":\"queue\"}", MediaType.APPLICATION_JSON));
        var recorded = new AtomicReference<String>();
        assertThrows(EmotionAnalysisException.class, () -> service.analyseDetailed(UUID.randomUUID(),
                "https://www.youtube.com/watch?v=fixture", Instant.now(), null, recorded::set, () -> true));
        assertEquals("retained-job", recorded.get());
        server.verify(); // No status poll or duplicate submission was made.
    }
}
