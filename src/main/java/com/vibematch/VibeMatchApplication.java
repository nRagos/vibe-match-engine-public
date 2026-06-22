package com.vibematch;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

import com.vibematch.config.HumeApiProperties;
import com.vibematch.config.YoutubeApiProperties;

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
@EnableConfigurationProperties({HumeApiProperties.class, YoutubeApiProperties.class})
public class VibeMatchApplication {
    /**
     * Starts the Spring application context.
     */
    public static void main(String[] args) {
        SpringApplication.run(VibeMatchApplication.class, args);
    }

}
