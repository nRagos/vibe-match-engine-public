package com.vibematch.repository;

import com.vibematch.model.Creator;
import com.vibematch.model.YoutubeAccount;
import com.vibematch.model.YoutubeShortCandidate;
import com.vibematch.model.enums.YoutubeAnalysisState;
import com.vibematch.model.enums.YoutubeShortConfidence;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.TestPropertySource;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DataJpaTest
@TestPropertySource(properties = {
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.flyway.enabled=false"
})
class YoutubeShortCandidateRepositoryTest {

    @Autowired
    private CreatorRepository creatorRepository;

    @Autowired
    private YoutubeShortCandidateRepository candidateRepository;

    @Test
    void persistsYoutubeSubtypeAndClaimsCandidateExactlyOnce() {
        Creator creator = Creator.builder().name("Creator").build();
        YoutubeAccount account = new YoutubeAccount("@creator", 1000L, BigDecimal.ZERO, false);
        account.setChannelId("UC-test");
        account.setApiManaged(true);
        creator.addSocialMediaAccount(account);
        creatorRepository.saveAndFlush(creator);

        YoutubeShortCandidate candidate = new YoutubeShortCandidate();
        candidate.setYoutubeVideoId("video-id");
        candidate.setYoutubeAccount(account);
        candidate.setTitle("Short");
        candidate.setDescription("");
        candidate.setPublishedAt(Instant.parse("2026-01-01T00:00:00Z"));
        candidate.setDurationSeconds(30);
        candidate.setWatchUrl("https://www.youtube.com/watch?v=video-id");
        candidate.setConfidence(YoutubeShortConfidence.HIGH);
        candidate.setClassificationReason("test");
        candidate.setFetchedAt(Instant.now());
        candidateRepository.saveAndFlush(candidate);

        int firstClaim = candidateRepository.claimForAnalysis(
                candidate.getId(),
                YoutubeAnalysisState.ANALYSING,
                List.of(YoutubeAnalysisState.PENDING, YoutubeAnalysisState.FAILED),
                Instant.now());
        int secondClaim = candidateRepository.claimForAnalysis(
                candidate.getId(),
                YoutubeAnalysisState.ANALYSING,
                List.of(YoutubeAnalysisState.PENDING, YoutubeAnalysisState.FAILED),
                Instant.now());

        assertEquals(1, firstClaim);
        assertEquals(0, secondClaim);
        assertTrue(candidateRepository.findDetailedById(candidate.getId()).isPresent());
    }
}
