package com.vibematch.service;

import com.vibematch.dto.ContentEmotionOutput;
import com.vibematch.dto.ContentUploadResponseDTO;
import com.vibematch.dto.gemini.ImageEmotionAnalysisResult;
import com.vibematch.model.Creator;
import com.vibematch.model.enums.ContentSignalType;
import com.vibematch.repository.CreatorRepository;
import com.vibematch.service.hume.EmotionProcessingService;
import com.vibematch.service.hume.HumeEmotionExtractionService;
import com.vibematch.service.mapper.GeminiEmotionAnalysisMapper;
import com.vibematch.service.mapper.HumeEmotionAnalysisMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Application service for storing uploaded content and feeding it into emotion analysis.
 * <p>
 * The upload endpoint supports two flows:
 * </p>
 * <ul>
 *   <li>Attach the upload to an existing creator by {@code creatorId}.</li>
 *   <li>Create or update a creator from an accompanying CSV before analysis.</li>
 * </ul>
 * <p>
 * Image uploads are analysed with Gemini and video uploads are analysed with Hume.
 * The resulting Plutchik emotion scores are folded into the creator's aggregate
 * {@link com.vibematch.model.EmotionalProfile}.
 * </p>
 *
 * @author Karabo Motsileng
 * @version 1.0
 * @since 2026-05-18
 */
@Service
public class ContentUploadService {

    private final Path uploadDirectory;
    private final CreatorRepository creatorRepository;
    private final GeminiFrameEmotionAnalysisService geminiAnalysisService;
    private final HumeEmotionExtractionService humeEmotionExtractionService;
    private final EmotionProcessingService emotionProcessingService;
    private final EmotionalProfileHandler emotionalProfileHandler;
    private final GeminiEmotionAnalysisMapper geminiEmotionAnalysisMapper;
    private final HumeEmotionAnalysisMapper humeEmotionAnalysisMapper;
    private final CreatorCsvImportService creatorCsvImportService;

    public ContentUploadService(
            @Value("${content.upload-dir:uploads/content}") String uploadDirectory,
            CreatorRepository creatorRepository,
            GeminiFrameEmotionAnalysisService geminiAnalysisService,
            HumeEmotionExtractionService humeEmotionExtractionService,
            EmotionProcessingService emotionProcessingService,
            EmotionalProfileHandler emotionalProfileHandler,
            GeminiEmotionAnalysisMapper geminiEmotionAnalysisMapper,
            HumeEmotionAnalysisMapper humeEmotionAnalysisMapper,
            CreatorCsvImportService creatorCsvImportService
    ) {
        this.uploadDirectory = Path.of(uploadDirectory);
        this.creatorRepository = creatorRepository;
        this.geminiAnalysisService = geminiAnalysisService;
        this.humeEmotionExtractionService = humeEmotionExtractionService;
        this.emotionProcessingService = emotionProcessingService;
        this.emotionalProfileHandler = emotionalProfileHandler;
        this.geminiEmotionAnalysisMapper = geminiEmotionAnalysisMapper;
        this.humeEmotionAnalysisMapper = humeEmotionAnalysisMapper;
        this.creatorCsvImportService = creatorCsvImportService;
    }

    @Transactional
    public ContentUploadResponseDTO uploadAndAnalyse(MultipartFile file, UUID creatorId) {
        return uploadAndAnalyse(file, creatorId, null);
    }

