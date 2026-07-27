package com.vibematch.dto;

import java.util.UUID;

public record CreatorPickerResponse(
        UUID id,
        String name,
        UUID youtubeAccountId,
        String youtubeHandle,
        int analysedContentCount,
        boolean hasEmotionalProfile
) {
}
