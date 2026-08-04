package com.vibematch.service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Stream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.vibematch.dto.gemini.FrameEmotionScore;
import com.vibematch.dto.gemini.GeminiEmotionBatchResponse;
import com.vibematch.dto.gemini.GeminiGenerateContentResponse;
import com.vibematch.dto.gemini.GeminiImageEmotionResponse;
import com.vibematch.dto.gemini.ImageEmotionAnalysisResult;
import com.vibematch.dto.gemini.PlutchikScores;
import com.vibematch.dto.gemini.VideoEmotionAnalysisResult;
import com.vibematch.service.exception.EmotionAnalysisException;
import com.vibematch.service.parser.GeminiGenerateContentResponseParser;
import com.vibematch.service.support.EmotionScoreNormalizer;

/**
 * Client service for Gemini-based visual emotion analysis.
 * <p>
 * This service sends either sampled video frames or a single image to Gemini and
 * requests structured JSON containing Plutchik emotion scores. Returned scores are
 * clamped and normalised at the boundary so downstream profile-building code receives
 * predictable values.
 * </p>
 *
 * @author Gabriel Chetty
 * @version 1.0
 * @since 2026-05-18
 */
@Service
public class GeminiFrameEmotionAnalysisService {

    private static final Logger log = LoggerFactory.getLogger(GeminiFrameEmotionAnalysisService.class);

    private static final String FRAME_PROMPT_VERSION = "plutchik-frame-v1";
    private static final String IMAGE_PROMPT_VERSION = "plutchik-image-v1";
    private static final String GEMINI_API_KEY_HEADER = "x-goog-api-key";

    private final RestClient restClient;
    private final ObjectMapper objectMapper;
    private final String apiKey;
    private final String model;
    private final int maxFramesPerRequest;

    /**
     * Response schema passed to Gemini to force structured frame-level emotion output.
     */
    private static final Map<String, Object> FRAME_RESPONSE_SCHEMA = Map.of(
            "type", "object",
            "properties", Map.of(
                    "frames", Map.of(
                            "type", "array",
                            "items", Map.of(
                                    "type", "object",
                                    "properties", Map.of(
                                            "frameId", Map.of("type", "string"),
                                            "frameIndex", Map.of("type", "integer"),
                                            "timestampMs", Map.of("type", "integer"),
                                            "scores", plutchikScoreSchema(),
                                            "dominantEmotion", emotionEnumSchema(),
                                            "confidence", confidenceSchema(),
                                            "evidence", stringArraySchema(),
                                            "qualityFlags", stringArraySchema()
                                    ),
                                    "required", List.of(
                                            "frameId", "frameIndex", "timestampMs", "scores",
                                            "dominantEmotion", "confidence", "evidence", "qualityFlags"
                                    )
                            )
                    ),
                    "aggregateScores", plutchikScoreSchema(),
                    "warnings", stringArraySchema()
            ),
            "required", List.of("frames", "aggregateScores", "warnings")
    );

    /**
     * Response schema passed to Gemini for single-image emotion analysis.
     */
    private static final Map<String, Object> IMAGE_RESPONSE_SCHEMA = Map.of(
            "type", "object",
            "properties", Map.of(
                    "imageId", Map.of("type", "string"),
                    "scores", plutchikScoreSchema(),
                    "dominantEmotion", emotionEnumSchema(),
                    "confidence", confidenceSchema(),
                    "evidence", stringArraySchema(),
                    "qualityFlags", stringArraySchema(),
                    "warnings", stringArraySchema()
            ),
            "required", List.of(
                    "imageId", "scores", "dominantEmotion", "confidence",
                    "evidence", "qualityFlags", "warnings"
            )
    );

    private static Map<String, Object> plutchikScoreSchema() {
        Map<String, Object> score = Map.of(
                "type", "object",
                "properties", Map.of(
                        "joy", scoreValueSchema(),
                        "trust", scoreValueSchema(),
                        "fear", scoreValueSchema(),
                        "surprise", scoreValueSchema(),
                        "sadness", scoreValueSchema(),
                        "disgust", scoreValueSchema(),
                        "anger", scoreValueSchema(),
                        "anticipation", scoreValueSchema()
                ),
                "required", List.of(
                        "joy", "trust", "fear", "surprise",
                        "sadness", "disgust", "anger", "anticipation"
                )
        );

        return score;
    }

