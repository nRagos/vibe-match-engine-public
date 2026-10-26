package com.vibematch.service.youtube;

import com.vibematch.dto.youtube.YoutubeChannelSyncRequest;
import com.vibematch.dto.youtube.YoutubeChannelSyncResponse;
import com.vibematch.dto.youtube.YoutubeLatestShortCandidateResponse;
import com.vibematch.model.Creator;
import com.vibematch.model.YoutubeAccount;
import com.vibematch.model.YoutubeShortCandidate;
import com.vibematch.model.enums.YoutubeShortConfidence;
import com.vibematch.repository.CreatorRepository;
import com.vibematch.repository.YoutubeAccountRepository;
import com.vibematch.repository.YoutubeShortCandidateRepository;
import com.vibematch.service.CreatorFilterService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Persists one completed YouTube channel scan as account and Shorts-candidate data.
 * <p>
 * The transaction resolves or creates the owning creator/account, refreshes
 * provider-managed metadata, and upserts candidates by stable YouTube video ID.
 * Candidate responses are returned oldest to newest so callers can pass the same
 * order into the analysis workflow.
 * </p>
 *
 * @author Gabriel Chetty
 * @version 2.0
 * @since 2026-08-09
 */
@Service
public class YoutubeChannelSyncPersistenceService {

    private final CreatorRepository creatorRepository;
    private final YoutubeAccountRepository youtubeAccountRepository;
    private final YoutubeShortCandidateRepository candidateRepository;
    private final CreatorFilterService filterService;

    /**
     * Creates the channel-sync persistence service.
     *
     * @param creatorRepository creator identity and profile-image storage
     * @param youtubeAccountRepository linked YouTube account storage
     * @param candidateRepository Shorts discovery and analysis storage
     * @param filterService invalidates keyword candidates after metadata changes
     */
    public YoutubeChannelSyncPersistenceService(
            CreatorRepository creatorRepository,
            YoutubeAccountRepository youtubeAccountRepository,
            YoutubeShortCandidateRepository candidateRepository,
            CreatorFilterService filterService) {
        this.creatorRepository = creatorRepository;
        this.youtubeAccountRepository = youtubeAccountRepository;
        this.candidateRepository = candidateRepository;
        this.filterService = filterService;
    }

