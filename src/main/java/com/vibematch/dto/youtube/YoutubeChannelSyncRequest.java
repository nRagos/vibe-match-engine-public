package com.vibematch.dto.youtube;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record YoutubeChannelSyncRequest(
        @NotBlank @Size(max = 255) String handle,
        UUID creatorId,
        @Size(max = 255) String displayName
) {
}
