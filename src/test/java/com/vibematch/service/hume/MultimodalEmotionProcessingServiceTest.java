package com.vibematch.service.hume;

import com.vibematch.dto.hume.HumePredictionResult;
import com.vibematch.dto.hume.HumePredictionResult.*;
import com.vibematch.dto.hume.MultimodalEmotionResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class MultimodalEmotionProcessingServiceTest {

    private MultimodalEmotionProcessingService service;

    @BeforeEach
    void setUp() {
        // No Spring context needed — just instantiate it directly
        service = new MultimodalEmotionProcessingService();
    }

    // ── Helper: builds a single EmotionScore ─────────────────────────────

    private EmotionScore score(String name, double value) {
        EmotionScore s = new EmotionScore();
        s.setName(name);
        s.setScore(value);
        return s;
    }

    // ── Helper: wraps frame-by-frame emotion lists into a single ModelResult ──

    @SafeVarargs
    private ModelResult buildModel(List<EmotionScore>... frames) {
        List<FramePrediction> framePredictions = new ArrayList<>();
        for (int i = 0; i < frames.length; i++) {
            FramePrediction fp = new FramePrediction();
            fp.setFrame(i);
            fp.setTime(i * 0.033);
            fp.setEmotions(frames[i]);
            framePredictions.add(fp);
        }

        GroupedPrediction group = new GroupedPrediction();
        group.setId("unknown");
        group.setPredictions(framePredictions);

        ModelResult model = new ModelResult();
        model.setGroupedPredictions(List.of(group));
        return model;
    }

    // ── Helper: wraps per-modality ModelResults into a full HumePredictionResult ──

    private HumePredictionResult buildResult(ModelResult face, ModelResult prosody, ModelResult language) {
        ModelOutputs models = new ModelOutputs();
        models.setFace(face);
        models.setProsody(prosody);
        models.setLanguage(language);

        FilePrediction file = new FilePrediction();
        file.setFile("test-video.mp4");
        file.setModels(models);

        Results results = new Results();
        results.setPredictions(List.of(file));

        HumePredictionResult result = new HumePredictionResult();
        result.setResults(results);

        return result;
    }

    // ─────────────────────────────────────────────────────────────────────
    //  TEST 1 — scores from face only
    //
    //  Scenario: only the face model produced scores.
    //  Expected: face map is populated, prosody and language are empty.
    // ─────────────────────────────────────────────────────────────────────
    @Test
    void faceOnlyScoresPopulateFaceMapOnly() {
        ModelResult face = buildModel(List.of(score("Joy", 0.8), score("Excitement", 0.6)));
        HumePredictionResult result = buildResult(face, null, null);

        MultimodalEmotionResult profile = service.buildMultimodalProfile(List.of(result));

        assertEquals(0.8, profile.getFace().get("Joy"), 0.0001);
        assertEquals(0.6, profile.getFace().get("Excitement"), 0.0001);

        assertTrue(profile.getProsody() == null || profile.getProsody().isEmpty(),
                "Prosody map should be null or empty when no prosody data is present");
        assertTrue(profile.getLanguage() == null || profile.getLanguage().isEmpty(),
                "Language map should be null or empty when no language data is present");
    }

    // ─────────────────────────────────────────────────────────────────────
    //  TEST 2 — all three modalities present, averaged independently
    //
    //  Face:     Joy = (0.8 + 0.4) / 2 = 0.6
    //  Prosody:  Calmness = (0.5 + 0.3) / 2 = 0.4
    //  Language: Sadness = 0.2
    // ─────────────────────────────────────────────────────────────────────
    @Test
    void allThreeModalitiesAreAveragedIndependently() {
        ModelResult face = buildModel(
                List.of(score("Joy", 0.8)),
                List.of(score("Joy", 0.4))
        );
        ModelResult prosody = buildModel(
                List.of(score("Calmness", 0.5)),
                List.of(score("Calmness", 0.3))
        );
        ModelResult language = buildModel(
                List.of(score("Sadness", 0.2))
        );

        HumePredictionResult result = buildResult(face, prosody, language);
        MultimodalEmotionResult profile = service.buildMultimodalProfile(List.of(result));

        assertEquals(0.6, profile.getFace().get("Joy"), 0.0001);
        assertEquals(0.4, profile.getProsody().get("Calmness"), 0.0001);
        assertEquals(0.2, profile.getLanguage().get("Sadness"), 0.0001);
    }

    // ─────────────────────────────────────────────────────────────────────
    //  TEST 3 — same emotion name across modalities is NOT merged
    //
    //  Face:    Joy = 0.8
    //  Prosody: Joy = 0.3
    //
    //  Each modality must retain its own score for "Joy".
    // ─────────────────────────────────────────────────────────────────────
    @Test
    void sameEmotionNameAcrossModalitiesIsKeptSeparate() {
        ModelResult face = buildModel(List.of(score("Joy", 0.8)));
        ModelResult prosody = buildModel(List.of(score("Joy", 0.3)));

        HumePredictionResult result = buildResult(face, prosody, null);
        MultimodalEmotionResult profile = service.buildMultimodalProfile(List.of(result));

        assertEquals(0.8, profile.getFace().get("Joy"), 0.0001, "Face Joy should remain 0.8");
        assertEquals(0.3, profile.getProsody().get("Joy"), 0.0001, "Prosody Joy should remain 0.3");
    }

    // ─────────────────────────────────────────────────────────────────────
    //  TEST 4 — null models are handled gracefully
    //
    //  Scenario: all three modalities are null (no models ran).
    //  The service should not throw and should return empty maps.
    // ─────────────────────────────────────────────────────────────────────
    @Test
    void handlesNullModelsGracefully() {
        HumePredictionResult result = buildResult(null, null, null);

        assertDoesNotThrow(() -> service.buildMultimodalProfile(List.of(result)));

        MultimodalEmotionResult profile = service.buildMultimodalProfile(List.of(result));
        assertNotNull(profile);
        assertTrue(profile.getFace().isEmpty());
        assertTrue(profile.getProsody().isEmpty());
        assertTrue(profile.getLanguage().isEmpty());
    }

    // ─────────────────────────────────────────────────────────────────────
    //  TEST 5 — empty results list returns an empty/zeroed result
    //
    //  Scenario: Hume returned an empty list (shouldn't happen normally,
    //  but the service should be defensive about it).
    // ─────────────────────────────────────────────────────────────────────
    @Test
    void emptyResultsReturnsEmptyProfile() {
        MultimodalEmotionResult profile = service.buildMultimodalProfile(List.of());

        assertNotNull(profile);
        assertTrue(profile.getFace().isEmpty());
        assertTrue(profile.getProsody().isEmpty());
        assertTrue(profile.getLanguage().isEmpty());
        assertTrue(profile.getCombinedProfile().isEmpty());
        assertTrue(profile.getAvailableModalities().isEmpty());
    }

    // ─────────────────────────────────────────────────────────────────────
    //  TEST 6 — getCombinedProfile() matches the legacy flat profile
    //
    //  Scenario: Joy appears in face (0.8) and prosody (0.4); Excitement
    //  appears in face (0.6) and language (0.2). Each modality contributes
    //  exactly one frame per emotion, so the per-modality averages equal the
    //  raw scores and the combined profile should match what
    //  EmotionProcessingService.buildEmotionProfile() returns for the same
    //  input — validating backward compatibility.
    // ─────────────────────────────────────────────────────────────────────
    @Test
    void combinedProfileMatchesLegacyFlatProfile() {
        ModelResult face = buildModel(List.of(score("Joy", 0.8), score("Excitement", 0.6)));
        ModelResult prosody = buildModel(List.of(score("Joy", 0.4)));
        ModelResult language = buildModel(List.of(score("Excitement", 0.2)));

        HumePredictionResult result = buildResult(face, prosody, language);

        MultimodalEmotionResult multimodal = service.buildMultimodalProfile(List.of(result));
        Map<String, Double> combined = multimodal.getCombinedProfile();

        EmotionProcessingService legacyService = new EmotionProcessingService();
        Map<String, Double> legacy = legacyService.buildEmotionProfile(List.of(result));

        assertEquals(legacy.keySet(), combined.keySet());
        for (String key : legacy.keySet()) {
            assertEquals(legacy.get(key), combined.get(key), 0.0001,
                    "Combined profile for " + key + " should match the legacy flat profile");
        }
    }
}
