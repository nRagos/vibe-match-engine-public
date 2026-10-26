package com.vibematch.config;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Defines the collection, storage, and retention limits for prepared YouTube comments.
 * <p>
 * Byte budgets count the original UTF-8 comment text, rather than JSON or database
 * overhead. Per-video limits bound a collection before it is published; the shared
 * storage budget is enforced transactionally across all retained datasets.
 * </p>
 *
 * @author Gabriel Chetty
 */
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
