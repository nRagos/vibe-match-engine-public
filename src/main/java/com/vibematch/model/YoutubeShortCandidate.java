package com.vibematch.model;

import com.vibematch.model.enums.YoutubeAnalysisState;
import com.vibematch.model.enums.YoutubeShortConfidence;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(
        name = "youtube_short_candidates",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_youtube_short_candidate_video",
                columnNames = "youtube_video_id"),
        indexes = {
                @Index(name = "idx_youtube_short_account_published", columnList = "youtube_account_id,published_at"),
                @Index(name = "idx_youtube_short_confidence", columnList = "confidence"),
                @Index(name = "idx_youtube_short_state", columnList = "analysis_state")
        })
@Getter
@Setter
@NoArgsConstructor
public class YoutubeShortCandidate {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Version
    private long version;

    @Column(name = "youtube_video_id", nullable = false, length = 32)
    private String youtubeVideoId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "youtube_account_id", nullable = false)
    private YoutubeAccount youtubeAccount;

    @Column(nullable = false, length = 500)
    private String title;

    @Column(length = 5000)
    private String description;

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(
            name = "youtube_short_candidate_tags",
            joinColumns = @JoinColumn(name = "candidate_id"))
    @Column(name = "tag", length = 255)
    private List<String> tags = new ArrayList<>();

    @Column(length = 1000)
    private String thumbnailUrl;

    @Column(nullable = false)
    private Instant publishedAt;

    @Column(nullable = false)
    private long durationSeconds;

    private Long viewCount;
    private Long likeCount;
    private Long commentCount;

    @Column(nullable = false, length = 500)
    private String watchUrl;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private YoutubeShortConfidence confidence;

    @Column(nullable = false, length = 500)
    private String classificationReason;

    @Column(nullable = false)
    private Instant fetchedAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private YoutubeAnalysisState analysisState = YoutubeAnalysisState.PENDING;

    private Instant analysisStartedAt;
    private Instant analysedAt;

    @Column(length = 100)
    private String analysisModel;

    @Column(length = 100)
    private String promptVersion;

    private Double analysisConfidence;

    private Double joy;
    private Double trust;
    private Double fear;
    private Double surprise;
    private Double sadness;
    private Double disgust;
    private Double anger;
    private Double anticipation;

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(
            name = "youtube_short_analysis_evidence",
            joinColumns = @JoinColumn(name = "candidate_id"))
    @Column(name = "evidence", length = 1000)
    private List<String> analysisEvidence = new ArrayList<>();

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(
            name = "youtube_short_analysis_warnings",
            joinColumns = @JoinColumn(name = "candidate_id"))
    @Column(name = "warning", length = 1000)
    private List<String> analysisWarnings = new ArrayList<>();

    @Column(length = 2000)
    private String failureDetails;
}
