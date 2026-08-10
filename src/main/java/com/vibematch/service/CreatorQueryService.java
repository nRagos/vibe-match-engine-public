package com.vibematch.service;

import com.vibematch.dto.CreatorPickerResponse;
import com.vibematch.dto.CreatorPlatformDTO;
import com.vibematch.dto.CreatorProfileDTO;
import com.vibematch.dto.EmotionalProfileDTO;
import com.vibematch.dto.youtube.PagedResponse;
import com.vibematch.model.Creator;
import com.vibematch.model.EmotionalProfile;
import com.vibematch.model.SocialMediaAccount;
import com.vibematch.model.YoutubeAccount;
import com.vibematch.repository.CreatorRepository;
import com.vibematch.service.support.EmotionTheoryMapper;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class CreatorQueryService {

    private final CreatorRepository creatorRepository;

    public CreatorQueryService(CreatorRepository creatorRepository) {
        this.creatorRepository = creatorRepository;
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
                creator.getEmotionalProfile() != null);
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

        return PagedResponse.from(creators.map(this::toBrowseResponse));
    }

    // no campaign in this context, so no score to compute - vibeMatchScore stays at
    // its DTO default (0) and emotionalAlignmentScore stays null. the frontend knows
    // not to render either when there's no campaign in the router state
    private CreatorProfileDTO toBrowseResponse(Creator creator) {
        return CreatorProfileDTO.builder()
                .id(creator.getId() != null ? creator.getId().toString() : null)
                .name(creator.getName())
                .profileImageUrl(creator.getProfileImageUrl())
                .platforms(toCreatorPlatformDTOs(creator.getSocialMediaAccounts()))
                .emotionalProfile(toCampaignEmotionMap(creator.getEmotionalProfile()))
                .hasEmotionalProfile(creator.getEmotionalProfile() != null)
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

    private Map<String, Double> toCampaignEmotionMap(EmotionalProfile profile) {
        if (profile == null || profile.getEmotions() == null) {
            return new LinkedHashMap<>();
        }

        EmotionalProfileDTO vibe = EmotionTheoryMapper.plutchikToCampaignVibes(profile.getEmotions());
        Map<String, Double> emotions = new LinkedHashMap<>();
        emotions.put("excitement", vibe.getExcitement());
        emotions.put("serenity", vibe.getSerenity());
        emotions.put("empowerment", vibe.getEmpowerment());
        emotions.put("playfulness", vibe.getPlayfulness());
        emotions.put("warmth", vibe.getWarmth());
        emotions.put("joy", vibe.getJoy());
        emotions.put("anger", vibe.getAnger());
        emotions.put("sadness", vibe.getSadness());
        emotions.put("intensity", vibe.getIntensity());
        emotions.put("edginess", vibe.getEdginess());
        emotions.put("inspiration", vibe.getInspiration());
        emotions.put("seriousness", vibe.getSeriousness());

        return emotions.entrySet().stream()
                .sorted(Map.Entry.<String, Double>comparingByValue(Comparator.reverseOrder()))
                .collect(LinkedHashMap::new,
                        (map, entry) -> map.put(entry.getKey(), entry.getValue()),
                        LinkedHashMap::putAll);
    }
}