    /**
     * Applies a provider scan to the local creator, account, and candidate records.
     *
     * @param request original sync request controlling creator linkage
     * @param normalizedHandle validated handle used for provider lookup
     * @param scan channel and upload metadata returned by YouTube
     * @param classifiedVideos uploads accepted by the Shorts classifier
     * @param syncedAt timestamp shared by all rows updated in this sync
     * @return aggregate sync counts and chronological candidate summaries
     * @throws YoutubeConflictException if a channel or video belongs to another creator/account
     */
    @Transactional
    public YoutubeChannelSyncResponse persist(
            YoutubeChannelSyncRequest request,
            String normalizedHandle,
            YoutubeChannelScan scan,
            List<ClassifiedYoutubeVideo> classifiedVideos,
            Instant syncedAt) {

        List<ClassifiedYoutubeVideo> chronologicalVideos = classifiedVideos.stream()
                .sorted(Comparator
                        .comparing((ClassifiedYoutubeVideo item) -> item.video().publishedAt())
                .thenComparing(item -> item.video().videoId()))
                .toList();

        YoutubeAccount account = resolveAccount(request, normalizedHandle, scan.channel(), syncedAt);
        account.setUsername(canonicalHandle(scan.channel(), normalizedHandle));
        account.setAccountUrl("https://www.youtube.com/channel/" + scan.channel().channelId());
        account.setChannelId(scan.channel().channelId());
        account.setFollowerCount(scan.channel().subscriberCountHidden()
                ? 0L
                : scan.channel().subscriberCount());
        account.setSubscriberCountHidden(scan.channel().subscriberCountHidden());
        account.setApiManaged(true);
        account.setEngagementRate(calculateEngagementRate(chronologicalVideos));
        account.setLastSyncedAt(syncedAt);
        youtubeAccountRepository.save(account);

        // Keep the provider-hosted image URL rather than copying the asset. A later sync
        // naturally follows a creator's channel-image changes.
        Creator creator = account.getCreator();
        if (StringUtils.hasText(scan.channel().thumbnailUrl())) {
            creator.setProfileImageUrl(scan.channel().thumbnailUrl());
            creatorRepository.save(creator);
        }

        List<String> videoIds = chronologicalVideos.stream()
                .map(classified -> classified.video().videoId())
                .toList();
        Map<String, YoutubeShortCandidate> existingByVideoId = new HashMap<>();
        candidateRepository.findAllByYoutubeVideoIdIn(videoIds)
                .forEach(candidate -> existingByVideoId.put(candidate.getYoutubeVideoId(), candidate));

        int inserted = 0;
        int updated = 0;
        YoutubeShortCandidate latestShortCandidate = null;
        List<YoutubeLatestShortCandidateResponse> shortCandidates = new ArrayList<>();
        for (ClassifiedYoutubeVideo classified : chronologicalVideos) {
            YoutubeVideoSnapshot video = classified.video();
            YoutubeShortCandidate candidate = existingByVideoId.get(video.videoId());
            if (candidate == null) {
                candidate = new YoutubeShortCandidate();
                candidate.setYoutubeVideoId(video.videoId());
                inserted++;
            } else {
                if (!candidate.getYoutubeAccount().getId().equals(account.getId())) {
                    throw new YoutubeConflictException(
                            "YouTube video is already associated with another account: " + video.videoId());
                }
                updated++;
            }

            applyMetadata(candidate, account, video, classified.classification(), syncedAt);
            candidateRepository.save(candidate);
            latestShortCandidate = candidate;
            shortCandidates.add(toShortCandidateResponse(candidate));
        }

        Map<YoutubeShortConfidence, Long> counts = chronologicalVideos.stream()
                .collect(java.util.stream.Collectors.groupingBy(
                        item -> item.classification().confidence(),
                        java.util.stream.Collectors.counting()));

        // Titles, descriptions, tags, and follower counts can all change filter eligibility.
        filterService.evictAllCachedCandidates();
        return new YoutubeChannelSyncResponse(
                account.getCreator().getId(),
                account.getId(),
                account.getChannelId(),
                account.getUsername(),
                scan.channel().title(),
                account.getFollowerCount(),
                account.isSubscriberCountHidden(),
                scan.videos().size(),
                inserted,
                updated,
                counts.getOrDefault(YoutubeShortConfidence.HIGH, 0L).intValue(),
                counts.getOrDefault(YoutubeShortConfidence.MEDIUM, 0L).intValue(),
                counts.getOrDefault(YoutubeShortConfidence.LOW, 0L).intValue(),
                syncedAt,
                toShortCandidateResponse(latestShortCandidate),
                shortCandidates);
    }

    /** Maps the compact candidate shape embedded in a channel-sync response. */
    private YoutubeLatestShortCandidateResponse toShortCandidateResponse(
            YoutubeShortCandidate candidate) {
        if (candidate == null) {
            return null;
        }
        return new YoutubeLatestShortCandidateResponse(
                candidate.getId(),
                candidate.getTitle(),
                candidate.getThumbnailUrl(),
                candidate.getWatchUrl(),
                candidate.getConfidence(),
                candidate.getAnalysisState(),
                candidate.getPublishedAt());
    }

