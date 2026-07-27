package com.vibematch.integration;

import com.vibematch.dto.hume.HumePredictionResult;
import com.vibematch.dto.hume.MultimodalEmotionResult;
import com.vibematch.service.hume.EmotionProcessingService;
import com.vibematch.service.hume.HumeEmotionExtractionService;
import com.vibematch.service.hume.MultimodalEmotionProcessingService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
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
 * <p>
 * Unlike {@link EmotionProcessingIntegrationTest}, this test validates the
 * multimodal-aware pipeline: it checks that per-modality emotion scores are
 * preserved (rather than flattened) by {@link MultimodalEmotionProcessingService},
 * and that {@link MultimodalEmotionResult#getCombinedProfile()} remains
 * backward-compatible with the original {@link EmotionProcessingService}'s
 * flat emotion profile.
 *
 * @author Karabo Motsileng
 * @version 1.0
 * @since 2026-06-08
 */
@SpringBootTest(properties = "gemini.api-key=test-gemini-key")
@ActiveProfiles("integration")
@EnabledIfEnvironmentVariable(named = "RUN_HUME_INTEGRATION_TESTS", matches = "(?i)true")
class MultimodalEmotionProcessingIntegrationTest {

    @Autowired
    private HumeEmotionExtractionService humeService;

    @Autowired
    private MultimodalEmotionProcessingService multimodalService;

    @Autowired
    private EmotionProcessingService processingService;

    // ── Change this to match your actual test video filename ─────────────
    private static final Path TEST_VIDEO = Path.of("dev-videos/t_wealth.with.kwanele_1.mp4");

    @Test
    void fullPipeline_realVideo_producesValidMultimodalProfile() {

        System.out.println("\n" + "=".repeat(60));
        System.out.println("  STAGE 1 - Submitting video to Hume");
        System.out.println("=".repeat(60));
        System.out.println("  File : " + TEST_VIDEO.toAbsolutePath());
        System.out.println("  This will take 1-3 minutes. Watch for state updates below.");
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

        // ── STAGE 2: Run the real MultimodalEmotionProcessingService ─────

        System.out.println("\n" + "=".repeat(60));
        System.out.println("  STAGE 2 - Processing raw predictions into multimodal profile");
        System.out.println("=".repeat(60) + "\n");

        MultimodalEmotionResult multimodalProfile =
                multimodalService.buildMultimodalProfile(rawResults);

        assertNotNull(multimodalProfile, "Multimodal profile should not be null");

        boolean hasContent =
                (multimodalProfile.getFace() != null && !multimodalProfile.getFace().isEmpty())
                || (multimodalProfile.getProsody() != null && !multimodalProfile.getProsody().isEmpty())
                || (multimodalProfile.getLanguage() != null && !multimodalProfile.getLanguage().isEmpty());

        assertTrue(hasContent, "At least one modality map should be non-null and non-empty");

        // All scores in every modality should be valid probabilities, and
        // each non-empty modality map should be sorted descending
        for (Map<String, Double> modalityProfile : List.of(
                multimodalProfile.getFace() != null ? multimodalProfile.getFace() : Map.<String, Double>of(),
                multimodalProfile.getProsody() != null ? multimodalProfile.getProsody() : Map.<String, Double>of(),
                multimodalProfile.getLanguage() != null ? multimodalProfile.getLanguage() : Map.<String, Double>of())) {

            modalityProfile.forEach((emotion, score) -> {
                assertNotNull(score, "Score for " + emotion + " should not be null");
                assertTrue(score >= 0.0 && score <= 1.0,
                        "Score for " + emotion + " should be between 0 and 1, was: " + score);
            });

            if (!modalityProfile.isEmpty()) {
                double firstScore = modalityProfile.values().iterator().next();
                double maxScore = modalityProfile.values().stream().mapToDouble(Double::doubleValue).max().orElse(0);
                assertEquals(firstScore, maxScore, 0.0001,
                        "First entry in the modality profile should be the highest-scoring emotion");
            }
        }

        assertFalse(multimodalProfile.getAvailableModalities().isEmpty(),
                "At least one modality should be reported as available");

        printMultimodalProfile(multimodalProfile);

        // ── STAGE 3: Backward compatibility with the flat profile ────────

        System.out.println("\n" + "=".repeat(60));
        System.out.println("  STAGE 3 - Backward compatibility with flat emotion profile");
        System.out.println("=".repeat(60) + "\n");

        Map<String, Double> legacyProfile = processingService.buildEmotionProfile(rawResults);
        Map<String, Double> combinedProfile = multimodalProfile.getCombinedProfile();

        assertNotNull(legacyProfile,   "Legacy flat profile should not be null");
        assertNotNull(combinedProfile, "Combined profile should not be null");

        int discrepancies = 0;
        for (Map.Entry<String, Double> entry : legacyProfile.entrySet()) {
            String emotion = entry.getKey();
            Double legacyScore = entry.getValue();
            Double combinedScore = combinedProfile.get(emotion);

            if (combinedScore == null) {
                System.out.printf("  MISSING in combined profile: %-22s legacy=%.4f%n", emotion, legacyScore);
                discrepancies++;
                continue;
            }

            if (Math.abs(legacyScore - combinedScore) > 0.0001) {
                System.out.printf("  MISMATCH: %-22s legacy=%.4f combined=%.4f%n",
                        emotion, legacyScore, combinedScore);
                discrepancies++;
            }
        }

        if (discrepancies == 0) {
            System.out.println("  No discrepancies found — combined profile matches the legacy flat profile.");
        }
        System.out.println("=".repeat(60) + "\n");

        assertEquals(0, discrepancies,
                "Combined profile should match the legacy flat profile within tolerance for all shared emotions");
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

    private void printMultimodalProfile(MultimodalEmotionResult profile) {
        System.out.println("  PER-MODALITY EMOTION PROFILES");
        System.out.println("  (averaged across all frames per model, sorted highest first)");
        System.out.println("  " + "-".repeat(56));

        printModalityProfile("FACE",     profile.getFace());
        printModalityProfile("PROSODY",  profile.getProsody());
        printModalityProfile("LANGUAGE", profile.getLanguage());

        System.out.println("  Available modalities : " + profile.getAvailableModalities());
        System.out.println("=".repeat(60) + "\n");
    }

    private void printModalityProfile(String modalityName, Map<String, Double> profile) {
        int barWidth = 40;

        System.out.println("\n  " + modalityName + " (" +
                (profile == null ? 0 : profile.size()) + " dimensions)");

        if (profile == null || profile.isEmpty()) {
            System.out.println("    (no data)");
            return;
        }

        AtomicInteger rank = new AtomicInteger(1);
        profile.forEach((emotion, score) -> {
            int filled = (int) (score * barWidth);
            String bar = "█".repeat(filled) + "░".repeat(barWidth - filled);
            System.out.printf("  %2d. %-22s %s %.4f%n",
                    rank.getAndIncrement(), emotion, bar, score);
        });

        System.out.println("  Dominant emotion : " + profile.keySet().iterator().next());
    }
}
