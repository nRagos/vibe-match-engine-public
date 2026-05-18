package com.vibematch.controller;

import com.vibematch.dto.ContentUploadResponseDTO;
import com.vibematch.service.ContentUploadService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

/**
 * REST controller for uploading creator content into the emotion analysis pipeline.
 * <p>
 * The endpoint accepts the media file plus either an existing creator identifier or
 * a creator CSV. Validation here is intentionally thin: request shape errors are
 * mapped to HTTP 400, while analysis and persistence work is delegated to
 * {@link ContentUploadService}.
 * </p>
 *
 * @author Karabo Motsileng
 * @version 1.0
 * @since 2026-05-18
 */
@RestController
@RequestMapping("/api/v1/content")
@CrossOrigin(origins = {"http://localhost:5173", "http://localhost:3000"})
public class ContentUploadController {

    private final ContentUploadService contentUploadService;

    public ContentUploadController(ContentUploadService contentUploadService) {
        this.contentUploadService = contentUploadService;
    }

    /**
     * Uploads one content file and optionally links it to a creator for profile updating.
     *
     * @param file image or video file to store and analyse
     * @param creatorId optional existing creator identifier
     * @param creatorCsv optional creator CSV used when no existing creator is selected
     * @return upload and analysis result for the UI
     */
    @PostMapping("/upload")
    public ContentUploadResponseDTO uploadContent(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "creatorId", required = false) UUID creatorId,
            @RequestParam(value = "creatorCsv", required = false) MultipartFile creatorCsv
    ) {
        if (file.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No file received");
        }
        try {
            return contentUploadService.uploadAndAnalyse(file, creatorId, creatorCsv);
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        }
    }
}
