package com.vibematch.dto.imentiv;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * One time-bounded, per-speaker segment of an Imentiv audio analysis, used for
 * timeline/arc data.
 *
 * @param startMillis segment start offset in milliseconds from the start of the audio
 * @param endMillis segment end offset in milliseconds from the start of the audio
 * @param speakerId identifier of the speaker this segment belongs to, from the response's {@code speakers} list
 * @param dominantEmotion strongest emotion for this segment, as a label/score pair
 * @param emotions per-segment emotion scores
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ImentivAudioSegment(
        @JsonProperty("start_millis") Double startMillis,
        @JsonProperty("end_millis") Double endMillis,
        @JsonProperty("speaker_id") int speakerId,
        @JsonProperty("dominant_emotion") ImentivDominantEmotion dominantEmotion,
        ImentivAudioEmotions emotions
) {
}
