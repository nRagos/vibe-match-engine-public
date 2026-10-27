package com.vibematch.service.youtube;

import com.vibematch.dto.youtube.EmotionAnalysisSnapshot;
import com.vibematch.model.Creator;
import com.vibematch.model.YoutubeShortCandidate;
import com.vibematch.model.enums.ProfileEmotions;
import com.vibematch.model.enums.YoutubeAnalysisState;
import com.vibematch.repository.CreatorRepository;
import com.vibematch.repository.VibeMatchScoreRepository;
import com.vibematch.repository.YoutubeShortCandidateRepository;
import com.vibematch.service.CreatorEmotionalProfileBuilder;
import com.vibematch.service.CreatorEmotionalProfileUpdater;
import com.vibematch.service.support.EmotionBlend;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Retained scoreable history must use the same readings as its coverage.
 * @author Gabriel Chetty
 */
class YoutubeRetainedProfileRebuildTest {
    @ParameterizedTest
    @EnumSource(value = YoutubeAnalysisState.class, names = {"ANALYSED", "FAILED"})
    void rebuildUsesTheRetainedCompleteReadingAfterPartialOrFailedRefresh(YoutubeAnalysisState state) {
        var candidates = mock(YoutubeShortCandidateRepository.class);
        var creators = mock(CreatorRepository.class);
        var scores = mock(VibeMatchScoreRepository.class);
        var originalTime = Instant.parse("2026-10-01T12:00:00Z");
        var refreshTime = Instant.parse("2026-10-27T12:00:00Z");
        var creator = Creator.builder().id(UUID.randomUUID()).name("Retained creator").build();
        var video = new YoutubeShortCandidate();
        video.setId(UUID.randomUUID()); video.setYoutubeVideoId("retained-clip");
        video.setPublishedAt(originalTime); video.setAnalysedAt(refreshTime);
        video.setAnalysisState(state); video.setMappingVersion(EmotionBlend.VERSION);
        var originalScores = Map.of("joy", .2, "trust", .7, "fear", .1, "surprise", .1,
                "sadness", .2, "disgust", .1, "anger", .1, "anticipation", .6);
        var originalSource = new EmotionAnalysisSnapshot.Source("READY", originalScores, "original-model", "VIDEO", List.of());
        video.setPreviousAnalysis(new EmotionAnalysisSnapshot(EmotionBlend.VERSION,
                Map.of("gemini", originalSource), originalScores,
                Map.of("joy", Map.of("gemini", 1.0))));
        video.setPreviousAnalysedAt(originalTime);
        if (state == YoutubeAnalysisState.ANALYSED) {
            // This later partial reading is useful for display, but cannot replace the profile input.
            video.setSourceSnapshot(new EmotionAnalysisSnapshot(EmotionBlend.VERSION,
                    Map.of(), Map.of("joy", .99), Map.of()));
        }
        when(creators.findByIdForUpdate(creator.getId())).thenReturn(Optional.of(creator));
        when(creators.findByIdWithEmotionalProfile(creator.getId())).thenReturn(Optional.of(creator));
        when(candidates.findAnalysedForProfileRebuild(creator.getId(), YoutubeAnalysisState.ANALYSED))
                .thenReturn(List.of(video));
        var updater = new CreatorEmotionalProfileUpdater(new CreatorEmotionalProfileBuilder(Clock.fixed(refreshTime, ZoneOffset.UTC)));
        var service = new YoutubeCreatorProfileRebuildService(candidates, creators, updater);
        ReflectionTestUtils.setField(service, "scoreRepository", scores);

        service.rebuildYoutubeOnlyProfile(creator.getId());

        var profile = creator.getEmotionalProfile();
        assertEquals(.2, profile.getEmotions().getEmotionWeights().get(ProfileEmotions.JOY), 1e-9);
        assertEquals(.7, profile.getEmotions().getEmotionWeights().get(ProfileEmotions.TRUST), 1e-9);
        assertEquals(.6, profile.getEmotions().getEmotionWeights().get(ProfileEmotions.ANTICIPATION), 1e-9);
        assertEquals(1, creator.getAnalysedContentCount());
        assertEquals(originalTime, profile.getEvidenceCoverage().lastAnalysedAt());
        assertEquals(1, profile.getEvidenceCoverage().sourceVideoCounts().get("gemini"));
        verify(creators).saveAndFlush(creator);
        verify(scores).deleteByCreatorId(creator.getId());
    }
}