    /**
     * Reuses an account by stable channel ID or canonical handle, otherwise links
     * a requested creator or creates a new creator and account together.
     */
    private YoutubeAccount resolveAccount(
            YoutubeChannelSyncRequest request,
            String normalizedHandle,
            YoutubeChannelSnapshot channel,
            Instant syncedAt) {

        YoutubeAccount existing = youtubeAccountRepository.findByChannelId(channel.channelId())
                .or(() -> youtubeAccountRepository.findByUsernameIgnoreCase("@" + normalizedHandle))
                .orElse(null);

        if (existing != null) {
            if (request.creatorId() != null
                    && !existing.getCreator().getId().equals(request.creatorId())) {
                throw new YoutubeConflictException(
                        "The YouTube channel is already linked to another creator.");
            }
            return existing;
        }

        Creator creator;
        if (request.creatorId() != null) {
            creator = creatorRepository.findById(request.creatorId())
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Creator not found: " + request.creatorId()));
        } else {
            String creatorName = StringUtils.hasText(request.displayName())
                    ? request.displayName().trim()
                    : "@" + normalizedHandle;
            creator = Creator.builder()
                    .name(creatorName)
                    .createdAt(syncedAt)
                    .updatedAt(syncedAt)
                    .build();
        }

        YoutubeAccount account = new YoutubeAccount(
                "@" + normalizedHandle,
                channel.subscriberCountHidden() ? 0L : channel.subscriberCount(),
                BigDecimal.ZERO,
                false);
        creator.addSocialMediaAccount(account);
        creatorRepository.save(creator);
        return account;
    }

    /** Refreshes mutable discovery metadata without overwriting stored analysis results. */
    private void applyMetadata(
            YoutubeShortCandidate candidate,
            YoutubeAccount account,
            YoutubeVideoSnapshot video,
            YoutubeShortClassification classification,
            Instant syncedAt) {
        candidate.setYoutubeAccount(account);
        candidate.setTitle(video.title());
        candidate.setDescription(video.description());
        candidate.getTags().clear();
        candidate.getTags().addAll(video.tags());
        candidate.setThumbnailUrl(video.thumbnailUrl());
        candidate.setPublishedAt(video.publishedAt());
        candidate.setDurationSeconds(video.durationSeconds());
        candidate.setViewCount(video.viewCount());
        candidate.setLikeCount(video.likeCount());
        candidate.setCommentCount(video.commentCount());
        candidate.setWatchUrl("https://www.youtube.com/watch?v=" + video.videoId());
        candidate.setConfidence(classification.confidence());
        candidate.setClassificationReason(classification.reason());
        candidate.setFetchedAt(syncedAt);
    }

    /**
     * Calculates {@code (likes + comments) / views} across medium/high-confidence
     * candidates. Missing statistics and low-confidence legacy candidates do not
     * distort the account rate; the persisted value is capped at {@code 1.0000}.
     */
    private BigDecimal calculateEngagementRate(Collection<ClassifiedYoutubeVideo> classifiedVideos) {
        long views = 0L;
        long engagements = 0L;

        for (ClassifiedYoutubeVideo classified : classifiedVideos) {
            if (classified.classification().confidence() == YoutubeShortConfidence.LOW) {
                continue;
            }
            YoutubeVideoSnapshot video = classified.video();
            if (video.viewCount() == null || video.viewCount() <= 0 || video.likeCount() == null) {
                continue;
            }
            views = saturatedAdd(views, video.viewCount());
            engagements = saturatedAdd(
                    engagements,
                    saturatedAdd(video.likeCount(), video.commentCount() == null ? 0L : video.commentCount()));
        }

        if (views == 0L) {
            return BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        }

        BigDecimal rate = BigDecimal.valueOf(engagements)
                .divide(BigDecimal.valueOf(views), 8, RoundingMode.HALF_UP)
                .min(BigDecimal.ONE);
        return rate.setScale(4, RoundingMode.HALF_UP);
    }

    /** Adds provider counters without allowing an overflow to wrap negative. */
    private long saturatedAdd(long left, long right) {
        try {
            return Math.addExact(left, right);
        } catch (ArithmeticException ex) {
            return Long.MAX_VALUE;
        }
    }

    /** Prefers YouTube's canonical custom URL while retaining the validated fallback. */
    private String canonicalHandle(YoutubeChannelSnapshot channel, String fallbackHandle) {
        if (StringUtils.hasText(channel.customUrl())) {
            return channel.customUrl().startsWith("@")
                    ? channel.customUrl()
                    : "@" + channel.customUrl();
        }
        return "@" + fallbackHandle;
    }
}
