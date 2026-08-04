package com.vibematch.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.vibematch.dto.gemini.FrameEmotionScore;
import com.vibematch.dto.gemini.PlutchikScores;
import com.vibematch.dto.gemini.VideoEmotionAnalysisResult;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * Manual test-scope runner for sending a folder of sampled frames to Gemini.
 * <p>
 * This class intentionally is not a JUnit test, so normal test runs do not call
 * Gemini or require a live API key.
 * </p>
 */
public final class GeminiFrameFmotionalAnalysisTestRunner {

    private static final String DEFAULT_MODEL = "gemini-3.5-flash";
    private static final int DEFAULT_ORIGINAL_FRAME_STEP = 1;
    private static final double DEFAULT_FPS = 30.0;
    private static final int DEFAULT_MAX_FRAMES = 8;
    private static final int DEFAULT_MAX_FRAMES_PER_REQUEST = 8;

    private GeminiFrameFmotionalAnalysisTestRunner() {
    }

    public static void main(String[] args) throws IOException {
        if (args.length == 0 || isHelpFlag(args[0])) {
            printUsage();
            return;
        }

        Path frameFolder = Path.of(args[0]).toAbsolutePath().normalize();
        if (!Files.isDirectory(frameFolder)) {
            throw new IllegalArgumentException("Frame folder does not exist: " + frameFolder);
        }

        String apiKey = firstText(
                System.getProperty("gemini.api-key"),
                System.getenv("GEMINI_API_KEY"),
                dotenvValue("GEMINI_API_KEY")
        ).orElseThrow(() -> new IllegalStateException(
                "Set GEMINI_API_KEY, add it to .env, or pass -Dgemini.api-key=..."));

        String model = firstText(
                System.getProperty("gemini.model"),
                System.getenv("GEMINI_MODEL")
        ).orElse(DEFAULT_MODEL);

        int originalFrameStep = optionalIntArg(args, 1, DEFAULT_ORIGINAL_FRAME_STEP);
        double fps = optionalDoubleArg(args, 2, DEFAULT_FPS);
        int maxFrames = optionalIntArg(args, 3, DEFAULT_MAX_FRAMES);
        validatePositive("originalFrameStep", originalFrameStep);
        validatePositive("fps", fps);
        validateNonNegative("maxFrames", maxFrames);
        int maxFramesPerRequest = intSetting(
                "gemini.max-frames-per-request",
                "GEMINI_MAX_FRAMES_PER_REQUEST",
                DEFAULT_MAX_FRAMES_PER_REQUEST
        );

        List<Path> frameFiles = supportedFrameFiles(frameFolder, maxFrames);
        System.out.printf("Analysing %d frame(s) from %s%n", frameFiles.size(), frameFolder);
        frameFiles.forEach(path -> System.out.println("  " + path.getFileName()));

        GeminiFrameEmotionAnalysisService service = new GeminiFrameEmotionAnalysisService(
                new ObjectMapper(),
                apiKey,
                model,
                maxFramesPerRequest
        );

        VideoEmotionAnalysisResult result = service.analyseFrameFolder(
                UUID.randomUUID(),
                frameFolder,
                originalFrameStep,
                fps,
                maxFrames
        );

        printResult(result);
    }

    private static void printUsage() {
        System.out.println("""
                Usage:
                  Run GeminiFrameFmotionalAnalysisTestRunner <frame-folder> [originalFrameStep] [fps] [maxFrames]

                Required:
                  GEMINI_API_KEY in the environment, in .env, or as -Dgemini.api-key=...

                Optional:
                  -Dgemini.model=gemini-3.5-flash
                  -Dgemini.max-frames-per-request=8

                Example:
                  mvnw.cmd -DskipTests test-compile exec:java -Dexec.classpathScope=test \\
                    -Dexec.mainClass=com.vibematch.service.GeminiFrameFmotionalAnalysisTestRunner \\
                    -Dexec.args="uploads/frames/sample 5 30 8"
                """);
    }

