package com.vibematch.service;

import com.vibematch.dto.CreatorPickerResponse;
import com.vibematch.dto.youtube.PagedResponse;
import com.vibematch.model.Creator;
import com.vibematch.model.EmotionalProfile;
import com.vibematch.model.YoutubeAccount;
import com.vibematch.repository.CreatorRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CreatorQueryServiceTest {

    @Mock
    private CreatorRepository creatorRepository;

    @Test
    void returnsCreatorPickerFieldsIncludingLinkedYoutubeAccount() {
        UUID creatorId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        Creator creator = Creator.builder()
                .id(creatorId)
                .name("Creator Name")
                .analysedContentCount(3)
                .emotionalProfile(EmotionalProfile.builder().build())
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

        PagedResponse<CreatorPickerResponse> result =
                new CreatorQueryService(creatorRepository).list(" creator ", 0, 20);

        CreatorPickerResponse response = result.content().getFirst();
        assertEquals(creatorId, response.id());
        assertEquals(accountId, response.youtubeAccountId());
        assertEquals("@creator", response.youtubeHandle());
        assertEquals(3, response.analysedContentCount());
        assertTrue(response.hasEmotionalProfile());
        verify(creatorRepository)
                .findByNameContainingIgnoreCase(eq("creator"), any(Pageable.class));
    }
}
