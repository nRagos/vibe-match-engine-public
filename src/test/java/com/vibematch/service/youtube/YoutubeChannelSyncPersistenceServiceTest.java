package com.vibematch.service.youtube;

import com.vibematch.dto.youtube.YoutubeChannelSyncRequest;
import com.vibematch.dto.youtube.YoutubeChannelSyncResponse;
import com.vibematch.model.Creator;
import com.vibematch.model.enums.YoutubeShortConfidence;
import com.vibematch.repository.CreatorRepository;
import com.vibematch.repository.YoutubeAccountRepository;
import com.vibematch.repository.YoutubeShortCandidateRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.TestPropertySource;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

@DataJpaTest
@TestPropertySource(properties = {
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.flyway.enabled=false"
})
class YoutubeChannelSyncPersistenceServiceTest {

    private static final Instant NOW = Instant.parse("2026-01-10T00:00:00Z");

    @Autowired
    private CreatorRepository creatorRepository;

    @Autowired
    private YoutubeAccountRepository youtubeAccountRepository;

    @Autowired
    private YoutubeShortCandidateRepository candidateRepository;

    private YoutubeChannelSyncPersistenceService service;

    @BeforeEach
    void setUp() {
        service = new YoutubeChannelSyncPersistenceService(
                creatorRepository,
                youtubeAccountRepository,
                candidateRepository);
    }

    @Test
    void createsThenReusesCreatorChannelAndOneCandidate() {
        YoutubeChannelSyncRequest request =
                new YoutubeChannelSyncRequest("@creator", null, "Creator", 10);

        YoutubeChannelSyncResponse first = service.persist(
                request,
                "creator",
                scan("UC-one", "@creator", "video-one"),
                List.of(classified("video-one")),
                NOW);
        YoutubeChannelSyncResponse second = service.persist(
                request,
                "creator",
                scan("UC-one", "@creator", "video-one"),
                List.of(classified("video-one")),
                NOW.plusSeconds(60));

        assertNotNull(first.latestShortCandidate());
        assertEquals(first.creatorId(), second.creatorId());
        assertEquals(first.youtubeAccountId(), second.youtubeAccountId());
        assertEquals(first.latestShortCandidate().id(), second.latestShortCandidate().id());
        assertEquals(1, first.candidatesInserted());
        assertEquals(1, second.candidatesUpdated());
        assertEquals(1, creatorRepository.count());
        assertEquals(1, candidateRepository.count());
    }

    @Test
    void attachesNewChannelToSelectedCreatorAndRejectsDifferentOwner() {
        Creator selected = creatorRepository.save(Creator.builder()
                .name("Selected Creator")
                .createdAt(NOW)
                .updatedAt(NOW)
                .build());
        YoutubeChannelSyncRequest attachRequest = new YoutubeChannelSyncRequest(
                "@selected",
                selected.getId(),
                null,
                10);

        YoutubeChannelSyncResponse attached = service.persist(
                attachRequest,
                "selected",
                scan("UC-selected", "@selected", "video-selected"),
                List.of(classified("video-selected")),
                NOW);

        assertEquals(selected.getId(), attached.creatorId());

        Creator other = creatorRepository.save(Creator.builder()
                .name("Other Creator")
                .createdAt(NOW)
                .updatedAt(NOW)
                .build());
        YoutubeChannelSyncRequest conflictingRequest = new YoutubeChannelSyncRequest(
                "@selected",
                other.getId(),
                null,
                10);

        assertThrows(
                YoutubeConflictException.class,
                () -> service.persist(
                        conflictingRequest,
                        "selected",
                        scan("UC-selected", "@selected", "video-selected"),
                        List.of(classified("video-selected")),
                        NOW.plusSeconds(60)));
    }

    @Test
    void persistsChannelMetadataWhenNoShortIsFound() {
        YoutubeChannelSyncResponse response = service.persist(
                new YoutubeChannelSyncRequest("@creator", null, "Creator", 10),
                "creator",
                scan("UC-empty", "@creator", "long-video"),
                List.of(),
                NOW);

        assertNull(response.latestShortCandidate());
        assertEquals(1, creatorRepository.count());
        assertEquals(1, youtubeAccountRepository.count());
        assertEquals(0, candidateRepository.count());
    }

    private YoutubeChannelScan scan(String channelId, String handle, String videoId) {
        YoutubeChannelSnapshot channel = new YoutubeChannelSnapshot(
                channelId,
                "Channel " + handle,
                handle,
                "https://img.test/channel.jpg",
                "UU-" + channelId,
                1000L,
                false,
                10_000L,
                20L);
        return new YoutubeChannelScan(channel, List.of(video(videoId)));
    }

    private ClassifiedYoutubeVideo classified(String videoId) {
        return new ClassifiedYoutubeVideo(
                video(videoId),
                new YoutubeShortClassification(
                        YoutubeShortConfidence.HIGH,
                        "Explicit Shorts marker."));
    }

    private YoutubeVideoSnapshot video(String videoId) {
        return new YoutubeVideoSnapshot(
                videoId,
                "Short #shorts",
                "Description",
                List.of("shorts"),
                "https://img.test/" + videoId + ".jpg",
                NOW.minusSeconds(60),
                30,
                100L,
                10L,
                2L,
                "public",
                "none");
    }
}
