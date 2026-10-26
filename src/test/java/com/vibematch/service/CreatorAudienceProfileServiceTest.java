package com.vibematch.service;

import com.vibematch.dto.AudienceProfileDTO;
import com.vibematch.service.youtube.YoutubeAudienceStore;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class CreatorAudienceProfileServiceTest {

    @Test
    void mapsToEightEmotionsAndSortedRawReactionsWithoutNeutral() {
        var profile = new YoutubeAudienceStore.CreatorProfile(UUID.randomUUID(), 3, 120,
                Map.of("joy", 0.8, "trust", 0.6, "anticipation", 0.2),
                Map.of("admiration", 0.30, "amusement", 0.45, "neutral", 0.9),
                Instant.parse("2026-10-26T00:00:00Z"));

        AudienceProfileDTO dto = CreatorAudienceProfileService.toDto(profile);

        assertEquals(8, dto.getVibes().size());
        assertEquals(80.0, dto.getVibes().get("joy"), 1e-9);
        assertEquals(List.of("amusement", "admiration"), List.copyOf(dto.getRawEmotions().keySet()));
        assertEquals(45.0, dto.getRawEmotions().get("amusement"), 1e-9);
        assertFalse(dto.getRawEmotions().containsKey("neutral"));
        assertEquals(120, dto.getCommentCount());
        assertEquals(3, dto.getShortsAnalysed());
        // highest vibe first, like the creator profile
        List<Double> values = List.copyOf(dto.getVibes().values());
        for (int i = 1; i < values.size(); i++) {
            assertFalse(values.get(i) > values.get(i - 1));
        }
    }
}
