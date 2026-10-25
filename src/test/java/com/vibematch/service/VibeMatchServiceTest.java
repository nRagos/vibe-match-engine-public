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