    private static void printResult(VideoEmotionAnalysisResult result) {
        System.out.println();
        System.out.println("=== GEMINI FRAME EMOTION ANALYSIS ===");
        System.out.println("Content ID: " + result.contentId());
        System.out.println("Model: " + result.model());
        System.out.println("Prompt version: " + result.promptVersion());
        System.out.println("Frames analysed: " + result.frames().size());

        System.out.println();
        System.out.println("Aggregate scores:");
        printScores(result.aggregateScores());

        System.out.println();
        System.out.println("Frame scores:");
        for (FrameEmotionScore frame : result.frames()) {
            System.out.printf(
                    "- %s index=%d timestampMs=%d dominant=%s confidence=%.3f%n",
                    frame.frameId(),
                    frame.frameIndex(),
                    frame.timestampMs(),
                    frame.dominantEmotion(),
                    frame.confidence()
            );
            printScores(frame.scores());
            if (!frame.evidence().isEmpty()) {
                System.out.println("  evidence: " + String.join("; ", frame.evidence()));
            }
            if (!frame.qualityFlags().isEmpty()) {
                System.out.println("  quality flags: " + String.join("; ", frame.qualityFlags()));
            }
        }

        if (!result.warnings().isEmpty()) {
            System.out.println();
            System.out.println("Warnings:");
            result.warnings().forEach(warning -> System.out.println("- " + warning));
        }
    }

    private static void printScores(PlutchikScores scores) {
        System.out.printf(
                "  joy=%.3f trust=%.3f fear=%.3f surprise=%.3f sadness=%.3f disgust=%.3f anger=%.3f anticipation=%.3f%n",
                scores.joy(),
                scores.trust(),
                scores.fear(),
                scores.surprise(),
                scores.sadness(),
                scores.disgust(),
                scores.anger(),
                scores.anticipation()
        );
    }

    private static List<Path> supportedFrameFiles(Path folder, int maxFrames) throws IOException {
        try (Stream<Path> paths = Files.list(folder)) {
            return paths
                    .filter(Files::isRegularFile)
                    .filter(GeminiFrameFmotionalAnalysisTestRunner::isSupportedFrame)
                    .sorted(Comparator.comparing(path -> path.getFileName().toString()))
                    .limit(Math.max(maxFrames, 0))
                    .toList();
        }
    }

    private static boolean isSupportedFrame(Path path) {
        String filename = path.getFileName().toString().toLowerCase(Locale.ROOT);

        return filename.endsWith(".jpg")
                || filename.endsWith(".jpeg")
                || filename.endsWith(".png")
                || filename.endsWith(".webp");
    }

    private static boolean isHelpFlag(String arg) {
        return "-h".equals(arg) || "--help".equals(arg);
    }

    private static int optionalIntArg(String[] args, int index, int defaultValue) {
        if (args.length <= index || args[index].isBlank()) {
            return defaultValue;
        }
        return Integer.parseInt(args[index]);
    }

    private static double optionalDoubleArg(String[] args, int index, double defaultValue) {
        if (args.length <= index || args[index].isBlank()) {
            return defaultValue;
        }
        return Double.parseDouble(args[index]);
    }

    private static int intSetting(String propertyName, String environmentVariableName, int defaultValue) {
        return firstText(System.getProperty(propertyName), System.getenv(environmentVariableName))
                .map(Integer::parseInt)
                .orElse(defaultValue);
    }

    private static void validatePositive(String name, int value) {
        if (value <= 0) {
            throw new IllegalArgumentException(name + " must be greater than zero.");
        }
    }

    private static void validatePositive(String name, double value) {
        if (value <= 0.0) {
            throw new IllegalArgumentException(name + " must be greater than zero.");
        }
    }

    private static void validateNonNegative(String name, int value) {
        if (value < 0) {
            throw new IllegalArgumentException(name + " must not be negative.");
        }
    }

    private static Optional<String> firstText(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return Optional.of(value.trim());
            }
        }
        return Optional.empty();
    }

    private static String dotenvValue(String key) throws IOException {
        Path dotenv = Path.of(".env");
        if (!Files.isRegularFile(dotenv)) {
            return null;
        }

        try (Stream<String> lines = Files.lines(dotenv)) {
            return lines
                    .map(String::trim)
                    .filter(line -> !line.isEmpty() && !line.startsWith("#"))
                    .filter(line -> line.startsWith(key + "="))
                    .map(line -> stripWrappingQuotes(line.substring(key.length() + 1).trim()))
                    .findFirst()
                    .orElse(null);
        }
    }

    private static String stripWrappingQuotes(String value) {
        if (value.length() >= 2
                && ((value.startsWith("\"") && value.endsWith("\""))
                || (value.startsWith("'") && value.endsWith("'")))) {
            return value.substring(1, value.length() - 1);
        }
        return value;
    }
}
