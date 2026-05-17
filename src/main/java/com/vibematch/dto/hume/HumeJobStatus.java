package com.vibematch.dto.hume;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Represents the status of a Hume batch job, including its current state, any messages, and timestamps.
 * This DTO is used to parse the response from Hume's API when checking the status of a batch job.
 * The 'state' field indicates whether the job is still processing, has completed successfully, or has failed.
 * The 'message' field can contain additional information about the job's status, especially in case of errors.
 * The 'endedTimestampMs' field provides the time when the job finished, which can be useful for logging and debugging.
 * @author Karabo Motsileng
 * @version 1.0
 * @since 2026-05-15
 */
@Getter
@Setter
@NoArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class HumeJobStatus {
    @JsonProperty("job_id")
    private String jobId;
    private State state;
    private String message;

    @Getter
    @Setter
    @NoArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class State {
        private String status;
        @JsonProperty("ended_timestamp_ms")
        private Long endedTimestampMs;
    }
}