    private static Map<String, Object> scoreValueSchema() {
        return Map.of("type", "number", "minimum", 0, "maximum", 1);
    }

    private static Map<String, Object> confidenceSchema() {
        return Map.of("type", "number", "minimum", 0, "maximum", 1);
    }

    private static Map<String, Object> stringArraySchema() {
        return Map.of("type", "array", "items", Map.of("type", "string"));
    }

    private static Map<String, Object> emotionEnumSchema() {
        return Map.of(
                "type", "string",
                "enum", List.of(
                        "joy", "trust", "fear", "surprise",
                        "sadness", "disgust", "anger", "anticipation"
                )
        );
    }

    public GeminiFrameEmotionAnalysisService(
            ObjectMapper objectMapper,
            @Value("${gemini.api-key:}") String apiKey,
            @Value("${gemini.model:gemini-3.5-flash}") String model,
            @Value("${gemini.max-frames-per-request:8}") int maxFramesPerRequest
    ) {
        this.objectMapper = Objects.requireNonNull(objectMapper, "objectMapper must not be null");
        this.apiKey = requireText(apiKey, "gemini.api-key", "GEMINI_API_KEY");
        this.model = requireText(model, "gemini.model", null);
        if (maxFramesPerRequest < 1) {
            throw new IllegalArgumentException("gemini.max-frames-per-request must be greater than zero");
        }
        this.maxFramesPerRequest = maxFramesPerRequest;
        this.restClient = RestClient.builder()
                .baseUrl("https://generativelanguage.googleapis.com")
                .build();
    }

    /**
     * Analyses all supported frame images in a folder.
     *
     * @param contentId identifier for the uploaded content being analysed
     * @param folderPath directory containing sampled image frames
     * @param originalFrameStep frame interval used when sampling the original video
     * @param fps source video frames per second
     * @return frame-level and aggregate emotion scores
     */
    public VideoEmotionAnalysisResult analyseFrameFolder(
            UUID contentId,
            Path folderPath,
            int originalFrameStep,
            double fps
    ) {
        return analyseFrameFolder(contentId, folderPath, originalFrameStep, fps, Integer.MAX_VALUE);
    }

    /**
     * Analyses supported frame images in a folder, capped at {@code maxFrames}.
     */
    public VideoEmotionAnalysisResult analyseFrameFolder(
            UUID contentId,
            Path folderPath,
            int originalFrameStep,
            double fps,
            int maxFrames
    ) {
        try {
            List<FrameInput> frames = loadFrameInputs(folderPath, originalFrameStep, fps, maxFrames);

            if (frames.isEmpty()) {
                return new VideoEmotionAnalysisResult(
                        contentId,
                        model,
                        FRAME_PROMPT_VERSION,
                        List.of(),
                        new PlutchikScores(0, 0, 0, 0, 0, 0, 0, 0),
                        List.of("No supported image frames found in folder: " + folderPath)
                );
            }

            List<FrameEmotionScore> allFrameScores = new ArrayList<>();
            List<String> warnings = new ArrayList<>();

            for (List<FrameInput> batch : partition(frames, maxFramesPerRequest)) {
                GeminiEmotionBatchResponse batchResponse = callGemini(batch);
                allFrameScores.addAll(validateScores(batchResponse.frames()));
                warnings.addAll(batchResponse.warnings() == null ? List.of() : batchResponse.warnings());
            }

            PlutchikScores aggregate = aggregateScores(allFrameScores);

            return new VideoEmotionAnalysisResult(
                    contentId,
                    model,
                    FRAME_PROMPT_VERSION,
                    allFrameScores,
                    aggregate,
                    warnings
            );

        } catch (Exception ex) {
            log.error("Gemini call failed for frame folder {} (content {})", folderPath, contentId, ex);
            throw new EmotionAnalysisException("Failed to analyse frame folder: " + folderPath, ex);
        }
    }

