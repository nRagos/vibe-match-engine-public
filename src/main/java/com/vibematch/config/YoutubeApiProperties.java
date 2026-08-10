package com.vibematch.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.StringUtils;

/**
 * External configuration used by the YouTube Data API client.
 * <p>
 * Values are bound from the {@code youtube.*} configuration namespace. Defaults keep
 * local configuration small, while {@link #isConfigured()} deliberately treats the
 * API key as the only required credential so callers can fail with a clear service
 * configuration error before making an outbound request.
 * </p>
 *
 * @author Gabriel Chetty
 * @version 2.0
 * @since 2026-08-09
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "youtube")
public class YoutubeApiProperties {

    /** API credential supplied to Google; blank values mean YouTube sync is unavailable. */
    private String apiKey;

    /** Base URL of the YouTube Data API, overridable for tests or compatible gateways. */
    private String baseUrl = "https://www.googleapis.com/youtube/v3";

    /** Default upper bound on uploads inspected during one channel synchronisation. */
    private int maxUploadsPerSync = 10;

    /**
     * Reports whether the minimum credential required for YouTube API calls is present.
     *
     * @return {@code true} when the configured API key contains non-whitespace text
     */
    public boolean isConfigured() {
        return StringUtils.hasText(apiKey);
    }
}
