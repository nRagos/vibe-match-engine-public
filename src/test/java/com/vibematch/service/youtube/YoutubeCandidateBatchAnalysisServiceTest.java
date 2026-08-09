package com.vibematch.service.youtube;

import com.vibematch.dto.gemini.PlutchikScores;
import com.vibematch.dto.youtube.YoutubeAnalysisResponse;
import com.vibematch.dto.youtube.YoutubeBatchAnalysisResponse;
import com.vibematch.model.Creator;
import com.vibematch.model.YoutubeAccount;
import com.vibematch.model.YoutubeShortCandidate;
import com.vibematch.model.enums.YoutubeAnalysisState;
import com.vibematch.repository.YoutubeShortCandidateRepository;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class YoutubeCandidateBatchAnalysisServiceTest {

    @Test
    void analysesEveryCandidateSequentiallyFromOldestToNewest() {
        YoutubeAccount account = account();
        YoutubeShortCandidate oldest = candidate(
                account,
                "oldest",
                "2026-01-01T00:00:00Z");
        YoutubeShortCandidate middle = candidate(
                account,
                "middle",
                "2026-01-02T00:00:00Z");
        YoutubeShortCandidate newest = candidate(
                account,
                "newest",
                "2026-01-03T00:00:00Z");
        YoutubeShortCandidateRepository repository = mock(YoutubeShortCandidateRepository.class);
        when(repository.findForBatchAnalysis(any()))
                .thenReturn(List.of(newest, oldest, middle));
        RecordingCandidateAnalysisService analysisService =
                new RecordingCandidateAnalysisService(null);
        YoutubeCandidateBatchAnalysisService service =
                service(repository, analysisService);

        YoutubeBatchAnalysisResponse response = service.analyse(
                List.of(newest.getId(), oldest.getId(), middle.getId()));

        assertEquals(
                List.of(oldest.getId(), middle.getId(), newest.getId()),
                analysisService.analysedIds);
        assertEquals(3, response.candidateCount());
        assertEquals(newest.getId(), response.latestAnalysis().candidateId());
        assertEquals(
                analysisService.analysedIds,
                response.analyses().stream()
                        .map(YoutubeAnalysisResponse::candidateId)
                        .toList());
    }

    @Test
    void stopsBeforeNewerCandidatesWhenAnOlderAnalysisFails() {
        YoutubeAccount account = account();
        YoutubeShortCandidate oldest = candidate(
                account,
                "oldest",
                "2026-01-01T00:00:00Z");
        YoutubeShortCandidate middle = candidate(
                account,
                "middle",
                "2026-01-02T00:00:00Z");
        YoutubeShortCandidate newest = candidate(
                account,
                "newest",
                "2026-01-03T00:00:00Z");
        YoutubeShortCandidateRepository repository = mock(YoutubeShortCandidateRepository.class);
        when(repository.findForBatchAnalysis(any()))
                .thenReturn(List.of(middle, newest, oldest));
        RuntimeException failure = new RuntimeException("provider unavailable");
        RecordingCandidateAnalysisService analysisService =
                new RecordingCandidateAnalysisService(middle.getId(), failure);
        YoutubeCandidateBatchAnalysisService service =
                service(repository, analysisService);

        RuntimeException thrown = assertThrows(
                RuntimeException.class,
                () -> service.analyse(List.of(oldest.getId(), middle.getId(), newest.getId())));

        assertSame(failure, thrown);
        assertEquals(
                List.of(oldest.getId(), middle.getId()),
                analysisService.analysedIds);
    }

    @Test
    void rebuildsCompletedYoutubeOnlyPrefixWhenALaterAnalysisFails() {
        YoutubeAccount account = account();
        account.getCreator().setAnalysedContentCount(0);
        YoutubeShortCandidate oldest = candidate(
                account,
                "oldest",
                "2026-01-01T00:00:00Z");
        YoutubeShortCandidate newest = candidate(
                account,
                "newest",
                "2026-01-02T00:00:00Z");
        YoutubeShortCandidateRepository repository = mock(YoutubeShortCandidateRepository.class);
        when(repository.findForBatchAnalysis(any()))
                .thenReturn(List.of(newest, oldest));
        when(repository.findAnalysedForProfileRebuild(any(), any()))
                .thenReturn(List.of());
        RuntimeException failure = new RuntimeException("provider unavailable");
        RecordingCandidateAnalysisService analysisService =
                new RecordingCandidateAnalysisService(newest.getId(), failure);
        YoutubeCreatorProfileRebuildService rebuildService =
                mock(YoutubeCreatorProfileRebuildService.class);
        YoutubeCandidateBatchAnalysisService service =
                new YoutubeCandidateBatchAnalysisService(
                        repository,
                        analysisService,
                        rebuildService,
                        new YoutubeCreatorAnalysisLockRegistry());

        RuntimeException thrown = assertThrows(
                RuntimeException.class,
                () -> service.analyse(List.of(newest.getId(), oldest.getId())));

        assertSame(failure, thrown);
        assertEquals(
                List.of(oldest.getId(), newest.getId()),
                analysisService.analysedIds);
        verify(rebuildService).rebuildYoutubeOnlyProfile(account.getCreator().getId());
    }

    @Test
    void rebuildsYoutubeOnlyProfileWhenLegacyAnalysisAlreadyContainsTheNewestShort() {
        YoutubeAccount account = account();
        YoutubeShortCandidate oldest = candidate(
                account,
                "oldest",
                "2026-01-01T00:00:00Z");
        YoutubeShortCandidate newest = candidate(
                account,
                "newest",
                "2026-01-02T00:00:00Z");
        newest.setAnalysisState(YoutubeAnalysisState.ANALYSED);
        YoutubeShortCandidateRepository repository = mock(YoutubeShortCandidateRepository.class);
        when(repository.findForBatchAnalysis(any()))
                .thenReturn(List.of(newest, oldest));
        when(repository.findAnalysedForProfileRebuild(any(), any()))
                .thenReturn(List.of(newest));
        RecordingCandidateAnalysisService analysisService =
                new RecordingCandidateAnalysisService(null);
        YoutubeCreatorProfileRebuildService rebuildService =
                mock(YoutubeCreatorProfileRebuildService.class);
        YoutubeCandidateBatchAnalysisService service =
                new YoutubeCandidateBatchAnalysisService(
                        repository,
                        analysisService,
                        rebuildService,
                        new YoutubeCreatorAnalysisLockRegistry());

        YoutubeBatchAnalysisResponse result = service.analyse(
                List.of(newest.getId(), oldest.getId()));

        assertEquals(newest.getId(), result.latestAnalysis().candidateId());
        assertEquals(
                List.of(oldest.getId(), newest.getId()),
                analysisService.analysedIds);
        verify(rebuildService).rebuildYoutubeOnlyProfile(account.getCreator().getId());
    }

    private YoutubeAccount account() {
        Creator creator = Creator.builder()
                .id(UUID.randomUUID())
                .name("Creator")
                .analysedContentCount(1)
                .build();
        YoutubeAccount account = new YoutubeAccount(
                "@creator",
                1_000L,
                BigDecimal.ZERO,
                false);
        account.setId(UUID.randomUUID());
        account.setCreator(creator);
        return account;
    }

    private YoutubeCandidateBatchAnalysisService service(
            YoutubeShortCandidateRepository repository,
            YoutubeCandidateAnalysisService analysisService) {
        when(repository.findAnalysedForProfileRebuild(any(), any()))
                .thenReturn(List.of());
        return new YoutubeCandidateBatchAnalysisService(
                repository,
                analysisService,
                mock(YoutubeCreatorProfileRebuildService.class),
                new YoutubeCreatorAnalysisLockRegistry());
    }

    private YoutubeShortCandidate candidate(
            YoutubeAccount account,
            String videoId,
            String publishedAt) {
        YoutubeShortCandidate candidate = new YoutubeShortCandidate();
        candidate.setId(UUID.randomUUID());
        candidate.setYoutubeAccount(account);
        candidate.setYoutubeVideoId(videoId);
        candidate.setPublishedAt(Instant.parse(publishedAt));
        return candidate;
    }

    private static YoutubeAnalysisResponse response(UUID candidateId, int analysedContentCount) {
        return new YoutubeAnalysisResponse(
                candidateId,
                YoutubeAnalysisState.ANALYSED,
                "test-model",
                "test-prompt",
                new PlutchikScores(1, 0, 0, 0, 0, 0, 0, 0),
                1.0,
                List.of(),
                List.of(),
                Instant.parse("2026-01-10T00:00:00Z"),
                UUID.randomUUID(),
                analysedContentCount,
                Map.of("joy", 1.0));
    }

    private static class RecordingCandidateAnalysisService extends YoutubeCandidateAnalysisService {
        private final UUID failOnCandidateId;
        private final RuntimeException failure;
        private final List<UUID> analysedIds = new ArrayList<>();

        RecordingCandidateAnalysisService(UUID failOnCandidateId) {
            this(failOnCandidateId, new RuntimeException("analysis failed"));
        }

        RecordingCandidateAnalysisService(
                UUID failOnCandidateId,
                RuntimeException failure) {
            super(null, null);
            this.failOnCandidateId = failOnCandidateId;
            this.failure = failure;
        }

        @Override
        public YoutubeAnalysisResponse analyse(UUID candidateId) {
            analysedIds.add(candidateId);
            if (candidateId.equals(failOnCandidateId)) {
                throw failure;
            }
            return response(candidateId);
        }

        @Override
        public YoutubeAnalysisResponse getCompletedResult(UUID candidateId) {
            return response(candidateId);
        }

        private YoutubeAnalysisResponse response(UUID candidateId) {
            return YoutubeCandidateBatchAnalysisServiceTest.response(
                    candidateId,
                    analysedIds.size());
        }
    }
}
