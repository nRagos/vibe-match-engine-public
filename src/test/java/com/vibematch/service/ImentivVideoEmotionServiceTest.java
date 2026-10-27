package com.vibematch.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.vibematch.dto.imentiv.*;
import com.vibematch.model.enums.ProfileEmotions;
import com.vibematch.service.exception.EmotionAnalysisException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.net.SocketTimeoutException;
import javax.net.ssl.SSLHandshakeException;
import java.time.*;
import java.util.*;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

/** Offline contract fixtures: no provider submissions or credentials.
 * @author Gabriel Chetty
 */
class ImentivVideoEmotionServiceTest {
    private static final String BASE = "https://imentiv.test";
    private static final UUID ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final String URL = "https://www.youtube.com/watch?v=fixture";
    private static final Instant NOW = Instant.parse("2026-10-27T00:00:00Z");
    private static final String STATUS = "{\"status\":\"completed\",\"speech_status\":\"completed\"}";
    private static final String ANALYTICS = """
            {"video_id":"video-1","duration":4,"timestamp_unit":"milliseconds","audio_id":"audio-1","text_id":"text-1",
             "emotion_analysis":{"overall":{"video":{"happy":0.7,"angry":0,"sad":0.1,"neutral":0.2,"contempt":0.1}}}}
            """;
    private static final String FRAMES = """
            {"processed_frames":[
              {"frame_id":0,"timestamp":0,"frame_image":"private-image","faces":[
                {"face_id":1,"box":[1,2,3,4],"emotions":{"happy":0.8,"neutral":0.2}},
                {"face_id":1,"emotions":{"happy":0.99}},
                {"face_id":2,"emotions":{"happy":0.2}}]},
              {"frame_id":1,"timestamp":1000,"faces":[{"face_id":1,"emotions":{"sad":0.5}}]}]}
            """;
    private static final String AUDIO = """
            {"id":"audio-1","status":"completed","average_audio_emotions":{"happy":0.5,"angry":0,"sad":0.2},
             "segment_audio_emotions":[{"start_millis":0,"end_millis":2000,"speaker_id":0,"emotions":{"happy":0.5}}]}
            """;
    private static final String TEXT = """
            {"id":"text-1","status":"completed","segments":[
              {"sentence":"never retained","emotions":{"joy":0.6,"admiration":0.5,"desire":0.4}},
              {"sentence":"nor this","emotions":{"joy":0.2,"admiration":0.1,"desire":0.8}}]}
            """;
    private final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    private final MutableClock clock = new MutableClock();
    private final ImentivVideoEmotionService service = new ImentivVideoEmotionService(builder, new ObjectMapper(), "fixture-key", BASE,
            true, 1, 0, 300, clock, false);
    private final List<ImentivVideoJob> saved = new ArrayList<>();

