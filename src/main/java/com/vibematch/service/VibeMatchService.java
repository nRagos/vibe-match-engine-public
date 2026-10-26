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

/**
 * Service responsible for calculating and persisting creator-to-campaign match scores.
 * <p>
 * Vibe matching is emotional-only: the score measures how closely a creator's emotional
 * profile matches a campaign's target emotional profile. Content category overlap and
 * platform compatibility were removed from this calculation because they are not
 * epistemologically vibe signals; a creator's content categories and platform presence
 * are eligibility concerns, handled as a filtering step before matching runs, not by how
 * a creator's content feels. The resulting {@link VibeMatchScore} is stored as the
 * canonical score for the creator/campaign pair and is updated on recalculation.
 * </p>
 *
 * <p>
 * Each recalculation saves the exact input strengths and profile evidence beside
 * the result. The explanation describes the same eight equally weighted emotion
 * gaps used in the score; display rounding does not alter threshold qualification.
 * </p>
 *
 * @author Kendall Sables
 * @author Karabo Motsileng
 * @author Gabriel Chetty
 * @version 1.0
 * @since 2026-05-18
 */
@Service
@RequiredArgsConstructor
public class VibeMatchService {

    private final VibeMatchScoreRepository vibeMatchScoreRepository;

    /**
     * Calculates, stores, and returns the current score for a creator/campaign pair.
     * <p>
     * If both entities already have identifiers and a score exists for that pair,
     * the existing row is updated. Otherwise a new score is created. This preserves
     * the uniqueness contract enforced by {@code uq_score_creator_campaign}.
     * </p>
     *
     * @param creator the creator being scored
     * @param campaign the campaign the creator is being scored against
     * @return the persisted VibeMatchScore
     * @throws NullPointerException if either argument is null
     */
    @Transactional
    @SuppressWarnings("null")
    public VibeMatchScore calculateAndSave(Creator creator, Campaign campaign) {
        Objects.requireNonNull(creator, "creator must not be null");
        Objects.requireNonNull(campaign, "campaign must not be null");

        if (campaign.isEmotionReviewRequired()) throw new IllegalStateException("Review the campaign emotion strengths first.");
        if (!com.vibematch.service.support.EmotionProfiles.isValid(campaign.getTargetEmotionalProfile()))
            throw new IllegalArgumentException("Supply eight valid campaign strengths before matching.");
        if (!com.vibematch.service.support.EmotionProfiles.isCurrent(creator.getEmotionalProfile()))
            throw new IllegalArgumentException("Refresh this creator's emotion analysis before matching.");
        double emotional = calculateEmotionalAlignment(creator, campaign);
        BigDecimal score = toBigDecimal(emotional);

        VibeMatchScore result = findExistingScore(creator, campaign)
                .orElseGet(() -> VibeMatchScore.builder()
                        .creator(creator)
                        .campaign(campaign)
                        .build());

        result.setEmotionalAlignmentScore(score);
        result.setOverallScore(score);
        result.setMeetsThreshold(score.compareTo(campaign.getVibeMatchThreshold()) >= 0);
        result.setCalculatedAt(Instant.now());
        var profile = creator.getEmotionalProfile();
        result.setExplanationSnapshot(new com.vibematch.dto.MatchExplanation(
                com.vibematch.dto.EmotionalProfileDTO.fromVector(campaign.getTargetEmotionalProfile().getEmotions()).values(),
                com.vibematch.dto.EmotionalProfileDTO.fromVector(profile.getEmotions()).values(),
                profile.getEmotionalModel(), profile.getUpdatedAt(), profile.getEvidenceCoverage(), result.getCalculatedAt()));

        return Objects.requireNonNull(
                vibeMatchScoreRepository.save(result),
                "Repository save returned null for VibeMatchScore");
    }

    /**
     * Calculates emotional alignment using a per-emotion RMSD-derived similarity.
     * <p>
     * Interprets creator and campaign emotional profiles as per-emotion prescriptions
     * (each ProfileEmotions dimension is a semantically independent target), not as
     * directions in a vector space. The score penalises per-emotion mismatch:
     * </p>
     * <pre>
     *   RMSD  = sqrt( sum((creator[i] - campaign[i])^2) / n )
     *   score = 1 - RMSD
     * </pre>
     * <p>
     * With emotion weights in [0.0, 1.0], the score is naturally bounded in [0.0, 1.0].
     * A perfect per-emotion match returns 1.0; the theoretical worst case
     * (every dimension maximally opposed) returns 0.0. Larger single-dimension
     * misalignments are punished more heavily than small ones, which matches how
     * a human vibe-check would weight a dramatic emotion mismatch.
     * </p>
     */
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

        double sumOfSquaredDeviations = 0.0;
        int n = ProfileEmotions.values().length;
        for (ProfileEmotions emotion : ProfileEmotions.values()) {
            double diff = creatorVec.getWeight(emotion) - campaignVec.getWeight(emotion);
            sumOfSquaredDeviations += diff * diff;
        }
        double rmsd = Math.sqrt(sumOfSquaredDeviations / n);
        return 1.0 - rmsd;
    }

    /**
     * Converts a double score to the database scale used by persisted scores.
     */
    private BigDecimal toBigDecimal(double value) {
        return BigDecimal.valueOf(value).setScale(4, RoundingMode.HALF_UP);
    }

    /**
     * Returns an existing score only when both aggregate roots have persisted IDs.
     */
    private Optional<VibeMatchScore> findExistingScore(Creator creator, Campaign campaign) {
        if (creator.getId() == null || campaign.getId() == null) {
            return Optional.empty();
        }
        return vibeMatchScoreRepository.findByCreatorIdAndCampaignId(creator.getId(), campaign.getId());
    }
}
