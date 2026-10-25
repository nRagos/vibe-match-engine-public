package com.vibematch.config;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** Small, explicit budgets for Neon. Byte limits count original UTF-8 text, not index/JSON overhead. */
@Getter
@Setter
@Validated
@ConfigurationProperties(prefix = "youtube.comments")
public class YoutubeCommentPreparationProperties {
    @Min(1) @Max(5000)
    private int maxComments = 500;
    @Min(1) @Max(10485760)
    private long maxTextBytes = 1048576;
    @Min(1) @Max(50)
    private int maxPages = 5;
    @Min(1)
    private long maxTotalTextBytes = 16777216;
    @Min(1) @Max(29)
    private int retentionDays = 29;
}
