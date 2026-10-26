package com.vibematch.service.youtube;

import com.vibematch.dto.youtube.YoutubeChannelSyncRequest;
import com.vibematch.dto.youtube.YoutubeChannelSyncResponse;
import com.vibematch.model.Creator;
import com.vibematch.model.EmotionVector;
import com.vibematch.model.EmotionalProfile;
import com.vibematch.model.YoutubeShortCandidate;
import com.vibematch.model.enums.ProfileEmotions;
import com.vibematch.model.enums.YoutubeAnalysisState;
import com.vibematch.model.enums.YoutubeShortConfidence;
import com.vibematch.repository.CreatorRepository;
import com.vibematch.repository.YoutubeAccountRepository;
import com.vibematch.repository.YoutubeShortCandidateRepository;
import com.vibematch.service.CreatorEmotionalProfileBuilder;
import com.vibematch.service.CreatorEmotionalProfileUpdater;
import com.vibematch.service.CreatorFilterService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.TestPropertySource;

import java.time.Instant;
import java.time.Clock;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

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

    @Autowired
    private EntityManager entityManager;

    private YoutubeChannelSyncPersistenceService service;
    private CreatorFilterService filterService;

    @BeforeEach
    void setUp() {
        filterService = mock(CreatorFilterService.class);
        service = new YoutubeChannelSyncPersistenceService(
                creatorRepository,
                youtubeAccountRepository,
                candidateRepository,
                filterService);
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
        assertEquals(1, first.shortCandidates().size());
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
        assertEquals(List.of(), response.shortCandidates());
        verify(filterService).evictAllCachedCandidates();
    }

    @Test
    void returnsEveryCandidateChronologicallyAndIdentifiesTheLatestByPublishedAt() {
        YoutubeChannelSyncResponse response = service.persist(
                new YoutubeChannelSyncRequest("@creator", null, "Creator", 10),
                "creator",
                scan("UC-many", "@creator", "newest"),
                List.of(
                        classified("newest", NOW.minusSeconds(60)),
                        classified("oldest", NOW.minusSeconds(180)),
                        classified("middle", NOW.minusSeconds(120))),
                NOW);

        assertEquals(3, response.candidatesInserted());
        assertEquals(3, candidateRepository.count());
        assertEquals(
                List.of(
                        "https://www.youtube.com/watch?v=oldest",
                        "https://www.youtube.com/watch?v=middle",
                        "https://www.youtube.com/watch?v=newest"),
                response.shortCandidates().stream()
                        .map(candidate -> candidate.watchUrl())
                        .toList());
        assertEquals(
                "https://www.youtube.com/watch?v=newest",
                response.latestShortCandidate().watchUrl());
    }

    @Test
    void rebuildsOnlyVersionedBlendedResultsInPublicationOrder() {
        YoutubeChannelSyncResponse sync = service.persist(
                new YoutubeChannelSyncRequest("@creator", null, "Creator", 10),
                "creator",
                scan("UC-rebuild", "@creator", "newest"),
                List.of(
                        classified("newest", NOW.minusSeconds(60)),
                        classified("oldest", NOW.minusSeconds(120))),
                NOW);
        Creator creator = creatorRepository.findById(sync.creatorId()).orElseThrow();
        creator.setEmotionalProfile(EmotionalProfile.builder()
                .emotionalModel(CreatorEmotionalProfileBuilder.EMOTIONAL_MODEL_VERSION)
                .emotions(new EmotionVector(.2, 0, 0, 0, 0, 0, .1, 0))
                .createdAt(NOW)
                .updatedAt(NOW)
                .build());
        creator.setAnalysedContentCount(2);
        creatorRepository.save(creator);

        YoutubeShortCandidate oldest = candidateRepository.findByYoutubeVideoId("oldest")
                .orElseThrow();
        oldest.setAnalysisState(YoutubeAnalysisState.ANALYSED);
        oldest.setJoy(1.0);
        oldest.setTrust(0.0);
        oldest.setFear(0.0);
        oldest.setSurprise(0.0);
        oldest.setSadness(0.0);
        oldest.setDisgust(0.0);
        oldest.setAnger(0.0);
        oldest.setAnticipation(0.0);
        oldest.setMappingVersion(com.vibematch.service.support.EmotionBlend.VERSION);
        oldest.setSourceSnapshot(snapshot(.6, 0));
        candidateRepository.save(oldest);

        YoutubeShortCandidate newest = candidateRepository.findByYoutubeVideoId("newest")
                .orElseThrow();
        newest.setAnalysisState(YoutubeAnalysisState.ANALYSED);
        newest.setJoy(0.0);
        newest.setTrust(0.0);
        newest.setFear(0.0);
        newest.setSurprise(0.0);
        newest.setSadness(0.0);
        newest.setDisgust(0.0);
        newest.setAnger(1.0);
        newest.setAnticipation(0.0);
        newest.setMappingVersion(com.vibematch.service.support.EmotionBlend.VERSION);
        newest.setSourceSnapshot(snapshot(0, .9));
        candidateRepository.save(newest);

        CreatorEmotionalProfileUpdater updater = new CreatorEmotionalProfileUpdater(
                new CreatorEmotionalProfileBuilder(Clock.fixed(NOW, ZoneOffset.UTC)));
        YoutubeCreatorProfileRebuildService rebuildService =
                new YoutubeCreatorProfileRebuildService(
                        candidateRepository,
                        creatorRepository,
                        updater);

        rebuildService.rebuildYoutubeOnlyProfile(sync.creatorId());
        entityManager.flush();
        entityManager.clear();

        Creator rebuiltCreator = creatorRepository
                .findByIdWithEmotionalProfile(sync.creatorId())
                .orElseThrow();
        assertEquals(2, rebuiltCreator.getAnalysedContentCount());
        assertEquals(
                .2,
                rebuiltCreator.getEmotionalProfile().getEmotions()
                        .getWeight(ProfileEmotions.JOY),
                0.0001);
        assertEquals(
                .6,
                rebuiltCreator.getEmotionalProfile().getEmotions()
                        .getWeight(ProfileEmotions.ANGER),
                0.0001);
    }

    private com.vibematch.dto.youtube.EmotionAnalysisSnapshot snapshot(double joy, double anger) {
        var scores = com.vibematch.service.support.EmotionBlend.named(new com.vibematch.dto.gemini.PlutchikScores(joy,0,0,0,0,0,anger,0));
        return new com.vibematch.dto.youtube.EmotionAnalysisSnapshot(com.vibematch.service.support.EmotionBlend.VERSION, java.util.Map.of(), scores, java.util.Map.of());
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
        return classified(videoId, NOW.minusSeconds(60));
    }

    private ClassifiedYoutubeVideo classified(String videoId, Instant publishedAt) {
        return new ClassifiedYoutubeVideo(
                video(videoId, publishedAt),
                new YoutubeShortClassification(
                        YoutubeShortConfidence.HIGH,
                        "Explicit Shorts marker."));
    }

    private YoutubeVideoSnapshot video(String videoId) {
        return video(videoId, NOW.minusSeconds(60));
    }

    private YoutubeVideoSnapshot video(String videoId, Instant publishedAt) {
        return new YoutubeVideoSnapshot(
                videoId,
                "Short #shorts",
                "Description",
                List.of("shorts"),
                "https://img.test/" + videoId + ".jpg",
                publishedAt,
                30,
                100L,
                10L,
                2L,
                "public",
                "none");
    }
}
