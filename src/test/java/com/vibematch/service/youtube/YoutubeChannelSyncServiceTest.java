package com.vibematch.service.youtube;

import com.vibematch.config.YoutubeApiProperties;
import com.vibematch.dto.youtube.YoutubeChannelSyncRequest;
import com.vibematch.dto.youtube.YoutubeChannelSyncResponse;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class YoutubeChannelSyncServiceTest {

    private static final Clock CLOCK =
            Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);

    @Test
    void syncUsesConfiguredSearchDepthAndPersistsEveryQualifyingShort() {
        YoutubeApiProperties properties = properties(10);
        RecordingYoutubeClient youtubeClient = new RecordingYoutubeClient(List.of(
                video("newer-short", "Newer #shorts", 30, "2026-01-02T00:00:00Z"),
                video("long-video", "Long video", 240, "2026-01-01T12:00:00Z"),
                video("older-short", "Older #shorts", 20, "2026-01-01T00:00:00Z")));
        RecordingPersistence persistence = new RecordingPersistence();
        YoutubeChannelSyncService service = new YoutubeChannelSyncService(
                youtubeClient,
                new YoutubeShortClassifier(),
                persistence,
                properties,
                CLOCK);

        YoutubeChannelSyncResponse response = service.sync(
                new YoutubeChannelSyncRequest("@creator", null, "Creator", null));

        assertEquals(10, youtubeClient.lastMaxUploads);
        assertEquals(3, response.uploadsScanned());
        assertEquals(2, persistence.lastClassifiedCount);
        assertEquals(
                List.of("older-short", "newer-short"),
                persistence.lastClassifiedVideoIds);
    }

    @Test
    void syncOrdersQualifyingShortsOldestToNewestRegardlessOfConfidence() {
        YoutubeApiProperties properties = properties(10);
        RecordingYoutubeClient youtubeClient = new RecordingYoutubeClient(List.of(
                video("newest-long", "Long video", 240, "2026-01-03T00:00:00Z"),
                video("newest-short", "Recent clip", 30, "2026-01-02T00:00:00Z"),
                video("older-explicit-short", "Older clip #shorts", 20, "2026-01-01T00:00:00Z")));
        RecordingPersistence persistence = new RecordingPersistence();
        YoutubeChannelSyncService service = new YoutubeChannelSyncService(
                youtubeClient,
                new YoutubeShortClassifier(),
                persistence,
                properties,
                CLOCK);

        service.sync(new YoutubeChannelSyncRequest("@creator", null, "Creator", null));

        assertEquals(2, persistence.lastClassifiedCount);
        assertEquals(
                List.of("older-explicit-short", "newest-short"),
                persistence.lastClassifiedVideoIds);
    }

    @Test
    void syncDoesNotApplyASecondTenCandidateCap() {
        List<YoutubeVideoSnapshot> videos = java.util.stream.IntStream.range(0, 12)
                .mapToObj(index -> video(
                        "short-" + index,
                        "Short " + index + " #shorts",
                        30,
                        CLOCK.instant().minusSeconds(index).toString()))
                .toList();
        RecordingYoutubeClient youtubeClient = new RecordingYoutubeClient(videos);
        RecordingPersistence persistence = new RecordingPersistence();
        YoutubeChannelSyncService service = new YoutubeChannelSyncService(
                youtubeClient,
                new YoutubeShortClassifier(),
                persistence,
                properties(10),
                CLOCK);

        service.sync(new YoutubeChannelSyncRequest("@creator", null, "Creator", 12));

        assertEquals(12, youtubeClient.lastMaxUploads);
        assertEquals(12, persistence.lastClassifiedCount);
    }

    @Test
    void syncPersistsAccountMetadataWithoutCandidateWhenNoShortIsFound() {
        RecordingYoutubeClient youtubeClient = new RecordingYoutubeClient(List.of(
                video("long-video", "Long video", 300, "2026-01-01T00:00:00Z")));
        RecordingPersistence persistence = new RecordingPersistence();
        YoutubeChannelSyncService service = new YoutubeChannelSyncService(
                youtubeClient,
                new YoutubeShortClassifier(),
                persistence,
                properties(10),
                CLOCK);

        YoutubeChannelSyncResponse response = service.sync(
                new YoutubeChannelSyncRequest("@creator", null, "Creator", null));

        assertEquals(0, persistence.lastClassifiedCount);
        assertTrue(response.latestShortCandidate() == null);
    }

    @Test
    void syncAllowsPerRequestVideoLimitOverride() {
        YoutubeApiProperties properties = properties(1);
        RecordingYoutubeClient youtubeClient = new RecordingYoutubeClient();
        YoutubeChannelSyncService service = new YoutubeChannelSyncService(
                youtubeClient,
                new YoutubeShortClassifier(),
                new RecordingPersistence(),
                properties,
                CLOCK);

        service.sync(new YoutubeChannelSyncRequest("@creator", null, "Creator", 7));

        assertEquals(7, youtubeClient.lastMaxUploads);
    }

    @Test
    void syncRejectsInvalidPerRequestVideoLimit() {
        YoutubeApiProperties properties = properties(1);
        YoutubeChannelSyncService service = new YoutubeChannelSyncService(
                new RecordingYoutubeClient(),
                new YoutubeShortClassifier(),
                new RecordingPersistence(),
                properties,
                CLOCK);

        assertThrows(
                IllegalArgumentException.class,
                () -> service.sync(new YoutubeChannelSyncRequest("@creator", null, "Creator", 101)));
    }

    private YoutubeApiProperties properties(int maxUploadsPerSync) {
        YoutubeApiProperties properties = new YoutubeApiProperties();
        properties.setApiKey("test-key");
        properties.setBaseUrl("https://youtube.test");
        properties.setMaxUploadsPerSync(maxUploadsPerSync);
        return properties;
    }

    private static class RecordingYoutubeClient extends YoutubeDataApiClient {
        private int lastMaxUploads;
        private final List<YoutubeVideoSnapshot> videos;

        RecordingYoutubeClient() {
            this(List.of(video(
                    "video-id",
                    "Latest Short #shorts",
                    30,
                    "2026-01-01T00:00:00Z")));
        }

        RecordingYoutubeClient(List<YoutubeVideoSnapshot> videos) {
            super(RestClient.builder(), new YoutubeApiProperties());
            this.videos = videos;
        }

        @Override
        public YoutubeChannelScan scanChannel(String handle, int maxUploads) {
            this.lastMaxUploads = maxUploads;
            return new YoutubeChannelScan(
                    new YoutubeChannelSnapshot(
                            "UC-test-channel",
                            "Creator",
                            "@creator",
                            "https://img.test/channel.jpg",
                            "UU-test",
                            1000L,
                            false,
                            10_000L,
                            1L),
                    videos);
        }
    }

    private static YoutubeVideoSnapshot video(
            String id,
            String title,
            long durationSeconds,
            String publishedAt) {
        return new YoutubeVideoSnapshot(
                id,
                title,
                "",
                List.of(),
                "https://img.test/" + id + ".jpg",
                Instant.parse(publishedAt),
                durationSeconds,
                100L,
                10L,
                2L,
                "public",
                "none");
    }

    private static class RecordingPersistence extends YoutubeChannelSyncPersistenceService {
        private int lastClassifiedCount;
        private List<String> lastClassifiedVideoIds = List.of();

        RecordingPersistence() {
            super(null, null, null, null);
        }

        @Override
        public YoutubeChannelSyncResponse persist(
                YoutubeChannelSyncRequest request,
                String normalizedHandle,
                YoutubeChannelScan scan,
                List<ClassifiedYoutubeVideo> classifiedVideos,
                Instant syncedAt) {
            this.lastClassifiedCount = classifiedVideos.size();
            this.lastClassifiedVideoIds = classifiedVideos.stream()
                    .map(item -> item.video().videoId())
                    .toList();
            return new YoutubeChannelSyncResponse(
                    UUID.randomUUID(),
                    UUID.randomUUID(),
                    scan.channel().channelId(),
                    "@" + normalizedHandle,
                    scan.channel().title(),
                    scan.channel().subscriberCount(),
                    scan.channel().subscriberCountHidden(),
                    scan.videos().size(),
                    classifiedVideos.size(),
                    0,
                    classifiedVideos.size(),
                    0,
                    0,
                    syncedAt,
                    null,
                    List.of());
        }
    }
}
