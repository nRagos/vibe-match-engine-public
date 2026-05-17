package com.vibematch.Services;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.vibematch.Services.dto.VideoEmotionAnalysisResult;

@Component
@ConditionalOnProperty(
        prefix = "vibematch.gemini-frame-test",
        name = "enabled",
        havingValue = "true"
)
public class GeminiFrameEmotionAnalysisTestRunner implements ApplicationRunner {

    private final GeminiFrameEmotionAnalysisService analysisService;
    private final ObjectMapper objectMapper;
    private final ConfigurableApplicationContext applicationContext;
    private final Path framesFolder;
    private final Path outputFile;
    private final int originalFrameStep;
    private final double fps;
    private final int maxFrames;
    private final String contentId;
    private final boolean exitOnComplete;

    public GeminiFrameEmotionAnalysisTestRunner(
            GeminiFrameEmotionAnalysisService analysisService,
            ObjectMapper objectMapper,
            ConfigurableApplicationContext applicationContext,
            @Value("${vibematch.gemini-frame-test.frames-folder:sampleData/frames/video001}") Path framesFolder,
            @Value("${vibematch.gemini-frame-test.output-file:sampleData/analysis/video001-emotions.json}") Path outputFile,
            @Value("${vibematch.gemini-frame-test.original-frame-step:10}") int originalFrameStep,
            @Value("${vibematch.gemini-frame-test.fps:30}") double fps,
            @Value("${vibematch.gemini-frame-test.max-frames:8}") int maxFrames,
            @Value("${vibematch.gemini-frame-test.content-id:}") String contentId,
            @Value("${vibematch.gemini-frame-test.exit-on-complete:true}") boolean exitOnComplete
    ) {
        this.analysisService = analysisService;
        this.objectMapper = objectMapper;
        this.applicationContext = applicationContext;
        this.framesFolder = framesFolder;
        this.outputFile = outputFile;
        this.originalFrameStep = originalFrameStep;
        this.fps = fps;
        this.maxFrames = maxFrames;
        this.contentId = contentId;
        this.exitOnComplete = exitOnComplete;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        try {
            if (!Files.isDirectory(framesFolder)) {
                throw new IllegalArgumentException("Frame folder does not exist: " + framesFolder.toAbsolutePath());
            }

            UUID resolvedContentId = resolveContentId(contentId);

            System.out.println("Analysing frames from: " + framesFolder.toAbsolutePath());
            System.out.println("Saving Gemini frame emotion analysis to: " + outputFile.toAbsolutePath());

            VideoEmotionAnalysisResult result = analysisService.analyseFrameFolder(
                    resolvedContentId,
                    framesFolder,
                    originalFrameStep,
                    fps,
                    maxFrames
            );

            String resultJson = objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(result);
            writeResult(resultJson);

            System.out.println(resultJson);
            System.out.println("Saved Gemini frame emotion analysis to: " + outputFile.toAbsolutePath());

            exitIfConfigured(0);
        } catch (Exception ex) {
            Throwable rootCause = rootCause(ex);
            String errorJson = objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(Map.of(
                    "status", "error",
                    "message", ex.getMessage(),
                    "exception", ex.getClass().getName(),
                    "rootCauseMessage", rootCause.getMessage() == null ? "" : rootCause.getMessage(),
                    "rootCauseException", rootCause.getClass().getName(),
                    "framesFolder", framesFolder.toAbsolutePath().toString(),
                    "outputFile", outputFile.toAbsolutePath().toString()
            ));

            writeResult(errorJson);

            System.err.println(errorJson);
            System.err.println("Saved Gemini frame emotion analysis error to: " + outputFile.toAbsolutePath());

            exitIfConfigured(1);
            throw ex;
        }
    }

    private UUID resolveContentId(String configuredContentId) {
        if (configuredContentId == null || configuredContentId.isBlank()) {
            return UUID.randomUUID();
        }

        return UUID.fromString(configuredContentId.trim());
    }

    private void writeResult(String resultJson) throws Exception {
        Path parent = outputFile.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }

        Files.writeString(outputFile.toAbsolutePath(), resultJson);
    }

    private void exitIfConfigured(int exitCode) {
        if (exitOnComplete) {
            SpringApplication.exit(applicationContext, () -> exitCode);
            System.exit(exitCode);
        }
    }

    private Throwable rootCause(Throwable throwable) {
        Throwable current = throwable;
        while (current.getCause() != null) {
            current = current.getCause();
        }

        return current;
    }
}
