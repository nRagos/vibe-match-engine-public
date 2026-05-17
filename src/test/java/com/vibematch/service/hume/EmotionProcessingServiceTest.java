package com.vibematch.service.hume;

import com.vibematch.dto.hume.HumePredictionResult;
import com.vibematch.dto.hume.HumePredictionResult.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class EmotionProcessingServiceTest {

    private EmotionProcessingService service;

    @BeforeEach
    void setUp() {
        // No Spring context needed — just instantiate it directly
        service = new EmotionProcessingService();
    }

    // ── Helper: builds a single EmotionScore ─────────────────────────────

    private EmotionScore score(String name, double value) {
        EmotionScore s = new EmotionScore();
        s.setName(name);
        s.setScore(value);
        return s;
    }

    // ── Helper: wraps a list of EmotionScores into a full HumePredictionResult
    //    simulating what Hume returns for one video file, face model only ──

    private HumePredictionResult buildResult(List<EmotionScore>... frames) {
        // Build frame predictions
        List<FramePrediction> framePredictions = new java.util.ArrayList<>();
        for (int i = 0; i < frames.length; i++) {
            FramePrediction fp = new FramePrediction();
            fp.setFrame(i);
            fp.setTime(i * 0.033);
            fp.setEmotions(frames[i]);
            framePredictions.add(fp);
        }

        // Wrap in GroupedPrediction
        GroupedPrediction group = new GroupedPrediction();
        group.setId("unknown");
        group.setPredictions(framePredictions);

        // Wrap in ModelResult (face)
        ModelResult faceModel = new ModelResult();
        faceModel.setGroupedPredictions(List.of(group));

        // Wrap in ModelOutputs
        ModelOutputs models = new ModelOutputs();
        models.setFace(faceModel);
        // prosody and language left null — service should handle this gracefully

        // Wrap in FilePrediction
        FilePrediction file = new FilePrediction();
        file.setFile("test-video.mp4");
        file.setModels(models);

        // Wrap in Results
        Results results = new Results();
        results.setPredictions(List.of(file));

        // Wrap in top-level HumePredictionResult
        HumePredictionResult result = new HumePredictionResult();
        result.setResults(results);

        return result;
    }

    // ─────────────────────────────────────────────────────────────────────
    //  TEST 1 — averaging works correctly
    //
    //  Scenario: two frames, each with two emotions.
    //  Frame 0: Joy=0.8, Excitement=0.6
    //  Frame 1: Joy=0.4, Excitement=0.2
    //
    //  Expected averages:
    //    Joy       = (0.8 + 0.4) / 2 = 0.6
    //    Excitement = (0.6 + 0.2) / 2 = 0.4
    // ─────────────────────────────────────────────────────────────────────
    @Test
    void averagesScoresAcrossFramesCorrectly() {
        HumePredictionResult result = buildResult(
                List.of(score("Joy", 0.8), score("Excitement", 0.6)),   // frame 0
                List.of(score("Joy", 0.4), score("Excitement", 0.2))    // frame 1
        );

        Map<String, Double> profile = service.buildEmotionProfile(List.of(result));

        assertEquals(2, profile.size(), "Should have exactly 2 emotion dimensions");
        assertEquals(0.6, profile.get("Joy"),       0.0001, "Joy average should be 0.6");
        assertEquals(0.4, profile.get("Excitement"), 0.0001, "Excitement average should be 0.4");
    }

    // ─────────────────────────────────────────────────────────────────────
    //  TEST 2 — output is sorted highest score first
    //
    //  Scenario: three emotions where Amusement > Joy > Anxiety
    //  The map should iterate in that order.
    // ─────────────────────────────────────────────────────────────────────
    @Test
    void resultIsSortedByScoreDescending() {
        HumePredictionResult result = buildResult(
                List.of(
                        score("Joy",      0.5),
                        score("Amusement", 0.9),
                        score("Anxiety",  0.1)
                )
        );

        Map<String, Double> profile = service.buildEmotionProfile(List.of(result));

        List<String> orderedKeys = List.copyOf(profile.keySet());
        assertEquals("Amusement", orderedKeys.get(0), "Amusement (0.9) should be first");
        assertEquals("Joy",       orderedKeys.get(1), "Joy (0.5) should be second");
        assertEquals("Anxiety",   orderedKeys.get(2), "Anxiety (0.1) should be last");
    }

    // ─────────────────────────────────────────────────────────────────────
    //  TEST 3 — null models don't cause a crash
    //
    //  Scenario: prosody and language are null (no speech in video).
    //  The service should process only face and return normally.
    // ─────────────────────────────────────────────────────────────────────
    @Test
    void handlesNullModelsGracefully() {
        HumePredictionResult result = buildResult(
                List.of(score("Joy", 0.7))
        );
        // prosody and language are already null in buildResult() — this just
        // confirms the service doesn't throw

        assertDoesNotThrow(() -> service.buildEmotionProfile(List.of(result)));

        Map<String, Double> profile = service.buildEmotionProfile(List.of(result));
        assertEquals(0.7, profile.get("Joy"), 0.0001);
    }

    // ─────────────────────────────────────────────────────────────────────
    //  TEST 4 — empty results list returns an empty map (not a crash)
    //
    //  Scenario: Hume returned an empty list (shouldn't happen normally,
    //  but your service should be defensive about it).
    // ─────────────────────────────────────────────────────────────────────
    @Test
    void emptyResultsReturnsEmptyMap() {
        Map<String, Double> profile = service.buildEmotionProfile(List.of());
        assertNotNull(profile, "Profile should not be null");
        assertTrue(profile.isEmpty(), "Profile should be empty when no results provided");
    }

    // ─────────────────────────────────────────────────────────────────────
    //  TEST 5 — scores from multiple frames are all included in the average
    //
    //  Scenario: 4 frames of the same emotion, each with a different score.
    //  The average should be mathematically exact.
    //
    //  Scores: 0.2, 0.4, 0.6, 0.8  →  average = 0.5
    // ─────────────────────────────────────────────────────────────────────
    @Test
    void averagesAcrossManyFrames() {
        HumePredictionResult result = buildResult(
                List.of(score("Concentration", 0.2)),
                List.of(score("Concentration", 0.4)),
                List.of(score("Concentration", 0.6)),
                List.of(score("Concentration", 0.8))
        );

        Map<String, Double> profile = service.buildEmotionProfile(List.of(result));
        assertEquals(0.5, profile.get("Concentration"), 0.0001,
                "Average of 0.2, 0.4, 0.6, 0.8 should be 0.5");
    }

    // ─────────────────────────────────────────────────────────────────────
    //  TEST 6 — multiple source files are all included
    //
    //  Scenario: two separate videos analysed in one job.
    //  File 1: Joy=1.0
    //  File 2: Joy=0.0
    //  Combined average: (1.0 + 0.0) / 2 = 0.5
    // ─────────────────────────────────────────────────────────────────────
    @Test
    void combinesScoresAcrossMultipleFiles() {
        HumePredictionResult result1 = buildResult(List.of(score("Joy", 1.0)));
        HumePredictionResult result2 = buildResult(List.of(score("Joy", 0.0)));

        Map<String, Double> profile = service.buildEmotionProfile(List.of(result1, result2));
        assertEquals(0.5, profile.get("Joy"), 0.0001,
                "Joy from two files (1.0 and 0.0) should average to 0.5");
    }
}