    /**
     * Analyses a single supported image file and returns Plutchik emotion scores.
     *
     * @param contentId identifier for the uploaded content being analysed
     * @param imagePath path to a supported image file
     * @return image-level emotion scores and quality metadata
     */
    public ImageEmotionAnalysisResult analyseImage(UUID contentId, Path imagePath) {
        Objects.requireNonNull(contentId, "contentId must not be null");
        Objects.requireNonNull(imagePath, "imagePath must not be null");

        try {
            if (!Files.isRegularFile(imagePath)) {
                throw new IllegalArgumentException("Image path must point to a regular file: " + imagePath);
            }
            if (!isSupportedImage(imagePath)) {
                throw new IllegalArgumentException("Unsupported image type: " + imagePath);
            }

            GeminiImageEmotionResponse response = callGeminiForImage(imagePath);
            PlutchikScores scores = safeScores(response.scores()).clamp();

            return new ImageEmotionAnalysisResult(
                    contentId,
                    response.imageId() == null || response.imageId().isBlank()
                            ? imagePath.getFileName().toString()
                            : response.imageId(),
                    model,
                    IMAGE_PROMPT_VERSION,
                    scores,
                    response.dominantEmotion(),
                    EmotionScoreNormalizer.clamp01(response.confidence()),
                    response.evidence() == null ? List.of() : response.evidence(),
                    response.qualityFlags() == null ? List.of() : response.qualityFlags(),
                    response.warnings() == null ? List.of() : response.warnings()
            );
        } catch (Exception ex) {
            log.error("Gemini call failed for image {} (content {})", imagePath, contentId, ex);
            throw new EmotionAnalysisException("Failed to analyse image: " + imagePath, ex);
        }
    }

    /**
     * Loads frame files and reconstructs their approximate timestamps from sampling metadata.
     */
    private List<FrameInput> loadFrameInputs(Path folderPath, int originalFrameStep, double fps)
            throws IOException {
        return loadFrameInputs(folderPath, originalFrameStep, fps, Integer.MAX_VALUE);
    }

    /**
     * Loads up to {@code maxFrames} supported frame images from the folder.
     */
    private List<FrameInput> loadFrameInputs(Path folderPath, int originalFrameStep, double fps, int maxFrames)
            throws IOException {

        try (Stream<Path> paths = Files.list(folderPath)) {
            List<Path> imagePaths = paths
                    .filter(Files::isRegularFile)
                    .filter(this::isSupportedImage)
                    .sorted(Comparator.comparing(path -> path.getFileName().toString()))
                    .limit(Math.max(maxFrames, 0))
                    .toList();

            List<FrameInput> frames = new ArrayList<>();

            for (int i = 0; i < imagePaths.size(); i++) {
                Path imagePath = imagePaths.get(i);

                int inferredFrameIndex = i * originalFrameStep;
                long timestampMs = Math.round((inferredFrameIndex / fps) * 1000);

                frames.add(new FrameInput(
                        imagePath.getFileName().toString(),
                        inferredFrameIndex,
                        timestampMs,
                        imagePath,
                        detectMimeType(imagePath)
                ));
            }

            return frames;
        }
    }

    /**
     * Sends one batch of frame images to Gemini and deserialises the structured response.
     */
    private GeminiEmotionBatchResponse callGemini(List<FrameInput> frames) throws IOException {
        List<Map<String, Object>> parts = new ArrayList<>();

        parts.add(Map.of("text", buildFramePrompt(frames)));

        for (FrameInput frame : frames) {
            parts.add(Map.of(
                    "text",
                    "Analyse next image as frameId=%s, frameIndex=%d, timestampMs=%d"
                            .formatted(frame.frameId(), frame.frameIndex(), frame.timestampMs())
            ));

            parts.add(Map.of(
                    "inline_data",
                    Map.of(
                            "mime_type", frame.mimeType(),
                            "data", Base64.getEncoder().encodeToString(Files.readAllBytes(frame.path()))
                    )
            ));
        }

        String jsonText = generateJson(parts, FRAME_RESPONSE_SCHEMA);

        return objectMapper.readValue(jsonText, GeminiEmotionBatchResponse.class);
    }