    /**
     * Stores an uploaded file, analyses supported media types, and updates the creator profile.
     *
     * @param file uploaded image or video content
     * @param creatorId optional existing creator identifier
     * @param creatorCsv optional one-row creator CSV used to create or update a creator
     * @return upload status and analysis summary for the frontend
     */
    @Transactional
    public ContentUploadResponseDTO uploadAndAnalyse(MultipartFile file, UUID creatorId, MultipartFile creatorCsv) {
        Objects.requireNonNull(file, "file must not be null");
        UUID contentId = UUID.randomUUID();
        Path savedFile = saveFile(file, contentId);
        String mediaType = detectMediaType(file, savedFile);

        Creator creator = resolveCreator(creatorId, creatorCsv);
        if (creator == null) {
            return response(contentId, null, null, file.getOriginalFilename(), mediaType, "NONE", false,
                    "File uploaded. Provide creatorId or a creator CSV to update a creator emotional profile.");
        }

        if (mediaType.startsWith("image/")) {
            ImageEmotionAnalysisResult result = geminiAnalysisService.analyseImage(contentId, savedFile);
            emotionalProfileHandler.handleGeminiImageAnalysis(creator, result, Instant.now());
            creatorRepository.save(creator);
            return response(contentId, creator.getId(), creator.getName(), file.getOriginalFilename(), mediaType, "GEMINI", true,
                    "Image analysed and creator emotional profile updated.");
        }

        if (mediaType.startsWith("video/")) {
            var rawResults = humeEmotionExtractionService.extractEmotionsFromFile(savedFile);
            var humeScores = emotionProcessingService.buildEmotionProfile(rawResults);
            ContentEmotionOutput output = ContentEmotionOutput.defaultImportance(
                    contentId.toString(),
                    ContentSignalType.VISUAL_ANALYSIS,
                    Instant.now(),
                    humeEmotionAnalysisMapper.toPlutchikScores(humeScores));
            emotionalProfileHandler.handleCreatorContentUploadAnalysis(creator, List.of(output));
            creatorRepository.save(creator);
            return response(contentId, creator.getId(), creator.getName(), file.getOriginalFilename(), mediaType, "HUME", true,
                    "Video analysed and creator emotional profile updated.");
        }

        return response(contentId, creator.getId(), creator.getName(), file.getOriginalFilename(), mediaType, "NONE", false,
                "File uploaded. Only image and video files are analysed.");
    }

    /**
     * Resolves the creator to update, preferring an uploaded CSV over an existing ID.
     */
    private Creator resolveCreator(UUID creatorId, MultipartFile creatorCsv) {
        if (creatorCsv != null && !creatorCsv.isEmpty()) {
            return creatorCsvImportService.importCreator(creatorCsv);
        }

        if (creatorId == null) {
            return null;
        }

        return creatorRepository.findByIdWithFullGraph(creatorId)
                .orElseThrow(() -> new IllegalArgumentException("Creator not found: " + creatorId));
    }

    /**
     * Writes the uploaded file under a generated content identifier while preserving extension.
     */
    private Path saveFile(MultipartFile file, UUID contentId) {
        try {
            Files.createDirectories(uploadDirectory);
            String originalName = file.getOriginalFilename() == null ? "upload" : file.getOriginalFilename();
            String extension = "";
            int dotIndex = originalName.lastIndexOf('.');
            if (dotIndex >= 0) {
                extension = originalName.substring(dotIndex);
            }
            Path savedFile = uploadDirectory.resolve(contentId + extension).normalize();
            file.transferTo(savedFile);
            return savedFile;
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to store uploaded file", ex);
        }
    }

    /**
     * Determines the media type from the multipart metadata with a filesystem probe fallback.
     */
    private String detectMediaType(MultipartFile file, Path savedFile) {
        if (file.getContentType() != null && !file.getContentType().isBlank()) {
            return file.getContentType();
        }
        try {
            String probed = Files.probeContentType(savedFile);
            return probed == null ? "application/octet-stream" : probed;
        } catch (IOException ex) {
            return "application/octet-stream";
        }
    }

    /**
     * Builds the response DTO used by the upload screen.
     */
    private ContentUploadResponseDTO response(
            UUID contentId,
            UUID creatorId,
            String creatorName,
            String filename,
            String mediaType,
            String analysisProvider,
            boolean updated,
            String message
    ) {
        return ContentUploadResponseDTO.builder()
                .contentId(contentId)
                .creatorId(creatorId)
                .creatorName(creatorName)
                .filename(filename)
                .mediaType(mediaType)
                .analysisProvider(analysisProvider)
                .emotionalProfileUpdated(updated)
                .message(message)
                .build();
    }
}
