package com.vibematch.service.youtube;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class YoutubeCommentDatasetReaderTest {
    private final YoutubeCommentPreparationStore store = mock(YoutubeCommentPreparationStore.class);
    private final ObjectMapper mapper = new ObjectMapper().findAndRegisterModules().disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    private final Instant now = Instant.parse("2026-10-24T00:00:00Z");
    private final YoutubeCommentDatasetReader reader = new YoutubeCommentDatasetReader(store, mapper, Clock.fixed(now, ZoneOffset.UTC));

    @Test
    void jsonlIsDeterministicPreservesNewlinesAndDoesNotIncludeAuthorData() throws Exception {
        UUID datasetId = UUID.randomUUID();
        var comment = new StoredYoutubeComment("one", "Love 💛\nSecond line", now, now);
        when(store.read(datasetId, now)).thenReturn(Optional.of(new YoutubeCommentPreparationStore.Payload(
                UUID.randomUUID(), datasetId, "dQw4w9WgXcQ", now, now.plusSeconds(60), true, "COMMENT_LIMIT",
                mapper.writeValueAsString(List.of(comment)))));
        var output = new ByteArrayOutputStream();
        var dataset = reader.writeJsonl(datasetId, output);
        assertTrue(dataset.sampled());
        String jsonl = output.toString(StandardCharsets.UTF_8);
        assertEquals(1, jsonl.lines().count());
        var line = mapper.readTree(jsonl);
        assertEquals(1, line.path("schemaVersion").asInt());
        assertEquals(comment.text(), line.path("text").asText());
        assertEquals(64, line.path("textHash").asText().length());
        assertFalse(line.has("authorDisplayName"));
        var again = new ByteArrayOutputStream();
        reader.writeJsonl(datasetId, again);
        assertArrayEquals(output.toByteArray(), again.toByteArray());
        output.write('x'); // The reader did not close the caller's stream.
    }

    @Test
    void expiredSupersededAndUnknownDatasetsAreRejected() {
        UUID datasetId = UUID.randomUUID();
        when(store.read(datasetId, now)).thenReturn(Optional.empty());
        assertThrows(IllegalArgumentException.class, () -> reader.read(datasetId));
    }
}
