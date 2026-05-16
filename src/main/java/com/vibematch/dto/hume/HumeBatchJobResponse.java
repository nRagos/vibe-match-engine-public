package com.vibematch.dto.hume;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class HumeBatchJobResponse {
    @JsonProperty("job_id")
    private String jobId;
}