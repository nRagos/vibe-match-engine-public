package com.vibematch.dto.hume;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Represents the response received when submitting a batch job to Hume's API.
 * This DTO contains the unique identifier for the submitted job, which can be used to track its status and retrieve results once processing is complete.
 * The 'jobId' field is essential for subsequent API calls to check the job's progress or to fetch the final predictions.
 * 
 * @author Karabo Motsileng
 * @version 1.0
 * @since 2026-05-15
 */
@Getter
@Setter
@NoArgsConstructor
public class HumeBatchJobResponse {
    @JsonProperty("job_id")
    private String jobId;
}