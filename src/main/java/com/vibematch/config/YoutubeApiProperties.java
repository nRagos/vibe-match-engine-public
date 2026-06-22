package com.vibematch.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.StringUtils;

@Getter
@Setter
@ConfigurationProperties(prefix = "youtube")
public class YoutubeApiProperties {

    private String apiKey;
    private String baseUrl = "https://www.googleapis.com/youtube/v3";
    private int maxUploadsPerSync = 100;

    public boolean isConfigured() {
        return StringUtils.hasText(apiKey);
    }
}
