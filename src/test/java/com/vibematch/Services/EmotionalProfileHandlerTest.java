package com.vibematch.Services;

import com.vibematch.Services.dto.ContentEmotionOutput;
import com.vibematch.Services.enums.ContentSignalType;
import com.vibematch.model.Creator;
import com.vibematch.model.EmotionalProfile;
import com.vibematch.model.enums.ProfileEmotions;
import org.junit.jupiter.api.Test;

import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

class EmotionalProfileHandlerTest {

    @Test
    void handleCreatorProfileUpdateDelegatesToUpdater() {
        CountingUpdater updater = new CountingUpdater();
        EmotionalProfileHandler handler = new EmotionalProfileHandler(updater);
        Creator creator = Creator.builder()
                .name("Creator")
                .build();
        List<ContentEmotionOutput> outputs = List.of(ContentEmotionOutput.defaultImportance(
                "content-1",
                ContentSignalType.CAPTION_TEXT,
                null,
                scores(1, 0, 0, 0, 0)
        ));

        EmotionalProfile actualProfile = handler.handleCreatorProfileUpdate(creator, outputs);

        assertSame(updater.profileToReturn, actualProfile);
        assertSame(creator, updater.creatorReceived);
        assertSame(outputs, updater.outputsReceived);
        assertEquals(1, updater.updateCalls);
    }

    private static Map<ProfileEmotions, Double> scores(
            double joy,
            double trust,
            double anticipation,
            double sadness,
            double anger
    ) {
        EnumMap<ProfileEmotions, Double> scores = new EnumMap<>(ProfileEmotions.class);
        scores.put(ProfileEmotions.JOY, joy);
        scores.put(ProfileEmotions.TRUST, trust);
        scores.put(ProfileEmotions.ANTICIPATION, anticipation);
        scores.put(ProfileEmotions.SADNESS, sadness);
        scores.put(ProfileEmotions.ANGER, anger);
        return scores;
    }

    private static class CountingUpdater extends CreatorEmotionalProfileUpdater {
        private final EmotionalProfile profileToReturn = EmotionalProfile.builder().build();
        private int updateCalls;
        private Creator creatorReceived;
        private Collection<ContentEmotionOutput> outputsReceived;

        private CountingUpdater() {
            super(new CreatorEmotionalProfileBuilder());
        }

        @Override
        public EmotionalProfile updateCreatorEmotionalProfile(
                Creator creator,
                Collection<ContentEmotionOutput> emotionOutputs
        ) {
            updateCalls++;
            creatorReceived = creator;
            outputsReceived = emotionOutputs;
            return profileToReturn;
        }
    }
}
