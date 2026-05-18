package com.vibematch.service;

import com.vibematch.model.*;
import com.vibematch.model.enums.ProfileEmotions;
import com.vibematch.repository.VibeMatchScoreRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.*;

@Service
@RequiredArgsConstructor
public class VibeMatchService {

    private static final double WEIGHT_EMOTIONAL = 0.60;
    private static final double WEIGHT_CATEGORY = 0.25;
    private static final double WEIGHT_PLATFORM = 0.15;

    private final VibeMatchScoreRepository vibeMatchScoreRepository;

    @Transactional
    @SuppressWarnings("null") // for Objects.requireNonNull after save
    public VibeMatchScore calculateAndSave(Creator creator, Campaign campaign) {
        Objects.requireNonNull(creator, "creator must not be null");
        Objects.requireNonNull(campaign, "campaign must not be null");

        double emotional = calculateEmotionalAlignment(creator, campaign);
        double category = calculateCategoryOverlap(creator, campaign);
        double platform = calculatePlatformCompatibility(creator, campaign);

        double overall = (emotional * WEIGHT_EMOTIONAL)
                + (category * WEIGHT_CATEGORY)
                + (platform * WEIGHT_PLATFORM);

        BigDecimal overallScore = toBigDecimal(overall);

        VibeMatchScore score = findExistingScore(creator, campaign)
                .orElseGet(() -> VibeMatchScore.builder()
                        .creator(creator)
                        .campaign(campaign)
                        .build());

        score.setEmotionalAlignmentScore(toBigDecimal(emotional));
        score.setCategoryOverlapScore(toBigDecimal(category));
        score.setPlatformCompatibilityScore(toBigDecimal(platform));
        score.setOverallScore(overallScore);
        score.setMeetsThreshold(overallScore.compareTo(campaign.getVibeMatchThreshold()) >= 0);
        score.setCalculatedAt(Instant.now());

        return Objects.requireNonNull(
                vibeMatchScoreRepository.save(score),
                "Repository save returned null for VibeMatchScore");
    }

    // --- Component calculators ---

    private double calculateEmotionalAlignment(Creator creator, Campaign campaign) {
        EmotionalProfile creatorProfile = creator.getEmotionalProfile();
        EmotionalProfile campaignProfile = campaign.getTargetEmotionalProfile();
        if (creatorProfile == null
                || creatorProfile.getEmotions() == null
                || campaignProfile == null
                || campaignProfile.getEmotions() == null) {
            return 0.0;
        }
        EmotionVector creatorVec = creatorProfile.getEmotions();
        EmotionVector campaignVec = campaignProfile.getEmotions();

        double dot = 0, creatorMag = 0, campaignMag = 0;
        for (ProfileEmotions emotion : ProfileEmotions.values()) {
            double c = creatorVec.getWeight(emotion);
            double t = campaignVec.getWeight(emotion);
            dot += c * t;
            creatorMag += c * c;
            campaignMag += t * t;
        }

        if (creatorMag == 0 || campaignMag == 0)
            return 0.0;
        return dot / (Math.sqrt(creatorMag) * Math.sqrt(campaignMag));
    }

    private double calculateCategoryOverlap(Creator creator, Campaign campaign) {
        Set<String> creatorCats = new HashSet<>(safeList(creator.getContentCategories()));
        Set<String> campaignCats = new HashSet<>(safeList(campaign.getContentCategories()));

        if (campaignCats.isEmpty())
            return 1.0; // no restriction = perfect match

        Set<String> intersection = new HashSet<>(creatorCats);
        intersection.retainAll(campaignCats);

        Set<String> union = new HashSet<>(creatorCats);
        union.addAll(campaignCats);

        return union.isEmpty() ? 0.0 : (double) intersection.size() / union.size();
    }

    private double calculatePlatformCompatibility(Creator creator, Campaign campaign) {
        List<PlatformRequirement> requirements = safeList(campaign.getPlatformRequirements());
        if (requirements.isEmpty())
            return 1.0;

        long met = requirements.stream()
                .filter(req -> req.meetsRequirement(creator))
                .count();

        return (double) met / requirements.size();
    }

    // --- Utility ---

    private BigDecimal toBigDecimal(double value) {
        return BigDecimal.valueOf(value).setScale(4, RoundingMode.HALF_UP);
    }

    private Optional<VibeMatchScore> findExistingScore(Creator creator, Campaign campaign) {
        if (creator.getId() == null || campaign.getId() == null) {
            return Optional.empty();
        }
        return vibeMatchScoreRepository.findByCreatorIdAndCampaignId(creator.getId(), campaign.getId());
    }

    private <T> List<T> safeList(List<T> values) {
        return values == null ? List.of() : values;
    }
}
