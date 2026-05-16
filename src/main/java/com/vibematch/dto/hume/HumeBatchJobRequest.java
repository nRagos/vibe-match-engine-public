package com.vibematch.dto.hume;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.Getter;

import java.util.List;

@Getter
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class HumeBatchJobRequest {
    private List<String> urls;
    private HumeModelsConfig models;

    @JsonProperty("callback_url")
    private String callbackUrl;

    @Builder.Default
    private boolean notify = false;
}