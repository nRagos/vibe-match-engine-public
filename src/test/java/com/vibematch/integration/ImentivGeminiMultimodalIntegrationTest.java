package com.vibematch.integration;

import com.vibematch.dto.ContentEmotionOutput;
import com.vibematch.dto.gemini.PlutchikScores;
import com.vibematch.dto.gemini.YoutubeVideoEmotionAnalysisResult;
import com.vibematch.model.EmotionVector;
import com.vibematch.model.enums.ProfileEmotions;
import com.vibematch.service.CreatorEmotionalProfileBuilder;
import com.vibematch.service.GeminiYoutubeVideoAnalysisService;
import com.vibematch.service.ImentivAudioEmotionService;
import com.vibematch.service.mapper.GeminiEmotionAnalysisMapper;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Integration test that makes REAL calls to both Gemini and Imentiv AI APIs.
 *
 * Requirements before running:
 *   1. RUN_IMENTIV_INTEGRATION_TESTS=true in .env or shell
 *   2. GEMINI_API_KEY is set in .env
 *   3. IMENTIV_API_KEY is set in .env
 *   4. Internet access (both APIs are external)
 *
 * This test analyses a public YouTube Short through two independent emotion
 * analysis models and shows how their signals compare and aggregate. It takes
 * 1 to 5 minutes depending on Imentiv's processing queue.
 *
 * @author Karabo Motsileng
 * @version 1.0
 * @since 2026-08-10
 */
@SpringBootTest
@ActiveProfiles("integration")
@EnabledIfEnvironmentVariable(named = "RUN_IMENTIV_INTEGRATION_TESTS", matches = "(?i)true")
class ImentivGeminiMultimodalIntegrationTest {

    private static final String TEST_SHORT_URL = "https://www.youtube.com/shorts/ETSJxCpkNEs";
    private static final UUID TEST_CONTENT_ID = UUID.randomUUID();

    @Autowired
    private GeminiYoutubeVideoAnalysisService geminiYoutubeVideoAnalysisService;

    @Autowired
    private ImentivAudioEmotionService imentivAudioEmotionService;

    @Autowired
    private CreatorEmotionalProfileBuilder creatorEmotionalProfileBuilder;

    @Autowired
    private GeminiEmotionAnalysisMapper geminiEmotionAnalysisMapper;

