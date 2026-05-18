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

@RestController
@RequestMapping("/api/v1/content")
@CrossOrigin(origins = {"http://localhost:5173", "http://localhost:3000"})
public class ContentUploadController {

    private final ContentUploadService contentUploadService;

    public ContentUploadController(ContentUploadService contentUploadService) {
        this.contentUploadService = contentUploadService;
    }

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
