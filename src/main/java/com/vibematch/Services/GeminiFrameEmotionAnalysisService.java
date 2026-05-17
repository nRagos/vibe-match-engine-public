package com.vibematch.Services ;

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

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.vibematch.Services.dto.FrameEmotionScore;
import com.vibematch.Services.dto.GeminiEmotionBatchResponse;
import com.vibematch.Services.dto.GeminiGenerateContentResponse;
import com.vibematch.Services.dto.PlutchikScores;
import com.vibematch.Services.dto.VideoEmotionAnalysisResult;
import com.vibematch.Services.exception.EmotionAnalysisException;
import com.vibematch.Services.parser.GeminiGenerateContentResponseParser;
import com.vibematch.Services.support.EmotionScoreNormalizer;

@Service
public class GeminiFrameEmotionAnalysisService {

    private static final String PROMPT_VERSION = "plutchik-frame-v1";
    private static final String GEMINI_API_KEY_HEADER = "x-goog-api-key";

    private final RestClient restClient;
    private final ObjectMapper objectMapper;
    private final String apiKey;
    private final String model;
    private final int maxFramesPerRequest;

    private static final Map<String, Object> RESPONSE_SCHEMA = Map.of(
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
                    "dominantEmotion", Map.of(
                            "type", "string",
                            "enum", List.of(
                                    "joy", "trust", "fear", "surprise",
                                    "sadness", "disgust", "anger", "anticipation"
                            )
                    ),
                    "confidence", Map.of("type", "number", "minimum", 0, "maximum", 1),
                    "evidence", Map.of("type", "array", "items", Map.of("type", "string")),
                    "qualityFlags", Map.of("type", "array", "items", Map.of("type", "string"))
                ),
                "required", List.of(
                        "frameId", "frameIndex", "timestampMs", "scores",
                        "dominantEmotion", "confidence", "evidence", "qualityFlags"
                )
            )
        ),
        "aggregateScores", plutchikScoreSchema(),
        "warnings", Map.of("type", "array", "items", Map.of("type", "string"))
    ),
    "required", List.of("frames", "aggregateScores", "warnings")
);

private static Map<String, Object> plutchikScoreSchema() {
    Map<String, Object> score = Map.of(
            "type", "number",
            "minimum", 0,
            "maximum", 1
    );

    return Map.of(
            "type", "object",
            "properties", Map.of(
                    "joy", score,
                    "trust", score,
                    "fear", score,
                    "surprise", score,
                    "sadness", score,
                    "disgust", score,
                    "anger", score,
                    "anticipation", score
            ),
            "required", List.of(
                    "joy", "trust", "fear", "surprise",
                    "sadness", "disgust", "anger", "anticipation"
            )
    );
}

    public GeminiFrameEmotionAnalysisService(
            ObjectMapper objectMapper,
            @Value("${gemini.api-key:}") String apiKey,
            @Value("${gemini.model:gemini-2.5-flash}") String model,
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

    public VideoEmotionAnalysisResult analyseFrameFolder(
            UUID contentId,
            Path folderPath,
            int originalFrameStep,
            double fps
    ) {
        return analyseFrameFolder(contentId, folderPath, originalFrameStep, fps, Integer.MAX_VALUE);
    }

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
                        PROMPT_VERSION,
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
                    PROMPT_VERSION,
                    allFrameScores,
                    aggregate,
                    warnings
            );

        } catch (Exception ex) {
            throw new EmotionAnalysisException("Failed to analyse frame folder: " + folderPath, ex);
        }
    }

    private List<FrameInput> loadFrameInputs(Path folderPath, int originalFrameStep, double fps)
            throws IOException {
        return loadFrameInputs(folderPath, originalFrameStep, fps, Integer.MAX_VALUE);
    }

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

    private GeminiEmotionBatchResponse callGemini(List<FrameInput> frames) throws IOException {
        List<Map<String, Object>> parts = new ArrayList<>();

        parts.add(Map.of("text", buildPrompt(frames)));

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

        Map<String, Object> requestBody = Map.of(
                "contents", List.of(Map.of("parts", parts)),
                "generationConfig", Map.of(
                        "temperature", 0.1,
                        "responseMimeType", "application/json",
                        "responseSchema", RESPONSE_SCHEMA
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

        String jsonText = GeminiGenerateContentResponseParser.extractText(geminiResponse);

        return objectMapper.readValue(jsonText, GeminiEmotionBatchResponse.class);
    }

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

    private String buildPrompt(List<FrameInput> frames) {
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
                        frame.scores().clamp(),
                        frame.dominantEmotion(),
                        EmotionScoreNormalizer.clamp01(frame.confidence()),
                        frame.evidence() == null ? List.of() : frame.evidence(),
                        frame.qualityFlags() == null ? List.of() : frame.qualityFlags()
                ))
                .toList();
    }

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

    private boolean isSupportedImage(Path path) {
        String filename = path.getFileName().toString().toLowerCase();

        return filename.endsWith(".jpg")
                || filename.endsWith(".jpeg")
                || filename.endsWith(".png")
                || filename.endsWith(".webp");
    }

    private String detectMimeType(Path path) {
        String filename = path.getFileName().toString().toLowerCase();

        if (filename.endsWith(".png")) return "image/png";
        if (filename.endsWith(".webp")) return "image/webp";
        return "image/jpeg";
    }

    private <T> List<List<T>> partition(List<T> list, int size) {
        List<List<T>> batches = new ArrayList<>();

        for (int i = 0; i < list.size(); i += size) {
            batches.add(list.subList(i, Math.min(i + size, list.size())));
        }

        return batches;
    }

    private record FrameInput(
            String frameId,
            int frameIndex,
            long timestampMs,
            Path path,
            String mimeType
    ) {}
}
