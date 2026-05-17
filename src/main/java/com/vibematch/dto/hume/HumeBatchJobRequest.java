package com.vibematch.dto.hume;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.Getter;

import java.util.List;

/**
 * Represents the request payload for submitting a batch job to the Hume API.
 * Contains a list of media URLs to analyze, the specific models to run, and an optional callback URL for results.
 * 
 * The 'models' field allows clients to specify which Hume models to apply to the input media. 
 * This can include models for facial expression analysis, prosody (voice tone) analysis, language sentiment analysis, etc.
 * If 'models' is not provided, Hume will default to running all available models on the input media.
 * 
 * For VibeMatch's core use case of analyzing user-uploaded videos, we typically focus on a subset of models that provide insights into emotional tone and engagement.
 * However, this design allows for flexibility in enabling additional models as needed for different features or experiments in the future.
 * 
 * @author Karabo Motsileng
 * @version 1.0
 * @since 2026-05-15
 */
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