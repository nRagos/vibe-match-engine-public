package com.vibematch;

import java.util.List;

import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Profile;

import com.vibematch.config.HumeApiProperties;
import com.vibematch.dto.hume.HumePredictionResult;
import com.vibematch.service.hume.HumeEmotionExtractionService;

import io.github.cdimascio.dotenv.Dotenv;

import java.nio.file.Path;

@SpringBootApplication
@EnableConfigurationProperties(HumeApiProperties.class)
public class VibeMatchApplication {
    public static void main(String[] args) {
        loadDotenv();
        SpringApplication.run(VibeMatchApplication.class, args);
    }

    private static void loadDotenv() {
        Dotenv dotenv = Dotenv.configure()
                .ignoreIfMissing()
                .load();

        dotenv.entries().forEach(entry -> {
            if (System.getProperty(entry.getKey()) == null && System.getenv(entry.getKey()) == null) {
                System.setProperty(entry.getKey(), entry.getValue());
            }
        });
    }

    // TEMPORARY — remove after smoke test passes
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
