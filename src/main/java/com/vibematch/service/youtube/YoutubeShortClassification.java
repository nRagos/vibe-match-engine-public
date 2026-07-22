package com.vibematch.service.youtube;

import com.vibematch.model.enums.YoutubeShortConfidence;

public record YoutubeShortClassification(
        YoutubeShortConfidence confidence,
        String reason
) {
}