    /**
     * Sends a single image to Gemini and deserialises the structured response.
     */
    private GeminiImageEmotionResponse callGeminiForImage(Path imagePath) throws IOException {
        List<Map<String, Object>> parts = List.of(
                Map.of("text", buildImagePrompt(imagePath)),
                Map.of(
                        "inline_data",
                        Map.of(
                                "mime_type", detectMimeType(imagePath),
                                "data", Base64.getEncoder().encodeToString(Files.readAllBytes(imagePath))
                        )
                )
        );

        String jsonText = generateJson(parts, IMAGE_RESPONSE_SCHEMA);
        return objectMapper.readValue(jsonText, GeminiImageEmotionResponse.class);
    }

    /**
     * Calls Gemini's generateContent endpoint and extracts the JSON text payload.
     */
    private String generateJson(List<Map<String, Object>> parts, Map<String, Object> responseSchema)
            throws IOException {
        Map<String, Object> requestBody = Map.of(
                "contents", List.of(Map.of("parts", parts)),
                "generationConfig", Map.of(
                        "temperature", 0.1,
                        "responseMimeType", "application/json",
                        "responseSchema", responseSchema
                )
        );

        String rawResponse = restClient.post()
                .uri("/v1beta/models/{model}:generateContent", model)
                .header(GEMINI_API_KEY_HEADER, apiKey)
                .body(requestBody)
                .retrieve()
                .body(String.class);

        GeminiGenerateContentResponse geminiResponse =
                objectMapper.readValue(rawResponse, GeminiGenerateContentResponse.class);

        return GeminiGenerateContentResponseParser.extractText(geminiResponse);
    }

    /**
     * Requires configuration text so API calls fail at startup rather than mid-analysis.
     */
    private static String requireText(String value, String propertyName, String environmentVariableName) {
        if (StringUtils.hasText(value)) {
            return value.trim();
        }

        String message = propertyName + " must be configured";
        if (StringUtils.hasText(environmentVariableName)) {
            message += " through " + environmentVariableName;
        }
        throw new IllegalStateException(message);
    }

    /**
     * Builds the prompt used for batch frame analysis.
     */
    private String buildFramePrompt(List<FrameInput> frames) {
        return """
        You are analysing sampled frames from a creator video for the VibeMatch system.

        Goal:
        For each frame, estimate the visible or communicated emotional tone using Plutchik's
        8 primary emotions.

        Important constraints:
        - Do not diagnose the creator's real psychological state.
        - Score only the observable emotional tone of the image and the likely audience-facing vibe.
        - Scores must be decimal numbers from 0.0 to 1.0.
        - Scores are independent intensities; they do not need to sum to 1.
        - If a frame is unclear, dark, blurred, contains no person, or gives weak emotional evidence,
          use low confidence and explain the uncertainty in qualityFlags.
        - Do not include emotions outside this list:
          joy, trust, fear, surprise, sadness, disgust, anger, anticipation.
        - Return JSON only. No markdown. No extra text.

        Frame metadata:
        %s
        """.formatted(buildFrameMetadataText(frames));
    }

    /**
     * Builds the prompt used for single-image analysis.
     */
    private String buildImagePrompt(Path imagePath) {
        return """
        You are analysing one creator content image for the VibeMatch system.

        Goal:
        Estimate the visible or communicated emotional tone of this single image using
        Plutchik's 8 primary emotions.

        Important constraints:
        - Do not diagnose the creator's real psychological state.
        - Score only the observable emotional tone of the image and the likely audience-facing vibe.
        - Scores must be decimal numbers from 0.0 to 1.0.
        - Scores are independent intensities; they do not need to sum to 1.
        - If the image is unclear, dark, blurred, contains no person, or gives weak emotional evidence,
          use low confidence and explain the uncertainty in qualityFlags.
        - Do not include emotions outside this list:
          joy, trust, fear, surprise, sadness, disgust, anger, anticipation.
        - Return JSON only. No markdown. No extra text.

        Image metadata:
        - imageId=%s
        """.formatted(imagePath.getFileName().toString());
    }

