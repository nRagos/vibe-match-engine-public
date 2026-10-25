package com.vibematch.service.mapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.vibematch.dto.imentiv.ImentivTextEmotionScores;
import com.vibematch.model.enums.ProfileEmotions;
import org.junit.jupiter.api.Test;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;
class ImentivTextEmotionMapperTest {
    @Test void acceptsLegacySentenceWrapperAlongsideTheCurrentSegmentsShape() throws Exception {
        var mapper=new com.fasterxml.jackson.databind.ObjectMapper();
        var legacy=mapper.readValue("{\"id\":\"fixture\",\"status\":\"completed\",\"text_emotions\":{\"sentence_emotions\":[{\"emotions\":{\"joy\":0.3}}]}}", com.vibematch.dto.imentiv.ImentivTextResponse.class);
        var current=mapper.readValue("{\"id\":\"fixture\",\"status\":\"completed\",\"segments\":[{\"emotions\":{\"joy\":0.3}}]}", com.vibematch.dto.imentiv.ImentivTextResponse.class);
        assertEquals(legacy.textEmotions().sentenceEmotions(),current.textEmotions().sentenceEmotions());
    }
    @Test void expandedNativeLabelsAreRetainedPrivatelyAndMappedOnlyWhenExplicitlySupported() throws Exception {
        var nativeScores = new com.fasterxml.jackson.databind.ObjectMapper().readValue("{\"trust\":0.7,\"joy\":0.2,\"envy\":0.9,\"sarcasm\":0.8}", com.vibematch.dto.imentiv.ImentivTextEmotionScores.class);
        var raw = ImentivPlutchikMapping.nativeScores(nativeScores);
        assertEquals(.9,raw.get("envy"));
        var canonical = ImentivPlutchikMapping.text(raw);
        assertEquals(.7,canonical.get(com.vibematch.model.enums.ProfileEmotions.TRUST));
        assertEquals(2,canonical.size());
    }
    @Test void aliasesDoNotInflateTheirPrimary() {
        var result = ImentivPlutchikMapping.text(Map.of("joy", .6, "amusement", .5, "relief", .4));
        assertEquals(.6, result.get(ProfileEmotions.JOY), 1e-9);
    }
    @Test void compoundsAllocateTheirContributionOnce() {
        var love = ImentivPlutchikMapping.text(Map.of("love", .8));
        assertEquals(.4, love.get(ProfileEmotions.JOY), 1e-9); assertEquals(.4, love.get(ProfileEmotions.TRUST), 1e-9);
        var remorse = ImentivPlutchikMapping.text(Map.of("remorse", .8));
        assertEquals(.4, remorse.get(ProfileEmotions.SADNESS), 1e-9); assertEquals(.4, remorse.get(ProfileEmotions.DISGUST), 1e-9);
    }
    @Test void ambiguousAndUnknownLabelsDoNotManufactureEmotion() {
        assertTrue(ImentivPlutchikMapping.text(Map.of("confusion", 1.0, "curiosity", 1.0, "neutral", 1.0, "new_provider_label", 1.0)).isEmpty());
    }
    @Test void directAxesAndZeroMeasurementsArePreserved() {
        var result = ImentivPlutchikMapping.text(Map.of("anger", .7, "fear", 0.0));
        assertEquals(.7, result.get(ProfileEmotions.ANGER), 1e-9); assertEquals(0, result.get(ProfileEmotions.FEAR), 1e-9);
        assertFalse(result.containsKey(ProfileEmotions.SADNESS));
    }
    @Test void missingNativeFieldsStayMissing() throws Exception {
        var nativeScores = new ObjectMapper().readValue("{\"joy\":0.6,\"new_label\":0.9}", ImentivTextEmotionScores.class);
        var mapped = ImentivTextEmotionMapper.toPlutchikScores(nativeScores);
        assertEquals(Map.of(ProfileEmotions.JOY,.6), mapped);
    }
    @Test void nonFiniteOrOutOfRangeScoresAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> ImentivPlutchikMapping.text(Map.of("joy",Double.NaN)));
        assertThrows(IllegalArgumentException.class, () -> ImentivPlutchikMapping.text(Map.of("joy",1.2)));
    }
}
