package com.vibematch.dto;

import lombok.Builder;
import lombok.Getter;

import java.util.UUID;

@Getter
@Builder
public class ContentUploadResponseDTO {
    private UUID contentId;
    private UUID creatorId;
    private String creatorName;
    private String filename;
    private String mediaType;
    private String analysisProvider;
    private boolean emotionalProfileUpdated;
    private String message;
}
