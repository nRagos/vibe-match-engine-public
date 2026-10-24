package com.vibematch;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Profile;

import com.vibematch.config.HumeApiProperties;
import com.vibematch.config.YoutubeApiProperties;
import com.vibematch.config.YoutubeCommentPreparationProperties;

/**
 * Spring Boot entry point for the VibeMatch engine.
 * <p>
 * The application enables typed configuration for external emotion-analysis clients
 * and exposes the backend services used by the campaign builder, YouTube content
 * analysis flow, and matching engine.
 * </p>
 *
 * @author Karabo Motsileng
 * @version 1.0
 * @since 2026-05-05
 */
@SpringBootApplication
@EnableConfigurationProperties({HumeApiProperties.class, YoutubeApiProperties.class, YoutubeCommentPreparationProperties.class})
@EnableCaching
@EnableScheduling
public class VibeMatchApplication {
    /**
     * Starts the Spring application context.
     */
    public static void main(String[] args) {
        SpringApplication.run(VibeMatchApplication.class, args);
    }

}
