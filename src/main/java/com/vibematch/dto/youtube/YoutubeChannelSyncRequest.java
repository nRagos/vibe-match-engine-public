package com.vibematch.dto.youtube;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/**
 * Request to discover recent likely Shorts for a YouTube channel.
 * <p>
 * Supplying {@code creatorId} links the channel to an existing creator. When it
 * is absent, synchronisation creates a creator using {@code displayName} or the
 * normalised handle as a fallback.
 * </p>
 *
 * @param handle YouTube {@code @handle} or supported channel URL
 * @param creatorId existing creator to link, or {@code null} to create one
 * @param displayName optional name for a newly created creator
 * @param maxVideos optional upload scan depth between 1 and 100
 * @author Gabriel Chetty
 * @version 2.0
 * @since 2026-08-09
 */
public record YoutubeChannelSyncRequest(
        @NotBlank @Size(max = 255) String handle,
        UUID creatorId,
        @Size(max = 255) String displayName,
        @Min(1) @Max(100) Integer maxVideos
) {
}
