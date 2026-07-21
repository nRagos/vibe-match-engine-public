package com.vibematch;

import java.util.List;

import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Profile;

import com.vibematch.config.HumeApiProperties;
import com.vibematch.dto.hume.HumePredictionResult;
import com.vibematch.service.hume.HumeEmotionExtractionService;

import java.nio.file.Path;

/**
 * Spring Boot entry point for the VibeMatch engine.
 * <p>
 * The application enables typed configuration for external emotion-analysis clients
 * and exposes the backend services used by the campaign builder, content upload
 * flow, and matching engine.
 * </p>
 *
 * @author Karabo Motsileng
 * @version 1.0
 * @since 2026-05-05
 */
@SpringBootApplication
@EnableConfigurationProperties(HumeApiProperties.class)
@EnableCaching
public class VibeMatchApplication {
    /**
     * Starts the Spring application context.
     */
    public static void main(String[] args) {
        SpringApplication.run(VibeMatchApplication.class, args);
    }

    /**
     * Development-only Hume smoke test that verifies configured API access against a local file.
     * <p>
     * This bean is active only under the {@code dev} profile and should be removed once
     * the manual provider smoke test is no longer needed.
     * </p>
     */
    @Bean
    @Profile("dev")
    public CommandLineRunner humeTest(HumeEmotionExtractionService humeService) {
        return args -> {
            Path video = Path.of("dev-videos/t_anni_kamaria_1.mp4");
            List<HumePredictionResult> results = humeService.extractEmotionsFromFile(video);
            System.out.println("=== HUME SMOKE TEST PASSED ===");
            System.out.println("Results count: " + results.size());
            if (!results.isEmpty() && results.get(0).getResults() != null) {
                var preds = results.get(0).getResults().getPredictions();
                if (preds != null && !preds.isEmpty()) {
                    var face = preds.get(0).getModels().getFace();
                    if (face != null && face.getGroupedPredictions() != null) {
                        var emotions = face.getGroupedPredictions().get(0)
                                          .getPredictions().get(0).getEmotions();
                        System.out.println("First frame, top 5 face emotions:");
                        emotions.stream()
                                .sorted((a, b) -> Double.compare(b.getScore(), a.getScore()))
                                .limit(5)
                                .forEach(e -> System.out.printf("  %-20s %.4f%n", e.getName(), e.getScore()));
                    }
                }
            }
        };
    }
}
