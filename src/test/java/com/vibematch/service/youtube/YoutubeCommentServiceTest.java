package com.vibematch.service.youtube;

import com.vibematch.dto.youtube.YoutubeCommentsResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class YoutubeCommentServiceTest {
    private static final String VIDEO_ID = "dQw4w9WgXcQ";
    private final YoutubeDataApiClient client = mock(YoutubeDataApiClient.class);
    private final YoutubeCommentService service = new YoutubeCommentService(client);

    @Test
    void mapsTopLevelCommentsAndPreservesTheContinuationToken() {
        YoutubeCommentSnapshot comment = new YoutubeCommentSnapshot("parent", VIDEO_ID, null,
                "Happy 💛", "Viewer", "UC-viewer", 12,
                Instant.parse("2026-10-01T12:00:00Z"), Instant.parse("2026-10-02T12:00:00Z"), 8);
        when(client.fetchComments(VIDEO_ID, 1, "previous"))
                .thenReturn(new YoutubeCommentPage(List.of(comment), "next"));

        YoutubeCommentsResponse response = service.listComments(VIDEO_ID, 1, "previous");
        assertEquals("Happy 💛", response.comments().getFirst().text());
        assertEquals(8, response.comments().getFirst().replyCount());
        assertEquals("next", response.nextPageToken());
        verify(client).fetchComments(VIDEO_ID, 1, "previous");
    }

    @Test
    void repliesCanBeFetchedWithoutChannelSyncOrAVideoLookup() {
        when(client.fetchCommentReplies("parent", 100, null))
                .thenReturn(new YoutubeCommentPage(List.of(), null));
        assertTrue(service.listReplies("parent", 100, null).comments().isEmpty());
        verify(client).fetchCommentReplies("parent", 100, null);
        verifyNoMoreInteractions(client);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "too-short", "https://youtube.com/watch?v=dQw4w9WgXcQ", "bad!videoId"})
    void invalidVideoIdsAreRejectedBeforeCallingYoutube(String id) {
        assertThrows(IllegalArgumentException.class, () -> service.listComments(id, 100, null));
        verifyNoInteractions(client);
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, 0, 101, Integer.MAX_VALUE})
    void invalidPageSizesAreRejectedForBothEndpoints(int maxResults) {
        assertThrows(IllegalArgumentException.class, () -> service.listComments(VIDEO_ID, maxResults, null));
        assertThrows(IllegalArgumentException.class, () -> service.listReplies("parent", maxResults, null));
        verifyNoInteractions(client);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", " parent", "parent "})
    void invalidCommentIdsAreRejected(String commentId) {
        assertThrows(IllegalArgumentException.class, () -> service.listReplies(commentId, 100, null));
        verifyNoInteractions(client);
    }

    @Test
    void oversizedIdentifiersAndInvalidTokensAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> service.listReplies("a".repeat(256), 100, null));
        for (String token : List.of("", " ", "a".repeat(2049))) {
            assertThrows(IllegalArgumentException.class, () -> service.listComments(VIDEO_ID, 100, token));
            assertThrows(IllegalArgumentException.class, () -> service.listReplies("parent", 100, token));
        }
        verifyNoInteractions(client);
    }
}
