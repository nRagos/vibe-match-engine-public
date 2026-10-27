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

/**
 * Persistent snapshot of a YouTube upload classified as a possible Short.
 * <p>
 * Discovery metadata and the Gemini analysis lifecycle live on the same entity so a
 * synchronisation can update provider metrics without losing completed emotion results.
 * The external video identifier is unique, making repeated channel scans idempotent, while
 * nullable analysis fields distinguish content that has not yet completed analysis from
 * genuine zero-valued emotion scores.
 * </p>
 *
 * @author Gabriel Chetty
 * @version 2.0
 * @since 2026-08-09
 */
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

    /** Internal candidate identifier exposed by the creator-analysis API. */
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    /** Optimistic-lock version protecting ordinary concurrent entity updates. */
    @Version
    private long version;

    /** Retain a submitted job even if the request is interrupted before it completes. */
    @Column(name = "imentiv_audio_job_id", length = 128)
    private String imentivAudioJobId;

    /** Gabriel: resume the same paid video job after a reconnect or process restart. */
    @Column(name = "imentiv_video_job_id", length = 128)
    private String imentivVideoJobId;
    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.JSON)
    @Column(name = "imentiv_video_job_metadata")
    private com.vibematch.dto.imentiv.ImentivVideoJob imentivVideoJobMetadata;

    /** Stable YouTube video identifier used to de-duplicate repeated channel scans. */
    @Column(name = "youtube_video_id", nullable = false, length = 32)
    private String youtubeVideoId;

    /** Owning YouTube account and, transitively, the creator whose profile is updated. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "youtube_account_id", nullable = false)
    private YoutubeAccount youtubeAccount;

    /** Provider metadata retained for classification evidence and frontend display. */
    @Column(nullable = false, length = 500)
    private String title;

    /** Provider description, nullable when YouTube supplies no description. */
    @Column(length = 5000)
    private String description;

    /** Provider tags copied into a separate collection for repeatable Short classification. */
    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(
            name = "youtube_short_candidate_tags",
            joinColumns = @JoinColumn(name = "candidate_id"))
    @Column(name = "tag", length = 255)
    private List<String> tags = new ArrayList<>();

    /** Best available provider thumbnail URL, or {@code null} when no thumbnail is published. */
    @Column(length = 1000)
    private String thumbnailUrl;

    /** Publication time used to order profile updates from oldest content to newest. */
    @Column(nullable = false)
    private Instant publishedAt;

    /** Video duration used by the Short-classification rules. */
    @Column(nullable = false)
    private long durationSeconds;

    /** Provider view count, or {@code null} when the metric is unavailable. */
    private Long viewCount;

    /** Provider like count, or {@code null} when the metric is unavailable. */
    private Long likeCount;

    /** Provider comment count, or {@code null} when the metric is unavailable. */
    private Long commentCount;

    /** Canonical watch URL sent to Gemini for video analysis. */
    @Column(nullable = false, length = 500)
    private String watchUrl;

    /** Strength of the evidence that this upload is a YouTube Short. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private YoutubeShortConfidence confidence;

    /** Human-readable explanation of the rule that classified the upload. */
    @Column(nullable = false, length = 500)
    private String classificationReason;

    /** Time at which the provider snapshot was most recently fetched. */
    @Column(nullable = false)
    private Instant fetchedAt;

    /** Current state of the retryable Gemini analysis lifecycle. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private YoutubeAnalysisState analysisState = YoutubeAnalysisState.PENDING;

    /** Claim time for an in-flight analysis, or {@code null} before the first attempt. */
    private Instant analysisStartedAt;

    /** Completion time, or {@code null} until analysis reaches {@code ANALYSED}. */
    private Instant analysedAt;

    /** Gemini model recorded for reproducibility, or {@code null} before completion. */
    @Column(length = 100)
    private String analysisModel;

    /** Prompt contract version recorded for reproducibility, or {@code null} before completion. */
    @Column(length = 100)
    private String promptVersion;

    /** Provider confidence in the aggregate analysis, or {@code null} before completion. */
    private Double analysisConfidence;

    /** Normalised Plutchik joy score, or {@code null} before analysis completes. */
    private Double joy;

    /** Normalised Plutchik trust score, or {@code null} before analysis completes. */
    private Double trust;

    /** Normalised Plutchik fear score, or {@code null} before analysis completes. */
    private Double fear;

    /** Normalised Plutchik surprise score, or {@code null} before analysis completes. */
    private Double surprise;

    /** Normalised Plutchik sadness score, or {@code null} before analysis completes. */
    private Double sadness;

    /** Normalised Plutchik disgust score, or {@code null} before analysis completes. */
    private Double disgust;

    /** Normalised Plutchik anger score, or {@code null} before analysis completes. */
    private Double anger;

    /** Normalised Plutchik anticipation score, or {@code null} before analysis completes. */
    private Double anticipation;

    /** Visual observations supporting the stored emotion scores. */
    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(
            name = "youtube_short_analysis_evidence",
            joinColumns = @JoinColumn(name = "candidate_id"))
    @Column(name = "evidence", length = 1000)
    private List<String> analysisEvidence = new ArrayList<>();

    /** Non-fatal provider or media-quality warnings returned with a completed analysis. */
    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(
            name = "youtube_short_analysis_warnings",
            joinColumns = @JoinColumn(name = "candidate_id"))
    @Column(name = "warning", length = 1000)
    private List<String> analysisWarnings = new ArrayList<>();

    /** Truncated reason for the latest failed attempt, cleared when a retry is claimed. */
    @Column(length = 2000)
    private String failureDetails;

    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.JSON)
    @Column
    private com.vibematch.dto.youtube.EmotionAnalysisSnapshot sourceSnapshot;
    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.JSON)
    @Column
    private com.vibematch.dto.youtube.VideoTimeline timelineSnapshot;
    @Column(length = 80)
    private String mappingVersion;
    private java.util.UUID attemptId;
    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.JSON)
    @Column
    private com.vibematch.dto.youtube.EmotionAnalysisSnapshot previousAnalysis;
    /** Original evidence time belonging to the last complete, retained reading. */
    private Instant previousAnalysedAt;
}
