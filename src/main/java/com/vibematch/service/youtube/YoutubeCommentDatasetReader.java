package com.vibematch.service.youtube;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;

/**
 * Reads a retained comment dataset for internal, provider-neutral processing.
 * <p>
 * Only the current, unexpired dataset identifier can be read. The payload is copied
 * out of storage before JSONL processing, avoiding a database transaction held open
 * while the caller consumes comments. No HTTP export endpoint is exposed here.
 * </p>
 *
 * @author Gabriel Chetty
 */
@Service
public class YoutubeCommentDatasetReader {
    private final YoutubeCommentPreparationStore store;
    private final ObjectMapper mapper;
    private final Clock clock;

    @Autowired
    public YoutubeCommentDatasetReader(YoutubeCommentPreparationStore store, ObjectMapper mapper) {
        this(store, mapper, Clock.systemUTC());
    }

    YoutubeCommentDatasetReader(YoutubeCommentPreparationStore store, ObjectMapper mapper, Clock clock) {
        this.store = store;
        this.mapper = mapper;
        this.clock = clock;
    }

    public record Dataset(UUID datasetId, UUID candidateId, String videoId, Instant collectedAt,
                          Instant expiresAt, boolean sampled, String limitReason,
                          List<StoredYoutubeComment> comments) {
        public Dataset { comments = List.copyOf(comments); }
    }

    public Dataset read(UUID datasetId) throws IOException {
        var stored = store.read(datasetId, clock.instant()).orElseThrow(() ->
                new IllegalArgumentException("Comment dataset is expired, superseded, or unavailable."));
        List<StoredYoutubeComment> comments = mapper.readValue(stored.json(), new TypeReference<>() {});
        return new Dataset(stored.datasetId(), stored.candidateId(), stored.videoId(), stored.collectedAt(),
                stored.expiresAt(), stored.sampled(), stored.limitReason(), comments);
    }

    /** Writes UTF-8 JSONL without saving a second copy or closing the caller's output stream. */
    public Dataset writeJsonl(UUID datasetId, OutputStream output) throws IOException {
        Dataset dataset = read(datasetId);
        for (StoredYoutubeComment comment : dataset.comments()) {
            var line = new LinkedHashMap<String, Object>();
            line.put("schemaVersion", 1);
            line.put("datasetId", dataset.datasetId());
            line.put("candidateId", dataset.candidateId());
            line.put("videoId", dataset.videoId());
            line.put("commentId", comment.commentId());
            line.put("text", comment.text());
            line.put("publishedAt", comment.publishedAt());
            line.put("updatedAt", comment.updatedAt());
            line.put("collectedAt", dataset.collectedAt());
            line.put("textHash", textHash(comment.text()));
            output.write(mapper.writeValueAsBytes(line));
            output.write('\n');
        }
        return dataset;
    }

    private static String textHash(String text) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is unavailable", impossible);
        }
    }
}
