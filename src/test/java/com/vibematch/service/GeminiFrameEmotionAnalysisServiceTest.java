package com.vibematch.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.vibematch.dto.gemini.FrameEmotionScore;
import com.vibematch.dto.gemini.PlutchikScores;
import com.vibematch.dto.gemini.VideoEmotionAnalysisResult;
import com.vibematch.service.exception.EmotionAnalysisException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;

class GeminiFrameEmotionAnalysisServiceTest {

    private static final String MODEL = "gemini-test-model";

    @TempDir
    private Path tempDir;

    private final GeminiFrameEmotionAnalysisService service =
            new GeminiFrameEmotionAnalysisService(new ObjectMapper(), "test-api-key", MODEL, 2);

    @Test
    void analyseFrameFolderReturnsEmptyResultWhenNoSupportedFramesExist() {
        UUID contentId = UUID.randomUUID();

        VideoEmotionAnalysisResult result = service.analyseFrameFolder(contentId, tempDir, 5, 30.0);

        assertEquals(contentId, result.contentId());
        assertEquals(MODEL, result.model());
        assertEquals("plutchik-frame-v1", result.promptVersion());
        assertTrue(result.frames().isEmpty());
        assertEquals(new PlutchikScores(0, 0, 0, 0, 0, 0, 0, 0), result.aggregateScores());
        assertEquals(1, result.warnings().size());
        assertTrue(result.warnings().get(0).contains("No supported image frames found"));
    }

    @Test
    void validateScoresClampsFrameScoresConfidenceAndNullLists() {
        List<FrameEmotionScore> rawFrames = List.of(new FrameEmotionScore(
                "frame-001.png",
                1,
                500L,
                new PlutchikScores(1.2, 0.4, -0.1, 0.3, 0.2, 0.1, 2.0, 0.0),
                "joy",
                1.5,
                null,
                null
        ));

        List<FrameEmotionScore> validated = validateScores(rawFrames);

        assertEquals(1, validated.size());
        FrameEmotionScore frame = validated.get(0);
        assertEquals(1.0, frame.scores().joy(), 0.0001);
        assertEquals(0.0, frame.scores().fear(), 0.0001);
        assertEquals(1.0, frame.scores().anger(), 0.0001);
        assertEquals(1.0, frame.confidence(), 0.0001);
        assertTrue(frame.evidence().isEmpty());
        assertTrue(frame.qualityFlags().isEmpty());
    }

    @Test
    void aggregateScoresUsesConfidenceWeightedFrameAverages() {
        List<FrameEmotionScore> frames = validateScores(List.of(
                new FrameEmotionScore(
                        "frame-001.png",
                        1,
                        0L,
                        new PlutchikScores(1.0, 0.2, 0, 0, 0, 0, 0, 0),
                        "joy",
                        1.0,
                        List.of("smile"),
                        List.of()
                ),
                new FrameEmotionScore(
                        "frame-002.png",
                        2,
                        500L,
                        new PlutchikScores(0.0, 0.8, 0, 0, 0, 0, 0, 0.6),
                        "trust",
                        0.5,
                        List.of("calm expression"),
                        List.of()
                )
        ));

        PlutchikScores aggregate = aggregateScores(frames);

        assertEquals(2.0 / 3.0, aggregate.joy(), 0.0001);
        assertEquals(0.4, aggregate.trust(), 0.0001);
        assertEquals(0.2, aggregate.anticipation(), 0.0001);
    }

    @Test
    void analyseImageRejectsUnsupportedFilesBeforeGeminiCall() throws IOException {
        Path textFile = tempDir.resolve("caption.txt");
        Files.writeString(textFile, "not an image");

        EmotionAnalysisException exception = assertThrows(
                EmotionAnalysisException.class,
                () -> service.analyseImage(UUID.randomUUID(), textFile)
        );

        assertTrue(exception.getMessage().contains("Failed to analyse image"));
        assertInstanceOf(IllegalArgumentException.class, exception.getCause());
        assertTrue(exception.getCause().getMessage().contains("Unsupported image type"));
    }

    private List<FrameEmotionScore> validateScores(List<FrameEmotionScore> frames) {
        List<FrameEmotionScore> validated = ReflectionTestUtils.invokeMethod(service, "validateScores", frames);
        assertNotNull(validated);
        return validated;
    }

    private PlutchikScores aggregateScores(List<FrameEmotionScore> frames) {
        PlutchikScores aggregate = ReflectionTestUtils.invokeMethod(service, "aggregateScores", frames);
        assertNotNull(aggregate);
        return aggregate;
    }
}
