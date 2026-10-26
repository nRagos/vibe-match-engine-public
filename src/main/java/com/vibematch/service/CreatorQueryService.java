package com.vibematch.service;

import com.vibematch.dto.AudienceProfileDTO;
import com.vibematch.dto.CreatorPickerResponse;
import com.vibematch.dto.CreatorPlatformDTO;
import com.vibematch.dto.CreatorProfileDTO;
import com.vibematch.dto.EmotionalProfileDTO;
import com.vibematch.dto.youtube.PagedResponse;
import com.vibematch.model.Creator;
import com.vibematch.model.EmotionalProfile;
import com.vibematch.model.SocialMediaAccount;
import com.vibematch.model.YoutubeAccount;
import com.vibematch.model.YoutubeShortCandidate;
import com.vibematch.repository.CreatorRepository;
import com.vibematch.repository.VibeMatchScoreRepository;
import com.vibematch.repository.YoutubeShortCandidateRepository;
import org.springframework.beans.factory.annotation.Autowired;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Builds creator browse and profile responses from persisted creator data.
 * <p>
 * Evidence coverage describes the current creator profile. Campaign-specific scores
 * and their frozen explanations are supplied by the campaign-creators endpoint,
 * rather than inferred from these browse-only responses.
 * </p>
 *
 * @author Gabriel Chetty
 */
@Service
public class CreatorQueryService {

    private final CreatorRepository creatorRepository;
    private final VibeMatchScoreRepository vibeMatchScoreRepository;
    private final YoutubeShortCandidateRepository candidateRepository;
    private final CreatorFilterService creatorFilterService;
    // export-only audience insight; null leaves every creator's audienceProfile empty
    private final CreatorAudienceProfileService audienceProfileService;

    public CreatorQueryService(
            CreatorRepository creatorRepository,
            VibeMatchScoreRepository vibeMatchScoreRepository,
            YoutubeShortCandidateRepository candidateRepository,
            CreatorFilterService creatorFilterService) {
        this(creatorRepository, vibeMatchScoreRepository, candidateRepository, creatorFilterService, null);
    }

    @Autowired
    public CreatorQueryService(
            CreatorRepository creatorRepository,
            VibeMatchScoreRepository vibeMatchScoreRepository,
            YoutubeShortCandidateRepository candidateRepository,
            CreatorFilterService creatorFilterService,
            @Nullable CreatorAudienceProfileService audienceProfileService) {
        this.creatorRepository = creatorRepository;
        this.vibeMatchScoreRepository = vibeMatchScoreRepository;
        this.candidateRepository = candidateRepository;
        this.creatorFilterService = creatorFilterService;
        this.audienceProfileService = audienceProfileService;
    }

    @Transactional(readOnly = true)
    public CreatorProfileDTO get(UUID id) {
        var creator = creatorRepository.findByIdWithEmotionalProfile(id)
                .orElseThrow(() -> new IllegalArgumentException("Creator not found: " + id));
        return toBrowseResponse(creator, audienceProfileService == null ? null
                : audienceProfileService.findByCreatorIds(List.of(id)).get(id));
    }

    @Transactional(readOnly = true)
    public PagedResponse<CreatorPickerResponse> list(String query, int page, int size) {
        PageRequest pageRequest = PageRequest.of(
                Math.max(0, page),
                Math.max(1, Math.min(100, size)),
                Sort.by(Sort.Direction.ASC, "name"));

        Page<Creator> creators = StringUtils.hasText(query)
                ? creatorRepository.findByNameContainingIgnoreCase(query.trim(), pageRequest)
                : creatorRepository.findAll(pageRequest);

        return PagedResponse.from(creators.map(this::toResponse));
    }

    private CreatorPickerResponse toResponse(Creator creator) {
        YoutubeAccount youtubeAccount = creator.getSocialMediaAccounts().stream()
                .filter(YoutubeAccount.class::isInstance)
                .map(YoutubeAccount.class::cast)
                .findFirst()
                .orElse(null);

        return new CreatorPickerResponse(
                creator.getId(),
                creator.getName(),
                youtubeAccount == null ? null : youtubeAccount.getId(),
                youtubeAccount == null ? null : youtubeAccount.getUsername(),
                creator.getAnalysedContentCount(),
                com.vibematch.service.support.EmotionProfiles.isCurrent(creator.getEmotionalProfile()));
    }

    /**
     * Page of every creator in the database, full card/profile shape - for the
     * View Creators grid. Separate from {@link #list}, which stays on the thin
     * picker shape the analyse page's dropdown needs.
     */
    @Transactional(readOnly = true)
    public PagedResponse<CreatorProfileDTO> browse(String query, int page, int size) {
        // name isn't unique, so id breaks the tie - without a total order a creator can
        // show up on two pages or slip between them as you click through
        PageRequest pageRequest = PageRequest.of(
                Math.max(0, page),
                Math.max(1, Math.min(100, size)),
                Sort.by(Sort.Direction.ASC, "name").and(Sort.by(Sort.Direction.ASC, "id")));

        // findAllBy / searchByNameContaining..., not findAll - the @EntityGraph on both
        // pulls the emotional profile in the same query instead of one lookup per creator
        Page<Creator> creators = StringUtils.hasText(query)
                ? creatorRepository.searchByNameContainingIgnoreCase(query.trim(), pageRequest)
                : creatorRepository.findAllBy(pageRequest);

        // one lookup for the whole page instead of one per creator
        Map<UUID, AudienceProfileDTO> audience = audienceProfileService == null
                ? Map.of()
                : audienceProfileService.findByCreatorIds(creators.getContent().stream()
                        .map(Creator::getId)
                        .filter(Objects::nonNull)
                        .toList());
        return PagedResponse.from(creators.map(creator -> toBrowseResponse(creator, audience.get(creator.getId()))));
    }

