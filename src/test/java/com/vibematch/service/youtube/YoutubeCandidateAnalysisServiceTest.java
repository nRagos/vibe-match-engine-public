package com.vibematch.service.youtube;

import com.vibematch.dto.ContentEmotionOutput;
import com.vibematch.dto.gemini.PlutchikScores;
import com.vibematch.dto.gemini.YoutubeVideoEmotionAnalysisResult;
import com.vibematch.dto.youtube.YoutubeAnalysisResponse;
import com.vibematch.model.enums.ContentSignalType;
import com.vibematch.model.enums.ProfileEmotions;
import com.vibematch.model.enums.YoutubeAnalysisState;
import com.vibematch.service.GeminiYoutubeVideoAnalysisService;
import com.vibematch.service.ImentivAudioEmotionService;
import com.vibematch.service.ImentivTextEmotionService;
import org.junit.jupiter.api.Test;
import org.springframework.lang.Nullable;
import org.springframework.web.client.RestClient;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;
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

    @Test
    void geminiFailureFallsBackToImentivAudio() {
        UUID candidateId = UUID.randomUUID();
        String url = "https://www.youtube.com/watch?v=abc";
        YoutubeAnalysisResponse stored = response(candidateId);
        RecordingPersistence persistence = new RecordingPersistence(
                new YoutubeAnalysisClaim(candidateId, url, Instant.now(), false),
                stored);
        RecordingGemini gemini = new RecordingGemini();
        gemini.failure = new RuntimeException("503 Service Unavailable");
        ContentEmotionOutput audio = ContentEmotionOutput.defaultImportance(
                candidateId.toString(),
                ContentSignalType.AUDIO_ANALYSIS,
                Instant.now(),
                Map.of(ProfileEmotions.JOY, 0.5));
        YoutubeCandidateAnalysisService service = new YoutubeCandidateAnalysisService(
                persistence, gemini, new YoutubeCreatorAnalysisLockRegistry(),
                new FakeImentivAudio(audio, null), null, null);

        assertSame(stored, service.analyse(candidateId));
        assertTrue(persistence.completeCalled);
        assertNull(persistence.completedResult);
        assertSame(audio, persistence.completedAudio);
        assertNull(persistence.markedFailure);
    }

    @Test
    void textAnalysisUsesTranscriptEvenWhenGeminiFails() {
        UUID candidateId = UUID.randomUUID();
        String url = "https://www.youtube.com/watch?v=abc";
        RecordingPersistence persistence = new RecordingPersistence(
                new YoutubeAnalysisClaim(candidateId, url, Instant.now(), false),
                response(candidateId));
        RecordingGemini gemini = new RecordingGemini();
        gemini.failure = new RuntimeException("503 Service Unavailable");
        ContentEmotionOutput audio = output(candidateId, ContentSignalType.AUDIO_ANALYSIS);
        ContentEmotionOutput text = output(candidateId, ContentSignalType.CAPTION_TEXT);
        FakeImentivText imentivText = new FakeImentivText(text);
        YoutubeCandidateAnalysisService service = new YoutubeCandidateAnalysisService(
                persistence, gemini, new YoutubeCreatorAnalysisLockRegistry(),
                new FakeImentivAudio(audio, null), imentivText,
                new FakeTranscript(Optional.of("I love this new camera.")));

        service.analyse(candidateId);

        assertEquals("I love this new camera.", imentivText.analysedText);
        assertSame(text, persistence.completedText);
        assertSame(audio, persistence.completedAudio);
    }

    @Test
    void videoWithoutSpeechSkipsTextAnalysis() {
        UUID candidateId = UUID.randomUUID();
        String url = "https://www.youtube.com/watch?v=abc";
        RecordingPersistence persistence = new RecordingPersistence(
                new YoutubeAnalysisClaim(candidateId, url, Instant.now(), false),
                response(candidateId));
        FakeImentivText imentivText = new FakeImentivText(output(candidateId, ContentSignalType.CAPTION_TEXT));
        YoutubeCandidateAnalysisService service = new YoutubeCandidateAnalysisService(
                persistence, new RecordingGemini(), new YoutubeCreatorAnalysisLockRegistry(),
                null, imentivText, new FakeTranscript(Optional.empty()));

        service.analyse(candidateId);

        assertNull(imentivText.analysedText);
        assertTrue(persistence.completeCalled);
        assertNull(persistence.completedText);
    }

    @Test
    void doesNotWaitForGeminiOnceImentivAnalysesHaveFinished() {
        UUID candidateId = UUID.randomUUID();
        String url = "https://www.youtube.com/watch?v=abc";
        RecordingPersistence persistence = new RecordingPersistence(
                new YoutubeAnalysisClaim(candidateId, url, Instant.now(), false),
                response(candidateId));
        RecordingGemini gemini = new RecordingGemini();
        gemini.blockUntil = new CountDownLatch(1);
        ContentEmotionOutput audio = output(candidateId, ContentSignalType.AUDIO_ANALYSIS);
        ContentEmotionOutput text = output(candidateId, ContentSignalType.CAPTION_TEXT);
        YoutubeCandidateAnalysisService service = new YoutubeCandidateAnalysisService(
                persistence, gemini, new YoutubeCreatorAnalysisLockRegistry(),
                new FakeImentivAudio(audio, null), new FakeImentivText(text),
                new FakeTranscript(Optional.of("I love this new camera.")));

        try {
            assertTimeoutPreemptively(Duration.ofSeconds(10), () -> service.analyse(candidateId));
        } finally {
            gemini.blockUntil.countDown();
        }

        assertTrue(persistence.completeCalled);
        assertNull(persistence.completedResult);
        assertSame(audio, persistence.completedAudio);
        assertSame(text, persistence.completedText);
        assertNull(persistence.markedFailure);
    }

    @Test
    void completesFromTextAloneWhenGeminiAndAudioFail() {
        UUID candidateId = UUID.randomUUID();
        String url = "https://www.youtube.com/watch?v=abc";
        RecordingPersistence persistence = new RecordingPersistence(
                new YoutubeAnalysisClaim(candidateId, url, Instant.now(), false),
                response(candidateId));
        RecordingGemini gemini = new RecordingGemini();
        gemini.failure = new RuntimeException("503 Service Unavailable");
        ContentEmotionOutput text = output(candidateId, ContentSignalType.CAPTION_TEXT);
        YoutubeCandidateAnalysisService service = new YoutubeCandidateAnalysisService(
                persistence, gemini, new YoutubeCreatorAnalysisLockRegistry(),
                new FakeImentivAudio(null, new RuntimeException("imentiv down")), new FakeImentivText(text),
                new FakeTranscript(Optional.of("I love this new camera.")));

        service.analyse(candidateId);

        assertTrue(persistence.completeCalled);
        assertNull(persistence.completedResult);
        assertNull(persistence.completedAudio);
        assertSame(text, persistence.completedText);
    }

    private ContentEmotionOutput output(UUID candidateId, ContentSignalType type) {
        return ContentEmotionOutput.defaultImportance(
                candidateId.toString(), type, Instant.now(), Map.of(ProfileEmotions.JOY, 0.5));
    }

    @Test
    void geminiAndImentivFailureMarksCandidateFailedWithGeminiError() {
        UUID candidateId = UUID.randomUUID();
        String url = "https://www.youtube.com/watch?v=abc";
        RuntimeException geminiFailure = new RuntimeException("503 Service Unavailable");
        RecordingPersistence persistence = new RecordingPersistence(
                new YoutubeAnalysisClaim(candidateId, url, Instant.now(), false),
                null);
        RecordingGemini gemini = new RecordingGemini();
        gemini.failure = geminiFailure;
        YoutubeCandidateAnalysisService service = new YoutubeCandidateAnalysisService(
                persistence, gemini, new YoutubeCreatorAnalysisLockRegistry(),
                new FakeImentivAudio(null, new RuntimeException("imentiv down")), null, null);

        assertSame(geminiFailure, assertThrows(RuntimeException.class, () -> service.analyse(candidateId)));
        assertSame(geminiFailure, persistence.markedFailure);
        assertFalse(persistence.completeCalled);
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
        private boolean completeCalled;
        private YoutubeVideoEmotionAnalysisResult completedResult;
        private ContentEmotionOutput completedAudio;
        private ContentEmotionOutput completedText;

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
        public YoutubeAnalysisClaim claim(UUID candidateId) {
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
            this.completeCalled = true;
            this.completedResult = analysisResult;
            this.completedAudio = audioOutput;
            this.completedText = textOutput;
            return stored;
        }

        @Override
        public void markFailed(UUID candidateId, Throwable failure) {
            this.markedFailure = failure;
        }
    }

    private static class RecordingGemini extends GeminiYoutubeVideoAnalysisService {
        private int calls;
        private RuntimeException failure;
        /** When set, the call hangs until it is released, like a stalled Gemini request. */
        private CountDownLatch blockUntil;

        RecordingGemini() {
            super(RestClient.builder(), new ObjectMapper(), "key", "model");
        }

        @Override
        public YoutubeVideoEmotionAnalysisResult analyse(UUID candidateId, String youtubeWatchUrl) {
            calls++;
            if (blockUntil != null) {
                try {
                    blockUntil.await();
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                }
            }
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

    private static class FakeImentivAudio extends ImentivAudioEmotionService {
        private final ContentEmotionOutput output;
        private final RuntimeException failure;

        FakeImentivAudio(ContentEmotionOutput output, RuntimeException failure) {
            super(RestClient.builder(), new ObjectMapper(), "key", "http://localhost", 1, 1);
            this.output = output;
            this.failure = failure;
        }

        @Override
        public ContentEmotionOutput analyseAudio(UUID contentId, String youtubeWatchUrl, Instant postedAt) {
            if (failure != null) {
                throw failure;
            }
            return output;
        }
    }

    private static class FakeImentivText extends ImentivTextEmotionService {
        private final ContentEmotionOutput output;
        private volatile String analysedText;

        FakeImentivText(ContentEmotionOutput output) {
            super(RestClient.builder(), new ObjectMapper(), "key", "http://localhost", 1, 1);
            this.output = output;
        }

        @Override
        public ContentEmotionOutput analyseText(UUID contentId, String text, Instant postedAt) {
            this.analysedText = text;
            return output;
        }
    }

    private static class FakeTranscript extends YoutubeTranscriptService {
        private final Optional<String> transcript;

        FakeTranscript(Optional<String> transcript) {
            super(RestClient.create());
            this.transcript = transcript;
        }

        @Override
        public Optional<String> fetchTranscript(UUID candidateId, String youtubeWatchUrl) {
            return transcript;
        }
    }
}
