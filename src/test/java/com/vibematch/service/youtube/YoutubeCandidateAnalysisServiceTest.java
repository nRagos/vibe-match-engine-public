package com.vibematch.service.youtube;

import com.vibematch.dto.ContentEmotionOutput;
import com.vibematch.dto.gemini.PlutchikScores;
import com.vibematch.dto.gemini.YoutubeVideoEmotionAnalysisResult;
import com.vibematch.dto.youtube.YoutubeAnalysisResponse;
import com.vibematch.model.enums.YoutubeAnalysisState;
import com.vibematch.service.GeminiYoutubeVideoAnalysisService;
import org.junit.jupiter.api.Test;
import org.springframework.lang.Nullable;
import org.springframework.web.client.RestClient;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
class YoutubeCandidateAnalysisServiceTest {

    @Test
    void returnsStoredResultWithoutCallingGeminiWhenAlreadyAnalysed() {
        UUID candidateId = UUID.randomUUID();
        YoutubeAnalysisResponse stored = response(candidateId);
        RecordingPersistence persistence = new RecordingPersistence(
                new YoutubeAnalysisClaim(
                        candidateId,
                        "https://www.youtube.com/watch?v=abc",
                        Instant.now(),
                        true),
                stored);
        RecordingGemini gemini = new RecordingGemini();
        YoutubeCandidateAnalysisService service = new YoutubeCandidateAnalysisService(persistence, gemini);

        assertSame(stored, service.analyse(candidateId));
        org.junit.jupiter.api.Assertions.assertEquals(0, gemini.calls);
    }

    @Test
    void providerFailureMarksCandidateFailedAndRethrows() {
        UUID candidateId = UUID.randomUUID();
        RuntimeException failure = new RuntimeException("provider failed");
        String url = "https://www.youtube.com/watch?v=abc";
        RecordingPersistence persistence = new RecordingPersistence(
                new YoutubeAnalysisClaim(candidateId, url, Instant.now(), false),
                null);
        RecordingGemini gemini = new RecordingGemini();
        gemini.failure = failure;
        YoutubeCandidateAnalysisService service = new YoutubeCandidateAnalysisService(persistence, gemini);

        assertSame(failure, assertThrows(RuntimeException.class, () -> service.analyse(candidateId)));
        assertSame(failure, persistence.markedFailure);
    }

    @Test void streamedFailureKeepsTheProviderReasonEvenIfSavingTheFailureFails() {
        UUID id = UUID.randomUUID();
        var failure = new com.vibematch.service.exception.EmotionAnalysisException("Gemini temporarily unavailable (HTTP 503). Try again later.");
        var persistence = new RecordingPersistence(new YoutubeAnalysisClaim(id, "https://youtu.be/fixture", Instant.now(), false), null);
        persistence.saveFailure = new IllegalStateException("private persistence details");
        var gemini = new RecordingGemini(); gemini.failure = failure;
        var service = new YoutubeCandidateAnalysisService(persistence, gemini);
        var events = new java.util.ArrayList<Object>();
        try {
            assertSame(failure, assertThrows(RuntimeException.class, () -> service.analyse(id, false,
                    (event, data) -> { if (event.equals("analysis-failed")) events.add(data); })));
            org.junit.jupiter.api.Assertions.assertTrue(events.getFirst().toString().contains("503"));
            org.junit.jupiter.api.Assertions.assertFalse(events.getFirst().toString().contains("private"));
        } finally { service.shutdown(); }
    }

    private YoutubeAnalysisResponse response(UUID candidateId) {
        return new YoutubeAnalysisResponse(
                candidateId,
                YoutubeAnalysisState.ANALYSED,
                "model",
                "prompt",
                new PlutchikScores(1, 0, 0, 0, 0, 0, 0, 0),
                1,
                List.of(),
                List.of(),
                Instant.now(),
                UUID.randomUUID(),
                1,
                Map.of("joy", 1.0));
    }

    private static class RecordingPersistence extends YoutubeAnalysisPersistenceService {
        private final YoutubeAnalysisClaim claim;
        private final YoutubeAnalysisResponse stored;
        private Throwable markedFailure;
        private RuntimeException saveFailure;

        RecordingPersistence(YoutubeAnalysisClaim claim, YoutubeAnalysisResponse stored) {
            super(null, null, null, null, java.time.Clock.systemUTC());
            this.claim = claim;
            this.stored = stored;
        }

        @Override
        public UUID getCreatorId(UUID candidateId) {
            return UUID.fromString("00000000-0000-0000-0000-000000000001");
        }

        @Override
        public YoutubeAnalysisClaim claim(UUID candidateId, boolean refresh, Instant requestedAt) {
            return claim;
        }

        @Override
        public YoutubeAnalysisResponse getCompletedResult(UUID candidateId) {
            return stored;
        }

        @Override
        public YoutubeAnalysisResponse complete(
                UUID candidateId,
                YoutubeVideoEmotionAnalysisResult analysisResult,
                @Nullable ContentEmotionOutput audioOutput,
                @Nullable ContentEmotionOutput textOutput) {
            return stored;
        }

        @Override
        public void markFailed(UUID candidateId, UUID attemptId, Throwable failure) {
            this.markedFailure = failure;
            if (saveFailure != null) throw saveFailure;
        }
    }

    private static class RecordingGemini extends GeminiYoutubeVideoAnalysisService {
        private int calls;
        private RuntimeException failure;

        RecordingGemini() {
            super(RestClient.builder(), new ObjectMapper(), "key", "model");
        }

        @Override
        public YoutubeVideoEmotionAnalysisResult analyse(UUID candidateId, String youtubeWatchUrl, long durationSeconds) {
            calls++;
            if (failure != null) {
                throw failure;
            }
            return new YoutubeVideoEmotionAnalysisResult(
                    candidateId,
                    "model",
                    "prompt",
                    new PlutchikScores(1, 0, 0, 0, 0, 0, 0, 0),
                    "joy",
                    1,
                    List.of(),
                    List.of(),
                    null);
        }
    }
}
