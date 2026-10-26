package com.vibematch.service;

import com.vibematch.dto.AudienceProfileDTO;
import com.vibematch.dto.EmotionalProfileDTO;
import com.vibematch.model.EmotionVector;
import com.vibematch.model.enums.ProfileEmotions;
import com.vibematch.service.support.EmotionTheoryMapper;
import com.vibematch.service.youtube.YoutubeAudienceStore;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Loads creators' audience profiles for the shortlist and creator views, shaped for export.
 * Read-only: nothing here touches scoring or the creator emotional profile.
 */
@Service
public class CreatorAudienceProfileService {

    private final YoutubeAudienceStore store;

    public CreatorAudienceProfileService(YoutubeAudienceStore store) {
        this.store = store;
    }

    /** One query for the whole list; creators with no audience profile are absent from the map. */
    public Map<UUID, AudienceProfileDTO> findByCreatorIds(Collection<UUID> creatorIds) {
        return store.findByCreatorIds(creatorIds).values().stream()
                .collect(Collectors.toMap(YoutubeAudienceStore.CreatorProfile::creatorId, CreatorAudienceProfileService::toDto));
    }

    static AudienceProfileDTO toDto(YoutubeAudienceStore.CreatorProfile profile) {
        EmotionVector plutchik = EmotionVector.builder().build();
        for (ProfileEmotions emotion : ProfileEmotions.values()) {
            double weight = profile.plutchik().getOrDefault(emotion.name().toLowerCase(), 0.0);
            // a weighted mean can drift a hair past 1.0 in floating point
            plutchik.setWeight(emotion, Math.max(0.0, Math.min(1.0, weight)));
        }
        EmotionalProfileDTO vibe = EmotionTheoryMapper.plutchikToCampaignVibes(plutchik);
        Map<String, Double> vibes = new LinkedHashMap<>();
        vibes.put("excitement", vibe.getExcitement());
        vibes.put("serenity", vibe.getSerenity());
        vibes.put("empowerment", vibe.getEmpowerment());
        vibes.put("playfulness", vibe.getPlayfulness());
        vibes.put("warmth", vibe.getWarmth());
        vibes.put("joy", vibe.getJoy());
        vibes.put("anger", vibe.getAnger());
        vibes.put("sadness", vibe.getSadness());
        vibes.put("intensity", vibe.getIntensity());
        vibes.put("edginess", vibe.getEdginess());
        vibes.put("inspiration", vibe.getInspiration());
        vibes.put("seriousness", vibe.getSeriousness());

        Map<String, Double> raw = new LinkedHashMap<>();
        profile.raw().forEach((label, value) -> {
            if (!label.equals("neutral")) raw.put(label, value * 100.0);
        });

        return AudienceProfileDTO.builder()
                .vibes(sortedDescending(vibes))
                .rawEmotions(sortedDescending(raw))
                .commentCount(profile.commentCount())
                .shortsAnalysed(profile.shortsAnalysed())
                .updatedAt(profile.updatedAt())
                .build();
    }

    private static Map<String, Double> sortedDescending(Map<String, Double> scores) {
        return scores.entrySet().stream()
                .sorted(Map.Entry.<String, Double>comparingByValue(Comparator.reverseOrder()))
                .collect(LinkedHashMap::new, (map, entry) -> map.put(entry.getKey(), entry.getValue()), LinkedHashMap::putAll);
    }
}
