package com.vibematch.repository;

import com.vibematch.model.YoutubeShortCandidate;
import com.vibematch.model.enums.YoutubeAnalysisState;
import com.vibematch.model.enums.YoutubeShortConfidence;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface YoutubeShortCandidateRepository extends JpaRepository<YoutubeShortCandidate, UUID> {

    Optional<YoutubeShortCandidate> findByYoutubeVideoId(String youtubeVideoId);

    List<YoutubeShortCandidate> findAllByYoutubeVideoIdIn(Collection<String> youtubeVideoIds);

    Page<YoutubeShortCandidate> findByYoutubeAccountIdAndConfidenceIn(
            UUID youtubeAccountId,
            Collection<YoutubeShortConfidence> confidences,
            Pageable pageable);

    @EntityGraph(attributePaths = {
            "youtubeAccount",
            "youtubeAccount.creator",
            "youtubeAccount.creator.emotionalProfile",
            "youtubeAccount.creator.emotionalProfile.emotions"
    })
    @Query("SELECT c FROM YoutubeShortCandidate c WHERE c.id = :id")
    Optional<YoutubeShortCandidate> findDetailedById(@Param("id") UUID id);

    // creator profile page: their analysed shorts, newest first
    @Query("""
            SELECT c FROM YoutubeShortCandidate c
            WHERE c.youtubeAccount.creator.id = :creatorId
              AND c.analysisState = :state
            ORDER BY c.publishedAt DESC
            """)
    List<YoutubeShortCandidate> findAnalysedByCreatorId(
            @Param("creatorId") UUID creatorId,
            @Param("state") YoutubeAnalysisState state,
            Pageable pageable);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE YoutubeShortCandidate c
            SET c.analysisState = :analysing,
                c.analysisStartedAt = :startedAt,
                c.failureDetails = null
            WHERE c.id = :id
              AND c.analysisState IN :eligibleStates
            """)
    int claimForAnalysis(
            @Param("id") UUID id,
            @Param("analysing") YoutubeAnalysisState analysing,
            @Param("eligibleStates") Collection<YoutubeAnalysisState> eligibleStates,
            @Param("startedAt") Instant startedAt);
}
