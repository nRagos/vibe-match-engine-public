package com.vibematch.service;

import com.vibematch.dto.EmotionalProfileDTO;
import com.vibematch.model.*;
import com.vibematch.repository.VibeMatchScoreRepository;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class VibeMatchServiceTest {
    private final VibeMatchScoreRepository repository=mock(VibeMatchScoreRepository.class);
    private final VibeMatchService service=new VibeMatchService(repository);
    private EmotionalProfile profile(EmotionVector vector) { return EmotionalProfile.builder().emotionalModel(CreatorEmotionalProfileBuilder.EMOTIONAL_MODEL_VERSION).emotions(vector).build(); }
    private Campaign campaign(EmotionVector vector) { return Campaign.builder().targetEmotionalProfile(profile(vector)).vibeMatchThreshold(new BigDecimal("0.7")).build(); }
    @Test void independentLowStrengthsRoundTripAndIdenticalProfilesMatchPerfectly() {
        var dto=new EmotionalProfileDTO(12.5,9.25,0.0,0.0,0.0,0.0,1.0,8.0);
        assertEquals(dto.values(),EmotionalProfileDTO.fromVector(dto.toVector()).values());
        when(repository.save(any())).thenAnswer(invocation->invocation.getArgument(0));
        var creator=Creator.builder().emotionalProfile(profile(dto.toVector())).build();
        var result=service.calculateAndSave(creator,campaign(dto.toVector()));
        assertEquals(1,result.getOverallScore().doubleValue());assertTrue(result.isMeetsThreshold());
    }
    @Test void usesRmsdOverExactlyEightDimensionsAndChecksThreshold() {
        when(repository.save(any())).thenAnswer(invocation->invocation.getArgument(0));
        var creator=Creator.builder().emotionalProfile(profile(new EmotionVector(1,0,0,0,0,0,0,0))).build();
        var result=service.calculateAndSave(creator,campaign(new EmotionVector(0,1,0,0,0,0,0,0)));
        assertEquals(.5,result.getOverallScore().doubleValue());assertFalse(result.isMeetsThreshold());
    }
    @Test void capturesImmutablePreciseInputsCoverageAndTimeWithTheScore() {
        when(repository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        var target = campaign(new EmotionVector(.8,.7,0,0,0,0,0,.6));
        var creator = Creator.builder().emotionalProfile(profile(new EmotionVector(.7625,.65,0,0,0,0,0,.25))).build();
        var analysed = java.time.Instant.parse("2026-10-25T12:30:00Z");
        var coverage = new com.vibematch.dto.EvidenceCoverage(12, analysed, java.util.Map.of("gemini",12,"imentivAudio",9,"imentivText",12), "test");
        creator.getEmotionalProfile().setEvidenceCoverage(coverage);
        creator.getEmotionalProfile().setUpdatedAt(analysed);
        var result = service.calculateAndSave(creator, target);
        var snapshot = result.getExplanationSnapshot();
        assertEquals(76.25, snapshot.creatorStrengths().get("joy"));
        assertEquals(result.getCalculatedAt(), snapshot.calculatedAt());
        assertEquals(analysed, snapshot.creatorProfileUpdatedAt());
        creator.getEmotionalProfile().getEmotions().setWeight(com.vibematch.model.enums.ProfileEmotions.JOY, .1);
        target.getTargetEmotionalProfile().getEmotions().setWeight(com.vibematch.model.enums.ProfileEmotions.JOY, .1);
        creator.getEmotionalProfile().setEvidenceCoverage(null);
        assertEquals(76.25, snapshot.creatorStrengths().get("joy"));
        assertEquals(80, snapshot.campaignStrengths().get("joy"));
        assertEquals(12, snapshot.evidenceCoverage().contributingVideoCount());
        assertThrows(UnsupportedOperationException.class, () -> snapshot.creatorStrengths().put("joy", 1.0));
    }
    @Test void qualificationUsesThePersistedPrecisionAtTheThreshold() {
        when(repository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        var target = campaign(new EmotionVector(.8,.7,0,0,0,0,0,.6));
        var creator = Creator.builder().emotionalProfile(profile(new EmotionVector(.7625,.65,0,0,0,0,0,.25))).build();
        var first = service.calculateAndSave(creator, target);
        target.setVibeMatchThreshold(first.getOverallScore());
        assertTrue(service.calculateAndSave(creator, target).isMeetsThreshold());
        target.setVibeMatchThreshold(first.getOverallScore().add(new BigDecimal(".0001")));
        assertFalse(service.calculateAndSave(creator, target).isMeetsThreshold());
    }
    @Test void excludesMissingZeroObsoleteAndUnreviewedInputs() {
        var target=campaign(new EmotionVector(.2,.3,0,0,0,0,0,0));
        var creator=Creator.builder().build();assertThrows(IllegalArgumentException.class,()->service.calculateAndSave(creator,target));
        creator.setEmotionalProfile(profile(new EmotionVector(0,0,0,0,0,0,0,0)));assertThrows(IllegalArgumentException.class,()->service.calculateAndSave(creator,target));
        creator.setEmotionalProfile(profile(new EmotionVector(.2,.3,0,0,0,0,0,0)));creator.getEmotionalProfile().setEmotionalModel("OLD");
        assertThrows(IllegalArgumentException.class,()->service.calculateAndSave(creator,target));
        creator.getEmotionalProfile().setEmotionalModel(CreatorEmotionalProfileBuilder.EMOTIONAL_MODEL_VERSION);target.setEmotionReviewRequired(true);
        assertThrows(IllegalStateException.class,()->service.calculateAndSave(creator,target));verifyNoInteractions(repository);
    }
}