    @Test
    void fullPipeline_realYoutubeShort_producesMultimodalProfile() {

        // ---- STAGE 1: Gemini visual analysis ------------------------------

        System.out.println("\n" + "=".repeat(60));
        System.out.println("  STAGE 1 - Gemini visual analysis");
        System.out.println("=".repeat(60));
        System.out.println("  Short URL : " + TEST_SHORT_URL);
        System.out.println();

        YoutubeVideoEmotionAnalysisResult geminiResult =
                geminiYoutubeVideoAnalysisService.analyse(TEST_CONTENT_ID, TEST_SHORT_URL);

        assertNotNull(geminiResult, "Gemini result should not be null");
        assertNotNull(geminiResult.aggregateScores(), "Gemini scores should not be null");

        System.out.println("  GEMINI VISUAL ANALYSIS (holistic video interpretation)");
        printPlutchikTable(geminiResult.aggregateScores());
        System.out.println();
        System.out.println("  Dominant emotion : " + geminiResult.dominantEmotion());
        System.out.printf("  Confidence       : %.4f%n", geminiResult.confidence());
        System.out.println("=".repeat(60) + "\n");

        ContentEmotionOutput visualOutput =
                geminiEmotionAnalysisMapper.toVisualAnalysisOutput(geminiResult, null);

        // ---- STAGE 2: Imentiv audio analysis -------------------------------

        System.out.println("=".repeat(60));
        System.out.println("  STAGE 2 - Imentiv audio analysis");
        System.out.println("=".repeat(60));

        if (!imentivAudioEmotionService.isEnabled()) {
            System.out.println("  Imentiv API key not set. Skipping audio analysis.");
            Assumptions.assumeTrue(false);
            return;
        }

        ContentEmotionOutput audioOutput =
                imentivAudioEmotionService.analyseAudio(TEST_CONTENT_ID, TEST_SHORT_URL, null);

        assertNotNull(audioOutput, "Imentiv audio result should not be null");

        System.out.println("  IMENTIV AUDIO ANALYSIS (speech prosody measurement)");
        printPlutchikTable(audioOutput.emotionScores());
        System.out.println();
        System.out.println("  Note: Trust and Anticipation are excluded from audio signal (not measurable "
                + "from prosody); Gemini carries these dimensions as sole contributor.");
        System.out.println("=".repeat(60) + "\n");

        // ---- STAGE 3: Side-by-side comparison ------------------------------

        System.out.println("=".repeat(60));
        System.out.println("  STAGE 3 - Side-by-side comparison");
        System.out.println("=".repeat(60));
        System.out.println();
        System.out.printf("  %-15s %-18s %-18s %s%n", "Emotion", "Gemini (visual)", "Imentiv (audio)", "Delta");
        System.out.println("  " + "-".repeat(62));

        for (ProfileEmotions emotion : ProfileEmotions.values()) {
            double geminiValue = plutchikValue(geminiResult.aggregateScores(), emotion);
            if (audioOutput.emotionScores().containsKey(emotion)) {
                double imentivValue = audioOutput.emotionScores().get(emotion);
                double delta = imentivValue - geminiValue;
                System.out.printf("  %-15s %-18.4f %-18.4f %.4f%n",
                        emotion.name(), geminiValue, imentivValue, delta);
            } else {
                System.out.printf("  %-15s %-18.4f %-18s %s%n",
                        emotion.name(), geminiValue, "N/A (not measured)", "N/A");
            }
        }
        System.out.println("=".repeat(60) + "\n");

        // ---- STAGE 4: Aggregated profile -----------------------------------

        System.out.println("=".repeat(60));
        System.out.println("  STAGE 4 - Aggregated profile");
        System.out.println("=".repeat(60));
        System.out.println();

        List<ContentEmotionOutput> outputs = List.of(visualOutput, audioOutput);
        EmotionVector aggregatedVector = creatorEmotionalProfileBuilder.aggregateEmotionOutputs(outputs);

        assertNotNull(aggregatedVector, "Aggregated emotion vector should not be null");

        System.out.println("  AGGREGATED EMOTION PROFILE (visual weight 0.60, audio weight 0.40)");
        System.out.println("  " + "-".repeat(56));

        double totalWeight = 0.0;
        for (ProfileEmotions emotion : ProfileEmotions.values()) {
            double value = aggregatedVector.getWeight(emotion);
            assertNotNull(value, "Aggregated value for " + emotion + " should not be null");
            assertTrue(value >= 0.0 && value <= 1.0,
                    "Aggregated value for " + emotion + " should be between 0.0 and 1.0, was: " + value);
            totalWeight += value;
            System.out.printf("  %-15s %.4f%n", emotion.name(), value);
        }

        System.out.println();
        System.out.printf("  Total weight (sum of all 8 values) : %.4f%n", totalWeight);
        System.out.println("  A total that is not 1.0 confirms the aggregation preserves");
        System.out.println("  independent intensities rather than forcing a fixed composition.");
        System.out.println("=".repeat(60) + "\n");

        double geminiJoy = plutchikValue(geminiResult.aggregateScores(), ProfileEmotions.JOY);
        double imentivJoy = audioOutput.emotionScores().getOrDefault(ProfileEmotions.JOY, 0.0);
        double aggregatedJoy = aggregatedVector.getWeight(ProfileEmotions.JOY);

        assertTrue(
                Math.abs(aggregatedJoy - geminiJoy) > 0.0001 || Math.abs(aggregatedJoy - imentivJoy) > 0.0001,
                "Aggregated JOY should be a blend, not an exact copy of either signal");
    }

    // ---- Helpers ------------------------------------------------------------

    private void printPlutchikTable(PlutchikScores scores) {
        System.out.println("  " + "-".repeat(30));
        System.out.printf("  %-15s %.4f%n", "JOY", scores.joy());
        System.out.printf("  %-15s %.4f%n", "TRUST", scores.trust());
        System.out.printf("  %-15s %.4f%n", "FEAR", scores.fear());
        System.out.printf("  %-15s %.4f%n", "SURPRISE", scores.surprise());
        System.out.printf("  %-15s %.4f%n", "SADNESS", scores.sadness());
        System.out.printf("  %-15s %.4f%n", "DISGUST", scores.disgust());
        System.out.printf("  %-15s %.4f%n", "ANGER", scores.anger());
        System.out.printf("  %-15s %.4f%n", "ANTICIPATION", scores.anticipation());
    }

    private void printPlutchikTable(java.util.Map<ProfileEmotions, Double> scores) {
        System.out.println("  " + "-".repeat(30));
        for (ProfileEmotions emotion : ProfileEmotions.values()) {
            if (scores.containsKey(emotion)) {
                System.out.printf("  %-15s %.4f%n", emotion.name(), scores.get(emotion));
            } else {
                System.out.printf("  %-15s %s%n", emotion.name(), "N/A (not measured)");
            }
        }
    }

    private double plutchikValue(PlutchikScores scores, ProfileEmotions emotion) {
        return switch (emotion) {
            case JOY -> scores.joy();
            case TRUST -> scores.trust();
            case FEAR -> scores.fear();
            case SURPRISE -> scores.surprise();
            case SADNESS -> scores.sadness();
            case DISGUST -> scores.disgust();
            case ANGER -> scores.anger();
            case ANTICIPATION -> scores.anticipation();
        };
    }
}
