package com.vibematch.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Configuration properties for integrating with the Hume API.
 *
 * @author Karabo Motsileng
 * @version 1.0
 * @since 2026-05-15
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "hume")
public class HumeApiProperties {
    private String apiKey;
    private String baseUrl = "https://api.hume.ai";
    private int jobTimeoutSeconds = 300;
    private long initialPollIntervalMs = 2000;
    private String callbackUrl; // null = polling mode, set for webhook mode
}