    @Test void oneSubmissionUsesOnlyLinkedReadsAndRetainsProvenanceBeforePolling() throws Exception {
        server.expect(requestTo(BASE + "/v2/videos")).andExpect(method(HttpMethod.POST))
                .andExpect(header("X-API-Key", "fixture-key")).andExpect(header("Referer", "https://vibematch.azurewebsites.net/"))
                .andExpect(content().string(containsString("name=\"video_url\"")))
                .andExpect(content().string(containsString(URL)))
                .andExpect(content().string(containsString("name=\"processing_fps\"")))
                .andExpect(content().string(containsString("name=\"transcription\"")))
                .andExpect(content().string(containsString("name=\"text_emotion\"")))
                .andExpect(content().string(containsString("name=\"diarization\"")))
                .andExpect(request -> assertEquals("SUBMITTING", saved.getLast().submissionState()))
                .andRespond(withSuccess("{\"id\":\"video-1\",\"status\":\"queue\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(BASE + "/v2/video/video-1/statuses?status=true&speech_status=true"))
                .andExpect(request -> assertEquals("video-1", saved.getLast().videoId()))
                .andRespond(withSuccess(STATUS, MediaType.APPLICATION_JSON));
        completeReads(ANALYTICS, FRAMES);
        var result = analyse(null);
        assertEquals("READY", result.visual().status()); assertEquals("READY", result.audio().status()); assertEquals("READY", result.text().status());
        assertEquals(.7, result.visual().output().emotionScores().get(ProfileEmotions.JOY));
        assertEquals(0, result.visual().output().emotionScores().get(ProfileEmotions.ANGER));
        assertFalse(result.visual().output().emotionScores().containsKey(ProfileEmotions.TRUST));
        assertFalse(result.visual().output().emotionScores().containsKey(ProfileEmotions.ANTICIPATION));
        assertEquals(.3, result.text().output().emotionScores().get(ProfileEmotions.TRUST), .00001);
        assertEquals(.6, result.text().output().emotionScores().get(ProfileEmotions.ANTICIPATION), .00001);
        assertEquals(.4, result.text().output().emotionScores().get(ProfileEmotions.JOY), .00001);
        assertEquals(2, result.frames().size()); assertEquals(2, result.frames().getFirst().faces().size());
        assertEquals(1, result.frames().get(1).timestampSeconds()); assertEquals("COMPLETED", result.job().submissionState());
        assertEquals("audio-1", result.job().audioId()); assertEquals("text-1", result.job().textId());
        String stored = new ObjectMapper().findAndRegisterModules().writeValueAsString(result);
        assertFalse(stored.contains("never retained")); assertFalse(stored.contains("private-image")); assertFalse(stored.contains("face_id"));
        server.verify();
    }

    @Test void resumesTheSavedVideoWithoutAnyNewPaidSubmission() {
        status(STATUS); completeReads(ANALYTICS, FRAMES);
        var result = analyse(job("SUBMITTED"));
        assertEquals("video-1", result.job().videoId()); assertEquals("READY", result.visual().status()); server.verify();
    }

    @Test void anAmbiguousSubmissionIsRecordedAndNeverAutomaticallyRepeated() {
        server.expect(requestTo(BASE + "/v2/videos")).andRespond(withException(new SocketTimeoutException("fixture submission timeout")));
        assertThrows(EmotionAnalysisException.class, () -> analyse(null));
        assertEquals("SUBMISSION_UNKNOWN", saved.getLast().submissionState());
        var failure = assertThrows(EmotionAnalysisException.class, () -> analyse(saved.getLast()));
        assertTrue(failure.getMessage().contains("No duplicate video")); server.verify();
    }

    @Test void aSuccessfulSubmissionWithoutAnIdIsAlsoUncertain() {
        server.expect(requestTo(BASE + "/v2/videos")).andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
        assertThrows(EmotionAnalysisException.class, () -> analyse(null));
        assertEquals("SUBMISSION_UNKNOWN", saved.getLast().submissionState()); server.verify();
    }

    @ParameterizedTest @ValueSource(ints={400,401,402,403,404,422})
    void aRejectedSubmissionStopsWithoutRetry(int status) {
        server.expect(requestTo(BASE + "/v2/videos")).andRespond(withStatus(HttpStatus.valueOf(status)));
        var failure = assertThrows(EmotionAnalysisException.class, () -> analyse(null));
        assertTrue(failure.getMessage().contains("HTTP " + status)); assertEquals("REJECTED", saved.getLast().submissionState()); server.verify();
    }

    @Test void retriesASafeStatusReadWithoutPostingAgain() {
        server.expect(requestTo(BASE + "/v2/video/video-1/statuses?status=true&speech_status=true"))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        status(STATUS); get("/v2/videos/video-1/multimodal-analytics", "{\"duration\":4,\"face_count\":0,\"no_speech\":true,\"emotion_analysis\":{\"overall\":{}}}");
        var result = analyse(job("SUBMITTED"));
        assertEquals("NO_FACES", result.visual().status()); assertEquals("NO_SPEECH", result.audio().status());
        assertEquals("NO_SPEECH", result.text().status()); assertNull(result.visual().output()); server.verify();
    }

    @Test void retainsGoodVisualReadingsWhenCompanionsFailOrHaveNoSpeech() {
        status(STATUS);
        get("/v2/videos/video-1/multimodal-analytics", ANALYTICS.replace(",\"text_id\":\"text-1\"", ",\"has_transcript\":false"));
        get("/v1/videos/video-1/frames?start_frame=0", "{\"processed_frames\":[]}");
        get("/v1/audios/audio-1", "{\"id\":\"audio-1\",\"status\":\"failed\"}");
        var result = analyse(job("SUBMITTED"));
        assertEquals("READY", result.visual().status()); assertEquals("FAILED", result.audio().status()); assertEquals("NO_SPEECH", result.text().status()); server.verify();
    }

    @Test void aDeadlineKeepsAvailableReadingsAndTheJobForResumption() {
        status(STATUS); get("/v2/videos/video-1/multimodal-analytics", ANALYTICS);
        get("/v1/videos/video-1/frames?start_frame=0", "{\"processed_frames\":[]}");
        server.expect(requestTo(BASE + "/v1/audios/audio-1")).andRespond(request -> {
            clock.advance(Duration.ofSeconds(540)); return withSuccess("{\"id\":\"audio-1\",\"status\":\"processing\"}", MediaType.APPLICATION_JSON).createResponse(request);
        });
        var result = analyse(job("SUBMITTED"));
        assertEquals("READY", result.visual().status()); assertEquals("TIMEOUT", result.audio().status()); assertEquals("TIMEOUT", result.text().status());
        assertEquals("TIMED_OUT", result.job().submissionState()); assertEquals("video-1", saved.getLast().videoId()); server.verify();
    }

    @Test void completedTranscriptionDoesNotMeanTheTextCompanionAlreadyExists() {
        String first = "{\"duration\":4,\"face_count\":0,\"has_transcript\":true,\"audio_id\":\"audio-1\",\"emotion_analysis\":{\"overall\":{}}}";
        status(STATUS); get("/v2/videos/video-1/multimodal-analytics", first); get("/v1/audios/audio-1", AUDIO);
        status(STATUS); get("/v2/videos/video-1/multimodal-analytics", first.replace("\"audio_id\"", "\"text_id\":\"text-1\",\"audio_id\""));
        get("/v1/texts/text-1", TEXT);
        List<String> events = new ArrayList<>();
        var result = service.analyse(ID, URL, NOW, NOW.plusSeconds(540), job("SUBMITTED"), saved::add,
                (name, reading) -> events.add(name + ":" + reading.status()));
        assertEquals("READY", result.text().status()); assertEquals("READY", result.audio().status());
        assertEquals("NO_FACES", result.visual().status());
        assertFalse(events.stream().anyMatch(event -> event.endsWith(":PROCESSING")));
        assertEquals(1, events.stream().filter(event -> event.equals("text:READY")).count()); server.verify();
    }

    @Test void doesNotGuessTheUnitOfAnUnqualifiedTimestamp() {
        status(STATUS); completeReads(ANALYTICS.replace(",\"timestamp_unit\":\"milliseconds\"", ""), FRAMES);
        var result = analyse(job("SUBMITTED"));
        assertEquals("READY", result.visual().status()); assertTrue(result.frames().isEmpty()); server.verify();
    }

    @Test void validatesInputBeforeAnyProviderCall() {
        assertThrows(IllegalArgumentException.class, () -> service.analyse(ID, "https://private.example/video", NOW, NOW.plusSeconds(540), null, saved::add, null));
        assertThrows(IllegalArgumentException.class, () -> service.analyse(ID, "https://user@youtube.com/watch?v=x", NOW, NOW.plusSeconds(540), null, saved::add, null));
        assertTrue(saved.isEmpty()); server.verify();
    }

    @Test void refusesToSubmitAfterDeadlineOrWhenDisabled() {
        assertThrows(EmotionAnalysisException.class, () -> service.analyse(ID, URL, NOW, NOW, null, saved::add, null));
        var disabled = new ImentivVideoEmotionService(builder, new ObjectMapper(), "", BASE, true, 1, 0, 300, clock, false);
        assertFalse(disabled.isEnabled()); assertThrows(EmotionAnalysisException.class, () -> disabled.analyse(ID, URL, NOW, NOW.plusSeconds(540), null, saved::add, null));
        assertTrue(saved.isEmpty()); server.verify();
    }

    @Test void aFailedAttemptFencePreventsSubmission() {
        assertThrows(IllegalStateException.class, () -> service.analyse(ID, URL, NOW, NOW.plusSeconds(540), null,
                ignored -> { throw new IllegalStateException("stale attempt"); }, null));
        server.verify();
    }

    @Test void deadlineExpiryWhileSavingTheFenceDoesNotStartAPaidRequest() {
        assertThrows(EmotionAnalysisException.class, () -> service.analyse(ID, URL, NOW, NOW.plusSeconds(540), null,
                job -> {
                    saved.add(job);
                    if ("SUBMITTING".equals(job.submissionState())) clock.advance(Duration.ofSeconds(541));
                }, null));
        assertEquals("NOT_SUBMITTED",saved.getLast().submissionState());
        server.verify();
    }

    @Test void aTlsFailureOnAReadStopsWithoutRetry() {
        server.expect(requestTo(BASE + "/v2/video/video-1/statuses?status=true&speech_status=true"))
                .andRespond(withException(new SSLHandshakeException("fixture certificate failure")));
        assertThrows(EmotionAnalysisException.class, () -> analyse(job("SUBMITTED")));
        server.verify();
    }

    private ImentivVideoResult analyse(ImentivVideoJob existing) { return service.analyse(ID, URL, NOW, NOW.plusSeconds(540), existing, saved::add, (name, result) -> {}); }
    private static ImentivVideoJob job(String state) { return new ImentivVideoJob("video-1", null, null, state, NOW, NOW); }
    private void status(String body) { get("/v2/video/video-1/statuses?status=true&speech_status=true", body); }
    private void get(String path, String body) { server.expect(requestTo(BASE + path)).andExpect(method(HttpMethod.GET)).andRespond(withSuccess(body, MediaType.APPLICATION_JSON)); }
    private void completeReads(String analytics, String frames) {
        get("/v2/videos/video-1/multimodal-analytics", analytics);
        get("/v1/videos/video-1/frames?start_frame=0", frames); get("/v1/videos/video-1/frames?start_frame=2", "{\"processed_frames\":[]}");
        get("/v1/audios/audio-1", AUDIO); get("/v1/texts/text-1", TEXT);
    }
    private static class MutableClock extends Clock {
        private Instant now = NOW;
        void advance(Duration amount) { now = now.plus(amount); }
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    }
}