    /**
     * Deletes a creator and everything that hangs off them.
     * <p>
     * Mirrors {@code CampaignService.deleteCampaign} - see its ordering comment for the
     * general shape. Creators have one more wrinkle than campaigns: their YouTube Shorts
     * candidates also carry a NOT NULL FK with no cascade and no mapped collection, so they
     * need explicit cleanup too, and before the creator delete rather than after (the FK
     * would otherwise block the cascaded social-account delete).
     * </p>
     *
     * @param id the creator to delete
     * @throws IllegalArgumentException if no creator exists with that id
     */
    @Transactional
    public void deleteCreator(UUID id) {
        if (!creatorRepository.existsById(id)) {
            throw new IllegalArgumentException("Creator not found: " + id);
        }

        // scores first - vibe_match_scores has a NOT NULL fk to creators with no cascade,
        // and Creator has no collection mapping them, the same trap deleteCampaign
        // documents for campaigns
        vibeMatchScoreRepository.deleteByCreatorId(id);

        // candidates next, loaded and removed one at a time rather than a bulk delete - see
        // YoutubeShortCandidateRepository.findAllByYoutubeAccount_Creator_Id for why a bulk
        // DELETE would fail against the candidates' own @ElementCollection side tables
        List<YoutubeShortCandidate> candidates = candidateRepository.findAllByYoutubeAccount_Creator_Id(id);
        candidateRepository.deleteAll(candidates);

        // the rest (social accounts, emotional profile, emotion vector, arc, segments,
        // element collections) cascade off the entity mappings
        creatorRepository.deleteById(id);

        // a deleted creator could be sitting in any campaign's cached filter candidates,
        // not just one - full evict, not a per-campaign one
        creatorFilterService.evictAllCachedCandidates();
    }

    // no campaign in this context, so no score to compute - vibeMatchScore stays at
    // its DTO default (0) and emotionalAlignmentScore stays null. the frontend knows
    // not to render either when there's no campaign in the router state
    private CreatorProfileDTO toBrowseResponse(Creator creator, AudienceProfileDTO audienceProfile) {
        return CreatorProfileDTO.builder()
                .evidenceCoverage(com.vibematch.service.support.EmotionProfiles.isCurrent(creator.getEmotionalProfile()) ? creator.getEmotionalProfile().getEvidenceCoverage() : null)
                .profileUpdatedAt(creator.getEmotionalProfile() == null ? null : creator.getEmotionalProfile().getUpdatedAt())
                .id(creator.getId() != null ? creator.getId().toString() : null)
                .name(creator.getName())
                .profileImageUrl(creator.getProfileImageUrl())
                .platforms(toCreatorPlatformDTOs(creator.getSocialMediaAccounts()))
                .emotionalProfile(com.vibematch.service.support.EmotionProfiles.isCurrent(creator.getEmotionalProfile()) ? toCampaignEmotionMap(creator.getEmotionalProfile()) : Map.of())
                .previousEmotionalProfile(previousProfile(creator))
                .emotionRefreshRequired(!com.vibematch.service.support.EmotionProfiles.isCurrent(creator.getEmotionalProfile()))
                .contributingVideoCount(com.vibematch.service.support.EmotionProfiles.isCurrent(creator.getEmotionalProfile()) ? creator.getAnalysedContentCount() : 0)
                .awaitingRefreshCount(candidateRepository.countAwaitingRefresh(creator.getId(), com.vibematch.service.support.EmotionBlend.VERSION))
                .hasEmotionalProfile(com.vibematch.service.support.EmotionProfiles.isCurrent(creator.getEmotionalProfile()))
                .audienceProfile(audienceProfile)

                .build();
    }

    // --- mirrors CampaignService's private DTO mappers of the same name -------
    // duplicated rather than extracted to a shared component, to avoid widening
    // CampaignService's constructor (and the test that constructs it by hand)
    // for what's currently two small methods. worth extracting later if a third
    // caller shows up.

    private List<CreatorPlatformDTO> toCreatorPlatformDTOs(List<SocialMediaAccount> accounts) {
        if (accounts == null) {
            return List.of();
        }
        return accounts.stream()
                .map(account -> CreatorPlatformDTO.builder()
                        .name(account.getPlatform() != null ? account.getPlatform().getDisplayName() : null)
                        .handle(account.getUsername())
                        .accountUrl(account.getAccountUrl())
                        .followers(account.getFollowerCount() != null ? account.getFollowerCount() : 0L)
                        .build())
                .toList();
    }

    private Map<String, Double> previousProfile(Creator creator) {
        Map<String, Double> previous = creator.getPreviousEmotionProfile();
        if (previous == null) return Map.of();
        Map<String, Double> percentages = new LinkedHashMap<>();
        for (var emotion : com.vibematch.model.enums.ProfileEmotions.values()) {
            String key = emotion.name().toLowerCase(java.util.Locale.ROOT);
            Double value = previous.get(key);
            if (com.vibematch.service.support.EmotionProfiles.isUnit(value)) percentages.put(key, value * 100);
        }
        return percentages;
    }

    private Map<String, Double> toCampaignEmotionMap(EmotionalProfile profile) {
        if (profile == null || profile.getEmotions() == null) {
            return new LinkedHashMap<>();
        }

        Map<String, Double> emotions = EmotionalProfileDTO.fromVector(profile.getEmotions()).values();

        return emotions.entrySet().stream()
                .sorted(Map.Entry.<String, Double>comparingByValue(Comparator.reverseOrder()))
                .collect(LinkedHashMap::new,
                        (map, entry) -> map.put(entry.getKey(), entry.getValue()),
                        LinkedHashMap::putAll);
    }
}
