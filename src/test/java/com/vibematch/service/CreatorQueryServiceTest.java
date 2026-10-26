package com.vibematch.service;

import com.vibematch.dto.CreatorPickerResponse;
import com.vibematch.dto.youtube.PagedResponse;
import com.vibematch.model.Creator;
import com.vibematch.model.EmotionalProfile;
import com.vibematch.model.YoutubeAccount;
import com.vibematch.model.YoutubeShortCandidate;
import com.vibematch.repository.CreatorRepository;
import com.vibematch.repository.VibeMatchScoreRepository;
import com.vibematch.repository.YoutubeShortCandidateRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CreatorQueryServiceTest {

    private CreatorRepository creatorRepository;
    private VibeMatchScoreRepository vibeMatchScoreRepository;
    private YoutubeShortCandidateRepository candidateRepository;
    private CreatorFilterService creatorFilterService;
    private CreatorQueryService creatorQueryService;

    @BeforeEach
    void setUp() {
        creatorRepository = mock(CreatorRepository.class);
        vibeMatchScoreRepository = mock(VibeMatchScoreRepository.class);
        candidateRepository = mock(YoutubeShortCandidateRepository.class);
        creatorFilterService = mock(CreatorFilterService.class);

        creatorQueryService = new CreatorQueryService(
                creatorRepository,
                vibeMatchScoreRepository,
                candidateRepository,
                creatorFilterService);
    }

    @Test
    void returnsCreatorPickerFieldsIncludingLinkedYoutubeAccount() {
        UUID creatorId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        Creator creator = Creator.builder()
                .id(creatorId)
                .name("Creator Name")
                .analysedContentCount(3)
                .emotionalProfile(EmotionalProfile.builder().emotionalModel(CreatorEmotionalProfileBuilder.EMOTIONAL_MODEL_VERSION).emotions(new com.vibematch.model.EmotionVector(.3,.4,0,0,0,0,0,0)).build())
                .build();
        YoutubeAccount account = new YoutubeAccount(
                "@creator",
                1000L,
                BigDecimal.ZERO,
                false);
        account.setId(accountId);
        creator.addSocialMediaAccount(account);

        when(creatorRepository.findByNameContainingIgnoreCase(eq("creator"), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(creator)));

        PagedResponse<CreatorPickerResponse> result = creatorQueryService.list(" creator ", 0, 20);

        CreatorPickerResponse response = result.content().getFirst();
        assertEquals(creatorId, response.id());
        assertEquals(accountId, response.youtubeAccountId());
        assertEquals("@creator", response.youtubeHandle());
        assertEquals(3, response.analysedContentCount());
        assertTrue(response.hasEmotionalProfile());
        verify(creatorRepository)
                .findByNameContainingIgnoreCase(eq("creator"), any(Pageable.class));
    }

    @Test
    void deleteCreatorRemovesScoresAndCandidatesBeforeTheCreatorAndEvictsTheFilterCache() {
        UUID creatorId = UUID.randomUUID();
        when(creatorRepository.existsById(creatorId)).thenReturn(true);
        YoutubeShortCandidate candidate = new YoutubeShortCandidate();
        candidate.setId(UUID.randomUUID());
        when(candidateRepository.findAllByYoutubeAccount_Creator_Id(creatorId))
                .thenReturn(List.of(candidate));

        creatorQueryService.deleteCreator(creatorId);

        verify(vibeMatchScoreRepository).deleteByCreatorId(creatorId);
        verify(candidateRepository).deleteAll(List.of(candidate));
        verify(creatorRepository).deleteById(creatorId);
        verify(creatorFilterService).evictAllCachedCandidates();
    }

    @Test
    void deleteCreatorThrowsWhenCreatorDoesNotExist() {
        UUID creatorId = UUID.randomUUID();
        when(creatorRepository.existsById(creatorId)).thenReturn(false);

        assertThrows(IllegalArgumentException.class, () -> creatorQueryService.deleteCreator(creatorId));

        verify(creatorRepository, never()).deleteById(any());
        verify(vibeMatchScoreRepository, never()).deleteByCreatorId(any());
    }
}
