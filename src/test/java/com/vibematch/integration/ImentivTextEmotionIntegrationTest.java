package com.vibematch.integration;

import com.vibematch.dto.ContentEmotionOutput;
import com.vibematch.model.enums.ContentSignalType;
import com.vibematch.model.enums.ProfileEmotions;
import com.vibematch.service.ImentivTextEmotionService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Integration test that makes a REAL call to Imentiv's Text Emotion API.
 * <p>
 * Requirements before running:
 * <ol>
 *   <li>{@code RUN_IMENTIV_INTEGRATION_TESTS=true} in the OS environment</li>
 *   <li>{@code IMENTIV_API_KEY} is set in {@code .env}</li>
 *   <li>Internet access</li>
 * </ol>
 * <p>
 * This test submits a short emotionally expressive text to Imentiv,
 * waits for analysis to complete, and prints the raw 28-emotion response
 * plus the mapped Plutchik scores. Use the output to verify DTO field
 * names and the 28-to-8 mapper once it exists.
 *
 * @author Karabo Motsileng
 */
@SpringBootTest
@ActiveProfiles("integration")
@EnabledIfEnvironmentVariable(named = "RUN_IMENTIV_INTEGRATION_TESTS", matches = "(?i)true")
class ImentivTextEmotionIntegrationTest {

    private static final UUID TEST_CONTENT_ID = UUID.randomUUID();
    private static final String TEST_TEXT =
            "I can't believe we finally did it! After months of hard work, "
            + "the team pulled off something truly incredible. I'm so proud of everyone. "
            + "This is just the beginning.";

    @Autowired
    private ImentivTextEmotionService imentivTextEmotionService;

    @Test
    void analyseText_realApiCall_returnsTextEmotionOutput() {
        System.out.println("\n" + "=".repeat(60));
        System.out.println("  IMENTIV TEXT EMOTION ANALYSIS");
        System.out.println("=".repeat(60));
        System.out.println("  Input text : " + TEST_TEXT);
        System.out.println();

        assertTrue(imentivTextEmotionService.isEnabled(),
                "IMENTIV_API_KEY must be configured for this integration test");

        ContentEmotionOutput output = imentivTextEmotionService.analyseText(
                TEST_CONTENT_ID, TEST_TEXT, Instant.now());

        assertNotNull(output, "Text analysis output should not be null");
        assertEquals(ContentSignalType.CAPTION_TEXT, output.signalType(),
                "Signal type should be CAPTION_TEXT");
        assertNotNull(output.emotionScores(), "Emotion scores map should not be null");
        assertFalse(output.emotionScores().isEmpty(), "Emotion scores should not be empty");

        System.out.println("  MAPPED PLUTCHIK SCORES");
        System.out.println("  " + "-".repeat(30));
        for (ProfileEmotions emotion : ProfileEmotions.values()) {
            Double score = output.emotionScores().get(emotion);
            System.out.printf("  %-15s %s%n",
                    emotion.name(),
                    score != null ? String.format("%.4f", score) : "n/a");
        }
        System.out.println();
        System.out.println("  Signal type       : " + output.signalType());
        System.out.println("  Content ID        : " + output.contentId());
        System.out.printf("  Importance weight : %.2f%n", output.contentImportanceWeight());
        System.out.println("=".repeat(60) + "\n");
    }
}
