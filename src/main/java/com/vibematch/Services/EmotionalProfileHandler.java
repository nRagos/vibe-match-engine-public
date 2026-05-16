package com.vibematch.Services;

import com.vibematch.Services.dto.ContentEmotionOutput;
import com.vibematch.model.Creator;
import com.vibematch.model.EmotionalProfile;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.Objects;

/**
 * Facade for emotional profile workflows used by future controllers or ingestion jobs.
 */
@Service
public class EmotionalProfileHandler {

    private final CreatorEmotionalProfileUpdater updater;

    public EmotionalProfileHandler(CreatorEmotionalProfileUpdater updater) {
        this.updater = Objects.requireNonNull(updater, "updater must not be null");
    }

    public EmotionalProfile handleCreatorContentUploadAnalysis(
            Creator creator,
            Collection<ContentEmotionOutput> emotionOutputs
    ) {
        return updater.updateCreatorEmotionalProfile(creator, emotionOutputs);
    }

    public EmotionalProfile handleCreatorProfileUpdate(
            Creator creator,
            Collection<ContentEmotionOutput> emotionOutputs
    ) {
        return handleCreatorContentUploadAnalysis(creator, emotionOutputs);
    }
}
