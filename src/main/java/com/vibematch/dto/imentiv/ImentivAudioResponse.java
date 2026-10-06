package com.vibematch.dto.imentiv;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * Top-level response returned by Imentiv's {@code POST /v2/audios} submit call and
 * {@code GET /v1/audios/{audioId}} poll call.
 * <p>
 * Unlike the original provisional shape, Imentiv does not nest the analysis result
 * under a separate {@code result} object: {@code average_audio_emotions},
 * {@code segment_audio_emotions}, and {@code audio_duration} all sit directly on this
 * top-level response, alongside {@code id} and {@code status}.
 * </p>
 *
 * @param audioId Imentiv-assigned audio analysis identifier ({@code id} in the API response)
 * @param status analysis lifecycle state, e.g. {@code "queue"}, {@code "processing"}, {@code "completed"}, {@code "failed"}
 * @param averageAudioEmotions emotion scores averaged across the whole audio, present once {@code status} is {@code "completed"}
 * @param segmentAudioEmotions per-segment emotion scores in chronological order, present once {@code status} is {@code "completed"}
 * @param audioDuration total audio duration in seconds
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ImentivAudioResponse(
        @JsonProperty("id") String audioId,
        String status,
        @JsonProperty("average_audio_emotions") ImentivAudioEmotions averageAudioEmotions,
        @JsonProperty("segment_audio_emotions") List<ImentivAudioSegment> segmentAudioEmotions,
        @JsonProperty("audio_duration") Double audioDuration
) {
}
