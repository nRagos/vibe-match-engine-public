package com.vibematch.dto.hume;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;
import lombok.Getter;

/**
 * Configures which Hume expression models to run.
 *
 * Available models:
 *   - face:     48 emotion dimensions from facial movements (images & video)
 *   - prosody:  48 emotion dimensions from speech tone/rhythm/timbre (audio & video)
 *   - language: 53 emotion dimensions from text meaning/tone
 *   - burst:    48 dimensions from non-linguistic vocalisations (laughs, sighs)
 *   - ner:      Named Entity Recognition from text
 *   - facemesh: FACS 2.0 action units from facial landmarks
 *
 * If models is omitted entirely from the request, Hume runs ALL models.
 * For VibeMatch, we primarily need face + prosody + language.
 * Other models can be enabled as needed for specific use cases or experiments.
 * 
 * @author Karabo Motsileng
 * @version 1.0
 * @since 2026-05-15
 */
@Getter
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class HumeModelsConfig {

    private Object face;      // pass empty object {} to enable with defaults
    private Object prosody;
    private Object language;
    private Object burst;
    private Object ner;
    private Object facemesh;

    /**
     * Returns a config that enables face, prosody, and language models.
     * These three cover the multimodal analysis VibeMatch needs:
     *   - face    → creator's visible emotional expressions
     *   - prosody → vocal tone and delivery
     *   - language → sentiment/emotion in speech transcripts & captions
     */
    public static HumeModelsConfig allModels() {
        return HumeModelsConfig.builder()
                .face(new Object())       // empty object = use defaults
                .prosody(new Object())
                .language(new Object())
                .build();
    }

    /**
     * Face model only — useful for image-based analysis.
     */
    public static HumeModelsConfig faceOnly() {
        return HumeModelsConfig.builder()
                .face(new Object())
                .build();
    }

    /**
     * Prosody model only — useful for audio-only content.
     */
    public static HumeModelsConfig prosodyOnly() {
        return HumeModelsConfig.builder()
                .prosody(new Object())
                .build();
    }
}