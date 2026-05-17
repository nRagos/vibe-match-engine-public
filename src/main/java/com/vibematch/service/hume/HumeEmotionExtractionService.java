package com.vibematch.service.hume;

import com.vibematch.config.HumeApiProperties;
import com.vibematch.dto.hume.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

import java.nio.file.Path;
import java.util.List;
import java.util.Objects;

/**
 * Service class responsible for interacting with Hume's API to extract emotions from video files.
 * This class provides methods to submit a video file for processing, poll for job completion, and retrieve the resulting predictions.
 * It uses Spring's RestClient to make HTTP requests to Hume's API and handles the necessary data transformations.
 * The service is designed to be used within the VibeMatch application to analyse user-uploaded videos and extract emotional insights.
 *
 * @author Karabo Motsileng
 * @version 1.0
 * @since 2026-05-16
 */
@Service
public class HumeEmotionExtractionService {

    private static final Logger log = LoggerFactory.getLogger(HumeEmotionExtractionService.class);

    private final RestClient humeClient;
    private final HumeApiProperties properties;

    public HumeEmotionExtractionService(HumeApiProperties properties) {
        this.properties = properties;
        this.humeClient = RestClient.builder()
                .baseUrl(java.util.Objects.requireNonNull(properties.getBaseUrl(), "Hume base URL must not be null"))
                .defaultHeader("X-Hume-Api-Key", properties.getApiKey())
                .build();
    }

    // ── Submit a local file directly (no S3 needed for dev) ──────────────

    public String submitLocalFile(Path videoPath) {
        Objects.requireNonNull(videoPath, "videoPath must not be null");
        log.info("Submitting local file to Hume: {}", videoPath.getFileName());

        java.io.File videoFile = Objects.requireNonNull(videoPath.toFile(), "video file must not be null");
        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
        body.add("file", new FileSystemResource(videoFile));
        body.add("json", "{\"models\":{\"face\":{},\"prosody\":{},\"language\":{}}}");

        HumeBatchJobResponse response = humeClient.post()
                .uri("/v0/batch/jobs")
                .contentType(Objects.requireNonNull(MediaType.MULTIPART_FORM_DATA, "MediaType.MULTIPART_FORM_DATA must not be null"))
                .body(body)
                .retrieve()
                .body(HumeBatchJobResponse.class);

        if (response == null || response.getJobId() == null) {
            throw new HumeApiException("Hume returned a null job ID");
        }

        log.info("Hume job submitted: {}", response.getJobId());
        return response.getJobId();
    }

    // ── Poll until the job finishes ───────────────────────────────────────

    public HumeJobStatus waitForCompletion(String jobId) {
        long deadline = System.currentTimeMillis() + (properties.getJobTimeoutSeconds() * 1000L);
        long pollMs = properties.getInitialPollIntervalMs();

        while (System.currentTimeMillis() < deadline) {
            HumeJobStatus status = humeClient.get()
                    .uri("/v0/batch/jobs/{id}", jobId)
                    .retrieve()
                    .body(HumeJobStatus.class);

            String stateStr = (status != null && status.getState() != null) ? status.getState().getStatus() : "null";
            log.info("Job {} state: {}", jobId, stateStr);

            if (status != null && status.getState() != null && (
                    "COMPLETED".equalsIgnoreCase(stateStr) ||
                    "FAILED".equalsIgnoreCase(stateStr))) {
                return status;
            }

            try { Thread.sleep(pollMs); }
            catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new HumeApiException("Polling interrupted", e);
            }

            pollMs = Math.min(pollMs * 2, 30_000);
        }

        throw new HumeApiException("Job " + jobId + " timed out");
    }

    // ── Fetch the predictions ─────────────────────────────────────────────

    public List<HumePredictionResult> getJobPredictions(String jobId) {
        HumePredictionResult[] results = humeClient.get()
                .uri("/v0/batch/jobs/{id}/predictions", jobId)
                .retrieve()
                .body(HumePredictionResult[].class);

        if (results == null) throw new HumeApiException("Null predictions for job " + jobId);
        return List.of(results);
    }

    // ── Full pipeline: submit local file → wait → return predictions ──────

    public List<HumePredictionResult> extractEmotionsFromFile(Path videoPath) {
        String jobId = submitLocalFile(videoPath);
        HumeJobStatus status = waitForCompletion(jobId);

        if (status.getState() == null || !"COMPLETED".equalsIgnoreCase(status.getState().getStatus())) {
            throw new HumeApiException("Job failed: " + status.getMessage());
        }

        return getJobPredictions(jobId);
    }
}
