package com.vibematch.integration;

import com.vibematch.dto.hume.HumePredictionResult;
import com.vibematch.service.GeminiFrameEmotionAnalysisService;
import com.vibematch.service.hume.EmotionProcessingService;
import com.vibematch.service.hume.HumeEmotionExtractionService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.ActiveProfiles;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Integration test that makes a REAL call to the Hume API.
 *
 * Requirements before running:
 *   1. HUME_API_KEY is set in the .env file
 *   2. A video file exists at dev-videos/test-video.mp4
 *      (any .mp4 with a visible face and some speech works best)
 *
 * This test will take 1–3 minutes to complete while Hume processes the video.
 * That is expected — watch the logs for job state transitions.
 * 
 * @author Karabo Motsileng
 * @version 1.0
 * @since 2026-05-17
 */
@SpringBootTest
@ActiveProfiles("integration")
class EmotionProcessingIntegrationTest {

    @MockBean
    @SuppressWarnings("unused")
    private GeminiFrameEmotionAnalysisService geminiService;

    @Autowired
    private HumeEmotionExtractionService humeService;

    @Autowired
    private EmotionProcessingService processingService;

    // ── Change this to match your actual test video filename ─────────────
    private static final Path TEST_VIDEO = Path.of("dev-videos/t_wealth.with.kwanele_1.mp4");

    @Test
    void fullPipeline_realVideo_producesValidEmotionProfile() {

        System.out.println("\n" + "=".repeat(60));
        System.out.println("  STAGE 1 — Submitting video to Hume");
        System.out.println("=".repeat(60));
        System.out.println("  File : " + TEST_VIDEO.toAbsolutePath());
        System.out.println("  This will take 1–3 minutes. Watch for state updates below.");
        System.out.println();

        // ── STAGE 1: Send the video to Hume and get raw predictions ─────

        List<HumePredictionResult> rawResults =
                humeService.extractEmotionsFromFile(TEST_VIDEO);

        // Basic structural assertions on the raw response
        assertNotNull(rawResults,           "Raw results from Hume should not be null");
        assertFalse(rawResults.isEmpty(),   "Hume should return at least one prediction result");

        HumePredictionResult firstResult = rawResults.get(0);
        assertNotNull(firstResult.getResults(),                     "Results wrapper should not be null");
        assertNotNull(firstResult.getResults().getPredictions(),    "Predictions list should not be null");
        assertFalse(firstResult.getResults().getPredictions().isEmpty(), "Should have at least one file prediction");

        printRawResultSummary(rawResults);

        // ── STAGE 2: Run the real EmotionProcessingService ───────────────

        System.out.println("\n" + "=".repeat(60));
        System.out.println("  STAGE 2 — Processing raw predictions into emotion profile");
        System.out.println("=".repeat(60) + "\n");

        Map<String, Double> emotionProfile =
                processingService.buildEmotionProfile(rawResults);

        // The profile should have content
        assertNotNull(emotionProfile,        "Emotion profile should not be null");
        assertFalse(emotionProfile.isEmpty(),"Emotion profile should not be empty");

        // All scores should be valid probabilities
        emotionProfile.forEach((emotion, score) -> {
            assertNotNull(score, "Score for " + emotion + " should not be null");
            assertTrue(score >= 0.0 && score <= 1.0,
                    "Score for " + emotion + " should be between 0 and 1, was: " + score);
        });

        // The profile should be sorted — first entry should have the highest score
        double firstScore = emotionProfile.values().iterator().next();
        double maxScore   = emotionProfile.values().stream().mapToDouble(Double::doubleValue).max().orElse(0);
        assertEquals(firstScore, maxScore, 0.0001,
                "First entry in the profile should be the highest-scoring emotion");

        printEmotionProfile(emotionProfile);
    }

    // ── Pretty-print helpers ─────────────────────────────────────────────

    private void printRawResultSummary(List<HumePredictionResult> results) {
        System.out.println("  RAW RESPONSE SUMMARY");
        System.out.println("  " + "-".repeat(56));

        for (HumePredictionResult result : results) {
            if (result.getResults() == null) continue;

            for (var filePred : result.getResults().getPredictions()) {
                System.out.println("  File     : " + filePred.getFile());

                var models = filePred.getModels();
                if (models == null) continue;

                printModelSummary("face    ", models.getFace());
                printModelSummary("prosody ", models.getProsody());
                printModelSummary("language", models.getLanguage());
            }
        }
        System.out.println();
    }

    private void printModelSummary(String modelName, HumePredictionResult.ModelResult model) {
        if (model == null || model.getGroupedPredictions() == null) {
            System.out.println("  " + modelName + " : (no data)");
            return;
        }

        AtomicInteger totalFrames = new AtomicInteger();
        model.getGroupedPredictions().forEach(g -> {
            if (g.getPredictions() != null) totalFrames.addAndGet(g.getPredictions().size());
        });

        int groups = model.getGroupedPredictions().size();
        System.out.printf("  %s : %d group(s), %d frames/segments%n",
                modelName, groups, totalFrames.get());

        // Show the top 3 emotions from the very first frame/segment of this model
        var firstGroup = model.getGroupedPredictions().get(0);
        if (firstGroup.getPredictions() != null && !firstGroup.getPredictions().isEmpty()) {
            var firstFrame = firstGroup.getPredictions().get(0);
            if (firstFrame.getEmotions() != null) {
                System.out.println("           First frame top 3:");
                firstFrame.getEmotions().stream()
                        .sorted((a, b) -> Double.compare(b.getScore(), a.getScore()))
                        .limit(3)
                        .forEach(e -> System.out.printf("             %-22s %.4f%n", e.getName(), e.getScore()));
            }
        }
    }

    private void printEmotionProfile(Map<String, Double> profile) {
        int barWidth = 40;
        System.out.println("  FINAL AVERAGED EMOTION PROFILE");
        System.out.println("  (averaged across all frames, all models, sorted highest first)");
        System.out.println("  " + "-".repeat(56));

        AtomicInteger rank = new AtomicInteger(1);
        profile.forEach((emotion, score) -> {
            int filled = (int) (score * barWidth);
            String bar = "█".repeat(filled) + "░".repeat(barWidth - filled);
            System.out.printf("  %2d. %-22s %s %.4f%n",
                    rank.getAndIncrement(), emotion, bar, score);
        });

        System.out.println();
        System.out.println("  Total emotion dimensions : " + profile.size());
        System.out.println("  Dominant emotion         : " + profile.keySet().iterator().next());
        System.out.printf ("  Dominant score           : %.4f%n",
                profile.values().iterator().next());
        System.out.println("=".repeat(60) + "\n");
    }
}