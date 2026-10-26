package com.vibematch.service;

import com.vibematch.dto.CreatorKeywordVideo;
import com.vibematch.repository.CreatorRepository;
import com.vibematch.repository.YoutubeShortCandidateRepository;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.*;

/**
 * Covers empty searches and matches beyond the first metadata batch.
 *
 * @author Gabriel Chetty
 */
class CreatorKeywordFilterTest {
    private final CreatorRepository creators = mock(CreatorRepository.class);
    private final YoutubeShortCandidateRepository videos = mock(YoutubeShortCandidateRepository.class);
    private final CreatorKeywordFilter filter = new CreatorKeywordFilter(creators, videos);

    @Test
    void keepsMatchesAcrossBatchBoundariesInTheOriginalOrder() {
        List<UUID> eligible = IntStream.range(0, 501).mapToObj(ignored -> UUID.randomUUID()).toList();
        List<UUID> expected = List.of(eligible.getFirst(), eligible.getLast());
        when(videos.findKeywordVideos(anyList())).thenAnswer(invocation -> {
            List<UUID> batch = invocation.getArgument(0);
            return expected.stream().filter(batch::contains)
                    .map(id -> new CreatorKeywordVideo(id, "Fashion tips", null)).toList();
        });
        assertEquals(expected, filter.filter(eligible, List.of("fashion")));
    }

    @Test
    void emptyTermsOrCandidatePoolsDoNotReadMetadata() {
        List<UUID> eligible = List.of(UUID.randomUUID());
        assertEquals(eligible, filter.filter(eligible, List.of(" ")));
        assertEquals(List.of(), filter.filter(List.of(), List.of("fashion")));
        verifyNoInteractions(creators, videos);
    }
}
