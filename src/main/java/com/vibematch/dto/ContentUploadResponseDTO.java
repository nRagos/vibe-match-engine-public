package com.vibematch.dto;

import lombok.Builder;
import lombok.Getter;

import java.util.UUID;

/**
 * Response returned to the content upload screen after a file is stored and, when
 * supported, analysed.
 * <p>
 * The response intentionally includes both upload metadata and analysis outcome so
 * the frontend can distinguish "file stored only" from "creator emotional profile
 * updated".
 * </p>
 *
 * @author Karabo Motsileng
 * @version 1.0
 * @since 2026-05-18
 */
@Getter
@Builder
public class ContentUploadResponseDTO {
    /** Generated identifier assigned to the uploaded content file. */
    private UUID contentId;

    /** Creator updated by the upload, or null when no creator was supplied. */
    private UUID creatorId;

    /** Display name of the updated creator, when available. */
    private String creatorName;

    /** Original filename supplied by the browser. */
    private String filename;

    /** Detected media type for the saved upload. */
    private String mediaType;

    /** Analysis provider used for the file, such as GEMINI, HUME, or NONE. */
    private String analysisProvider;

    /** Whether the creator's aggregate emotional profile changed. */
    private boolean emotionalProfileUpdated;

    /** Human-readable status message for the UI. */
    private String message;
}
