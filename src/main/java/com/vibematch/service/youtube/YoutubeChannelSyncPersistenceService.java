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
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class YoutubeChannelSyncPersistenceService {

    private final CreatorRepository creatorRepository;
    private final YoutubeAccountRepository youtubeAccountRepository;
    private final YoutubeShortCandidateRepository candidateRepository;

    public YoutubeChannelSyncPersistenceService(
            CreatorRepository creatorRepository,
            YoutubeAccountRepository youtubeAccountRepository,
            YoutubeShortCandidateRepository candidateRepository) {
        this.creatorRepository = creatorRepository;
        this.youtubeAccountRepository = youtubeAccountRepository;
        this.candidateRepository = candidateRepository;
    }

    @Transactional
    public YoutubeChannelSyncResponse persist(
            YoutubeChannelSyncRequest request,
            String normalizedHandle,
            YoutubeChannelScan scan,
            List<ClassifiedYoutubeVideo> classifiedVideos,
            Instant syncedAt) {

        YoutubeAccount account = resolveAccount(request, normalizedHandle, scan.channel(), syncedAt);
        account.setUsername(canonicalHandle(scan.channel(), normalizedHandle));
        account.setAccountUrl("https://www.youtube.com/channel/" + scan.channel().channelId());
        account.setChannelId(scan.channel().channelId());
        account.setFollowerCount(scan.channel().subscriberCountHidden()
                ? 0L
                : scan.channel().subscriberCount());
        account.setSubscriberCountHidden(scan.channel().subscriberCountHidden());
        account.setApiManaged(true);
        account.setEngagementRate(calculateEngagementRate(classifiedVideos));
        account.setLastSyncedAt(syncedAt);
        youtubeAccountRepository.save(account);

        // yt hands us the channel pic in the snippet and we were binning it.
        // linking straight to their cdn, not copying it - changes when they change theirs
        Creator creator = account.getCreator();
        if (StringUtils.hasText(scan.channel().thumbnailUrl())) {
            creator.setProfileImageUrl(scan.channel().thumbnailUrl());
            creatorRepository.save(creator);
        }

        List<String> videoIds = classifiedVideos.stream()
                .map(classified -> classified.video().videoId())
                .toList();
        Map<String, YoutubeShortCandidate> existingByVideoId = new HashMap<>();
        candidateRepository.findAllByYoutubeVideoIdIn(videoIds)
                .forEach(candidate -> existingByVideoId.put(candidate.getYoutubeVideoId(), candidate));

        int inserted = 0;
        int updated = 0;
        YoutubeShortCandidate latestShortCandidate = null;
        for (ClassifiedYoutubeVideo classified : classifiedVideos) {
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
        }

        Map<YoutubeShortConfidence, Long> counts = classifiedVideos.stream()
                .collect(java.util.stream.Collectors.groupingBy(
                        item -> item.classification().confidence(),
                        java.util.stream.Collectors.counting()));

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
                toLatestShortResponse(latestShortCandidate));
    }

    private YoutubeLatestShortCandidateResponse toLatestShortResponse(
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
                candidate.getAnalysisState());
    }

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

    private long saturatedAdd(long left, long right) {
        try {
            return Math.addExact(left, right);
        } catch (ArithmeticException ex) {
            return Long.MAX_VALUE;
        }
    }

    private String canonicalHandle(YoutubeChannelSnapshot channel, String fallbackHandle) {
        if (StringUtils.hasText(channel.customUrl())) {
            return channel.customUrl().startsWith("@")
                    ? channel.customUrl()
                    : "@" + channel.customUrl();
        }
        return "@" + fallbackHandle;
    }
}
