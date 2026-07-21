package com.vibematch.dto.youtube;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record YoutubeChannelSyncRequest(
        @NotBlank @Size(max = 255) String handle,
        UUID creatorId,
        @Size(max = 255) String displayName,
        @Min(1) @Max(100) Integer maxVideos
) {
}
