package com.vibematch.integration;

import com.vibematch.config.YoutubeApiProperties;
import com.vibematch.service.youtube.YoutubeChannelScan;
import com.vibematch.service.youtube.YoutubeDataApiClient;
import io.github.cdimascio.dotenv.Dotenv;
import org.junit.jupiter.api.Test;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import java.util.Optional;

import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Opt-in integration test that makes REAL YouTube Data API calls.
 *
 * Requirements:
 *   1. RUN_YOUTUBE_INTEGRATION_TESTS=true in .env or shell,
 *      or -DrunYoutubeIntegrationTests=true on the Maven command
 *   2. YOUTUBE_API_KEY is set in .env or shell
 *   3. Optionally set YOUTUBE_TEST_HANDLE in .env or shell, for example @YouTube
 *
 * Keep this disabled in normal builds so CI does not consume API quota.
 */
class YoutubeDataApiIntegrationTest {

    private static final Dotenv DOTENV = Dotenv.configure()
            .ignoreIfMissing()
            .load();

    @Test
    void scansOneRealUploadFromYoutubeDataApi() {
        assumeTrue(
                isEnabled(),
                "Set RUN_YOUTUBE_INTEGRATION_TESTS=true in .env/shell or pass -DrunYoutubeIntegrationTests=true.");

        String apiKey = configValue("YOUTUBE_API_KEY");
        assertTrue(StringUtils.hasText(apiKey), "YOUTUBE_API_KEY must be set for the live YouTube integration test.");

        String handle = Optional.ofNullable(configValue("YOUTUBE_TEST_HANDLE"))
                .filter(StringUtils::hasText)
                .orElse("@YouTube")
                .trim();
        if (handle.startsWith("@")) {
            handle = handle.substring(1);
        }

        YoutubeApiProperties properties = new YoutubeApiProperties();
        properties.setApiKey(apiKey);
        YoutubeDataApiClient client = new YoutubeDataApiClient(RestClient.builder(), properties);

        YoutubeChannelScan scan = client.scanChannel(handle, 1);

        assertNotNull(scan.channel());
        assertTrue(StringUtils.hasText(scan.channel().channelId()));
        assertTrue(StringUtils.hasText(scan.channel().uploadsPlaylistId()));
        assertTrue(scan.videos().size() <= 1);

        scan.videos().forEach(video -> {
            assertTrue(StringUtils.hasText(video.videoId()));
            assertTrue(StringUtils.hasText(video.title()));
            assertNotNull(video.publishedAt());
            assertTrue(video.durationSeconds() >= 0);
        });

        assertFalse(handle.isBlank());
    }

    private static boolean isEnabled() {
        return "true".equalsIgnoreCase(System.getProperty("runYoutubeIntegrationTests"))
                || "true".equalsIgnoreCase(configValue("RUN_YOUTUBE_INTEGRATION_TESTS"));
    }

    private static String configValue(String name) {
        String envValue = System.getenv(name);
        if (StringUtils.hasText(envValue)) {
            return envValue;
        }

        String propertyValue = System.getProperty(name);
        if (StringUtils.hasText(propertyValue)) {
            return propertyValue;
        }

        return DOTENV.get(name);
    }
}
