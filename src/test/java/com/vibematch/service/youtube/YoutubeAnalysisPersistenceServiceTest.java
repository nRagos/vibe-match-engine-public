package com.vibematch.service.youtube;

import com.vibematch.dto.ContentEmotionOutput;
import com.vibematch.dto.gemini.PlutchikScores;
import com.vibematch.dto.gemini.YoutubeVideoEmotionAnalysisResult;
import com.vibematch.dto.youtube.YoutubeAnalysisResponse;
import com.vibematch.model.Creator;
import com.vibematch.model.YoutubeAccount;
import com.vibematch.model.YoutubeShortCandidate;
import com.vibematch.model.enums.ContentSignalType;
import com.vibematch.model.enums.ProfileEmotions;
import com.vibematch.model.enums.YoutubeAnalysisState;
import com.vibematch.repository.CreatorRepository;
import com.vibematch.repository.YoutubeShortCandidateRepository;
import com.vibematch.service.EmotionalProfileHandler;
import com.vibematch.service.mapper.GeminiEmotionAnalysisMapper;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class YoutubeAnalysisPersistenceServiceTest {

    @Test
    void locksBeforeLoadingTheProfileAndRejectsAConcurrentMixedProfileInversion() {
        Creator creator = Creator.builder()
                .id(UUID.randomUUID())
                .name("Creator")
                .analysedContentCount(2)
                .build();
        YoutubeAccount account = new YoutubeAccount(
                "@creator",
                1_000L,
                BigDecimal.ZERO,
                false);
        account.setId(UUID.randomUUID());
        account.setCreator(creator);
        YoutubeShortCandidate older = candidate(
                account,
                "older",
                "2026-01-01T00:00:00Z",
                YoutubeAnalysisState.ANALYSING);
        YoutubeShortCandidate newer = candidate(
                account,
                "newer",
                "2026-01-02T00:00:00Z",
                YoutubeAnalysisState.ANALYSED);
        YoutubeShortCandidateRepository candidateRepository =
                mock(YoutubeShortCandidateRepository.class);
        CreatorRepository creatorRepository = mock(CreatorRepository.class);
        EmotionalProfileHandler profileHandler = mock(EmotionalProfileHandler.class);
        when(candidateRepository.findCreatorIdByCandidateId(older.getId()))
                .thenReturn(Optional.of(creator.getId()));
        when(creatorRepository.findByIdForUpdate(creator.getId()))
                .thenReturn(Optional.of(creator));
        when(candidateRepository.findDetailedById(older.getId()))
                .thenReturn(Optional.of(older));
        when(candidateRepository.countByCreatorIdAndAnalysisState(
                creator.getId(),
                YoutubeAnalysisState.ANALYSED))
                .thenReturn(1L);
        when(candidateRepository
                .findFirstByYoutubeAccount_Creator_IdAndAnalysisStateOrderByPublishedAtDescYoutubeVideoIdDesc(
                        creator.getId(),
                        YoutubeAnalysisState.ANALYSED))
                .thenReturn(Optional.of(newer));
        YoutubeAnalysisPersistenceService service = new YoutubeAnalysisPersistenceService(
                candidateRepository,
                creatorRepository,
                profileHandler,
                null,
                Clock.fixed(Instant.parse("2026-01-10T00:00:00Z"), ZoneOffset.UTC));

        assertThrows(
                YoutubeConflictException.class,
                () -> service.complete(older.getId(), analysis(older.getId())));

        verifyNoInteractions(profileHandler);
        InOrder order = inOrder(candidateRepository, creatorRepository);
        order.verify(candidateRepository).findCreatorIdByCandidateId(older.getId());
        order.verify(creatorRepository).findByIdForUpdate(creator.getId());
        order.verify(candidateRepository).findDetailedById(older.getId());
        order.verify(candidateRepository).countByCreatorIdAndAnalysisState(
                creator.getId(),
                YoutubeAnalysisState.ANALYSED);
        order.verify(candidateRepository)
                .findFirstByYoutubeAccount_Creator_IdAndAnalysisStateOrderByPublishedAtDescYoutubeVideoIdDesc(
                        creator.getId(),
                        YoutubeAnalysisState.ANALYSED);
    }

    @Test
    void completesFromImentivAudioAloneWhenGeminiResultIsMissing() {
        Creator creator = Creator.builder()
                .id(UUID.randomUUID())
                .name("Creator")
                .analysedContentCount(0)
                .build();
        YoutubeAccount account = new YoutubeAccount("@creator", 1_000L, BigDecimal.ZERO, false);
        account.setId(UUID.randomUUID());
        account.setCreator(creator);
        YoutubeShortCandidate candidate = candidate(
                account, "video", "2026-01-01T00:00:00Z", YoutubeAnalysisState.ANALYSING);
        YoutubeShortCandidateRepository candidateRepository =
                mock(YoutubeShortCandidateRepository.class);
        CreatorRepository creatorRepository = mock(CreatorRepository.class);
        EmotionalProfileHandler profileHandler = mock(EmotionalProfileHandler.class);
        when(candidateRepository.findCreatorIdByCandidateId(candidate.getId()))
                .thenReturn(Optional.of(creator.getId()));
        when(creatorRepository.findByIdForUpdate(creator.getId())).thenReturn(Optional.of(creator));
        when(candidateRepository.findDetailedById(candidate.getId())).thenReturn(Optional.of(candidate));
        when(candidateRepository.countByCreatorIdAndAnalysisState(
                creator.getId(), YoutubeAnalysisState.ANALYSED))
                .thenReturn(0L);
        YoutubeAnalysisPersistenceService service = new YoutubeAnalysisPersistenceService(
                candidateRepository,
                creatorRepository,
                profileHandler,
                null,
                Clock.fixed(Instant.parse("2026-01-10T00:00:00Z"), ZoneOffset.UTC));
        ContentEmotionOutput audio = ContentEmotionOutput.defaultImportance(
                candidate.getId().toString(),
                ContentSignalType.AUDIO_ANALYSIS,
                candidate.getPublishedAt(),
                Map.of(ProfileEmotions.JOY, 0.6, ProfileEmotions.SADNESS, 0.2));

        YoutubeAnalysisResponse response = service.complete(candidate.getId(), null, audio, null);

        verify(profileHandler).handleCreatorContentAnalysis(creator, List.of(audio));
        assertEquals(YoutubeAnalysisState.ANALYSED, candidate.getAnalysisState());
        assertEquals(YoutubeAnalysisPersistenceService.IMENTIV_FALLBACK_MODEL, candidate.getAnalysisModel());
        assertEquals(0.6, candidate.getJoy());
        assertNull(candidate.getTrust());
        assertEquals(
                List.of(YoutubeAnalysisPersistenceService.GEMINI_UNAVAILABLE_WARNING),
                candidate.getAnalysisWarnings());
        assertEquals(0.6, response.scores().joy());
    }

    @Test
    void storesTheAudioAndTextBlendWhenGeminiIsMissing() {
        Creator creator = Creator.builder().id(UUID.randomUUID()).name("Creator").analysedContentCount(0).build();
        YoutubeShortCandidate candidate = analysingCandidate(creator);
        YoutubeAnalysisPersistenceService service = serviceFor(creator, candidate);
        ContentEmotionOutput audio = ContentEmotionOutput.defaultImportance(
                candidate.getId().toString(), ContentSignalType.AUDIO_ANALYSIS, candidate.getPublishedAt(),
                Map.of(ProfileEmotions.JOY, 0.6, ProfileEmotions.SADNESS, 0.2));
        ContentEmotionOutput text = ContentEmotionOutput.defaultImportance(
                candidate.getId().toString(), ContentSignalType.CAPTION_TEXT, candidate.getPublishedAt(),
                Map.of(ProfileEmotions.JOY, 0.3, ProfileEmotions.ANTICIPATION, 0.9));

        YoutubeAnalysisResponse response = service.complete(candidate.getId(), null, audio, text);

        // joy: (0.6 x 0.40 + 0.3 x 0.20) / 0.60; single-signal axes keep that signal's value.
        assertEquals(0.5, candidate.getJoy(), 1e-9);
        assertEquals(0.2, candidate.getSadness(), 1e-9);
        assertEquals(0.9, candidate.getAnticipation(), 1e-9);
        assertNull(candidate.getTrust());
        assertEquals(0.5, response.scores().joy(), 1e-9);
        assertEquals(
                List.of(YoutubeAnalysisPersistenceService.GEMINI_UNAVAILABLE_WITH_TEXT_WARNING),
                candidate.getAnalysisWarnings());
    }

    @Test
    void storesTheVisualAndAudioBlendWhenGeminiSucceeds() {
        Creator creator = Creator.builder().id(UUID.randomUUID()).name("Creator").analysedContentCount(0).build();
        YoutubeShortCandidate candidate = analysingCandidate(creator);
        YoutubeAnalysisPersistenceService service = serviceFor(creator, candidate);
        ContentEmotionOutput audio = ContentEmotionOutput.defaultImportance(
                candidate.getId().toString(), ContentSignalType.AUDIO_ANALYSIS, candidate.getPublishedAt(),
                Map.of(ProfileEmotions.JOY, 0.4));

        service.complete(candidate.getId(), analysis(candidate.getId()), audio, null);

        // joy: (1.0 x 0.60 + 0.4 x 0.40) / 1.00
        assertEquals(0.76, candidate.getJoy(), 1e-9);
        assertEquals(0.0, candidate.getTrust(), 1e-9);
        assertEquals("test-model", candidate.getAnalysisModel());
    }

    @Test
    void completesFromImentivTextAloneWhenGeminiAndAudioAreMissing() {
        Creator creator = Creator.builder().id(UUID.randomUUID()).name("Creator").analysedContentCount(0).build();
        YoutubeShortCandidate candidate = analysingCandidate(creator);
        YoutubeAnalysisPersistenceService service = serviceFor(creator, candidate);
        ContentEmotionOutput text = ContentEmotionOutput.defaultImportance(
                candidate.getId().toString(), ContentSignalType.CAPTION_TEXT, candidate.getPublishedAt(),
                Map.of(ProfileEmotions.JOY, 0.3, ProfileEmotions.ANTICIPATION, 0.9));

        service.complete(candidate.getId(), null, null, text);

        assertEquals(YoutubeAnalysisState.ANALYSED, candidate.getAnalysisState());
        assertEquals(YoutubeAnalysisPersistenceService.IMENTIV_TEXT_FALLBACK_MODEL, candidate.getAnalysisModel());
        assertEquals(0.3, candidate.getJoy(), 1e-9);
        assertEquals(0.9, candidate.getAnticipation(), 1e-9);
        assertEquals(
                List.of(YoutubeAnalysisPersistenceService.GEMINI_UNAVAILABLE_TEXT_ONLY_WARNING),
                candidate.getAnalysisWarnings());
    }

    @Test
    void rejectsCompletionWithNoSignals() {
        YoutubeAnalysisPersistenceService service = new YoutubeAnalysisPersistenceService(
                null, null, null, null, Clock.systemUTC());

        assertThrows(
                IllegalArgumentException.class,
                () -> service.complete(UUID.randomUUID(), null, null, null));
    }

    private YoutubeShortCandidate analysingCandidate(Creator creator) {
        YoutubeAccount account = new YoutubeAccount("@creator", 1_000L, BigDecimal.ZERO, false);
        account.setId(UUID.randomUUID());
        account.setCreator(creator);
        return candidate(account, "video", "2026-01-01T00:00:00Z", YoutubeAnalysisState.ANALYSING);
    }

    /** A service whose repositories resolve this creator and candidate for a first analysis. */
    private YoutubeAnalysisPersistenceService serviceFor(Creator creator, YoutubeShortCandidate candidate) {
        YoutubeShortCandidateRepository candidateRepository = mock(YoutubeShortCandidateRepository.class);
        CreatorRepository creatorRepository = mock(CreatorRepository.class);
        when(candidateRepository.findCreatorIdByCandidateId(candidate.getId()))
                .thenReturn(Optional.of(creator.getId()));
        when(creatorRepository.findByIdForUpdate(creator.getId())).thenReturn(Optional.of(creator));
        when(candidateRepository.findDetailedById(candidate.getId())).thenReturn(Optional.of(candidate));
        when(candidateRepository.countByCreatorIdAndAnalysisState(
                creator.getId(), YoutubeAnalysisState.ANALYSED))
                .thenReturn(0L);
        return new YoutubeAnalysisPersistenceService(
                candidateRepository,
                creatorRepository,
                mock(EmotionalProfileHandler.class),
                new GeminiEmotionAnalysisMapper(),
                Clock.fixed(Instant.parse("2026-01-10T00:00:00Z"), ZoneOffset.UTC));
    }

    private YoutubeShortCandidate candidate(
            YoutubeAccount account,
            String videoId,
            String publishedAt,
            YoutubeAnalysisState state) {
        YoutubeShortCandidate candidate = new YoutubeShortCandidate();
        candidate.setId(UUID.randomUUID());
        candidate.setYoutubeAccount(account);
        candidate.setYoutubeVideoId(videoId);
        candidate.setPublishedAt(Instant.parse(publishedAt));
        candidate.setAnalysisState(state);
        return candidate;
    }

    private YoutubeVideoEmotionAnalysisResult analysis(UUID candidateId) {
        return new YoutubeVideoEmotionAnalysisResult(
                candidateId,
                "test-model",
                "test-prompt",
                new PlutchikScores(1, 0, 0, 0, 0, 0, 0, 0),
                "joy",
                1.0,
                List.of(),
                List.of(),
                null);
    }
}