    /**
     * Formats frame IDs, indexes, and timestamps for inclusion in the prompt.
     */
    private String buildFrameMetadataText(List<FrameInput> frames) {
        StringBuilder builder = new StringBuilder();

        for (FrameInput frame : frames) {
            builder.append("- frameId=")
                    .append(frame.frameId())
                    .append(", frameIndex=")
                    .append(frame.frameIndex())
                    .append(", timestampMs=")
                    .append(frame.timestampMs())
                    .append("\n");
        }

        return builder.toString();
    }

    private List<FrameEmotionScore> validateScores(List<FrameEmotionScore> frames) {
        if (frames == null) return List.of();

        return frames.stream()
                .map(frame -> new FrameEmotionScore(
                        frame.frameId(),
                        frame.frameIndex(),
                        frame.timestampMs(),
                        safeScores(frame.scores()).clamp(),
                        frame.dominantEmotion(),
                        EmotionScoreNormalizer.clamp01(frame.confidence()),
                        frame.evidence() == null ? List.of() : frame.evidence(),
                        frame.qualityFlags() == null ? List.of() : frame.qualityFlags()
                ))
                .toList();
    }

    /**
     * Provides a zero-valued score object when Gemini omits scores.
     */
    private PlutchikScores safeScores(PlutchikScores scores) {
        return scores == null
                ? new PlutchikScores(0, 0, 0, 0, 0, 0, 0, 0)
                : scores;
    }

    /**
     * Produces a confidence-weighted average of frame emotion scores.
     */
    private PlutchikScores aggregateScores(List<FrameEmotionScore> frames) {
        if (frames.isEmpty()) {
            return new PlutchikScores(0, 0, 0, 0, 0, 0, 0, 0);
        }

        double totalWeight = frames.stream()
                .mapToDouble(FrameEmotionScore::confidence)
                .sum();

        if (totalWeight == 0) {
            totalWeight = frames.size();
        }

        double joy = 0, trust = 0, fear = 0, surprise = 0;
        double sadness = 0, disgust = 0, anger = 0, anticipation = 0;

        for (FrameEmotionScore frame : frames) {
            double weight = frame.confidence() == 0 ? 1.0 : frame.confidence();
            PlutchikScores s = frame.scores();

            joy += s.joy() * weight;
            trust += s.trust() * weight;
            fear += s.fear() * weight;
            surprise += s.surprise() * weight;
            sadness += s.sadness() * weight;
            disgust += s.disgust() * weight;
            anger += s.anger() * weight;
            anticipation += s.anticipation() * weight;
        }

        return new PlutchikScores(
                joy / totalWeight,
                trust / totalWeight,
                fear / totalWeight,
                surprise / totalWeight,
                sadness / totalWeight,
                disgust / totalWeight,
                anger / totalWeight,
                anticipation / totalWeight
        ).clamp();
    }

    /**
     * Restricts analysis to image formats accepted by the inline Gemini request.
     */
    private boolean isSupportedImage(Path path) {
        String filename = path.getFileName().toString().toLowerCase();

        return filename.endsWith(".jpg")
                || filename.endsWith(".jpeg")
                || filename.endsWith(".png")
                || filename.endsWith(".webp");
    }

    /**
     * Infers the MIME type from the image extension used in the upload/frame folder.
     */
    private String detectMimeType(Path path) {
        String filename = path.getFileName().toString().toLowerCase();

        if (filename.endsWith(".png")) return "image/png";
        if (filename.endsWith(".webp")) return "image/webp";
        return "image/jpeg";
    }

    /**
     * Splits a list into fixed-size batches for Gemini requests.
     */
    private <T> List<List<T>> partition(List<T> list, int size) {
        List<List<T>> batches = new ArrayList<>();

        for (int i = 0; i < list.size(); i += size) {
            batches.add(list.subList(i, Math.min(i + size, list.size())));
        }

        return batches;
    }

    /**
     * Internal representation of one sampled frame sent to Gemini.
     */
    private record FrameInput(
            String frameId,
            int frameIndex,
            long timestampMs,
            Path path,
            String mimeType
    ) {}
}
