package com.vibematch.service;

import com.vibematch.model.Campaign;
import com.vibematch.model.Creator;
import com.vibematch.model.PlatformRequirement;
import com.vibematch.model.enums.FilterDimension;
import com.vibematch.model.enums.Platform;
import com.vibematch.repository.CampaignRepository;
import com.vibematch.repository.CreatorRepository;
import com.vibematch.repository.specifications.CreatorFilterSpecifications;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CachePut;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Filters creators against a campaign's discovery requirements using composable
 * {@link Specification} predicates, and caches the resulting candidate ID list
 * per campaign.
 * <p>
 * {@code hasPresenceOnAnyRequiredPlatform} is always applied: a creator absent
 * from every platform the campaign requires can never qualify, independent of
 * which toggleable filter chips the Brand Manager has selected. The remaining
 * three dimensions ({@link FilterDimension#CONTENT_CATEGORY},
 * {@link FilterDimension#FOLLOWER_RANGE}, {@link FilterDimension#VERIFICATION_BADGE})
 * are applied only when present in {@code activeDimensions}.
 * </p>
 *
 * @author Karabo Motsileng
 * @version 1.0
 * @since 2026-07-20
 */
@Service
@RequiredArgsConstructor
public class CreatorFilterService {

    private final CampaignRepository campaignRepository;
    private final CreatorRepository creatorRepository;

    /**
     * Filters creators against the given campaign's requirements and the caller's
     * chosen toggleable dimensions, caching the resulting candidate ID list under
     * {@code campaignId}.
     * <p>
     * The {@link FilterDimension#VERIFICATION_BADGE} dimension only takes effect if
     * the campaign itself requires verification
     * ({@code campaign.isVerificationBadgeRequired()}). If the campaign doesn't
     * require it, toggling that chip has no effect on results — a campaign that
     * never asked for verified creators shouldn't start excluding unverified ones
     * just because the chip is on.
     * </p>
     *
     * @param campaignId       the campaign to filter creators against
     * @param activeDimensions the toggleable filter dimensions currently enabled
     * @return the IDs of creators who satisfy every applied filter
     * @throws IllegalArgumentException if no campaign exists for {@code campaignId}
     */
    @Transactional(readOnly = true)
    @CachePut(value = "campaign-candidates", key = "#campaignId")
    public List<UUID> filter(UUID campaignId, Set<FilterDimension> activeDimensions) {
        Campaign campaign = campaignRepository.findById(campaignId)
                .orElseThrow(() -> new IllegalArgumentException("Campaign not found: " + campaignId));

        Set<Platform> requiredPlatforms = campaign.getPlatformRequirements().stream()
                .filter(PlatformRequirement::isRequired)
                .map(PlatformRequirement::getPlatform)
                .collect(Collectors.toSet());

        Specification<Creator> spec = Specification.where(
                CreatorFilterSpecifications.hasPresenceOnAnyRequiredPlatform(requiredPlatforms));

        if (activeDimensions.contains(FilterDimension.CONTENT_CATEGORY)) {
            spec = spec.and(CreatorFilterSpecifications.hasCategoryOverlap(
                    new HashSet<>(campaign.getContentCategories())));
        }
        if (activeDimensions.contains(FilterDimension.FOLLOWER_RANGE)) {
            spec = spec.and(CreatorFilterSpecifications.meetsFollowerRangeOnRequiredPlatforms(campaignId));
        }
        if (activeDimensions.contains(FilterDimension.VERIFICATION_BADGE)
                && campaign.isVerificationBadgeRequired()) {
            spec = spec.and(CreatorFilterSpecifications.hasAnyVerifiedAccount());
        }

        return creatorRepository.findAll(spec).stream()
                .map(Creator::getId)
                .toList();
    }

    /**
     * Returns the cached candidate ID list for a campaign without recomputing it,
     * or {@code null} if {@link #filter} has not been run for this campaign since
     * the cache entry last expired or was evicted.
     * <p>
     * The return type must stay {@code List<UUID>} rather than
     * {@code Optional<List<UUID>>}: {@link #filter} is what populates this cache
     * key via {@code @CachePut}, and it caches its raw return value — a
     * {@code List<UUID>}. If this method declared an {@code Optional} return type
     * instead, a cache hit would hand the cache-interceptor proxy a raw
     * {@code List} to return where an {@code Optional} was promised, and the
     * {@code checkcast} the JVM inserts at every call site would throw
     * {@code ClassCastException}. Returning {@code null} on a miss keeps this
     * method's cached shape identical to what {@link #filter} actually stores.
     * </p>
     *
     * @param campaignId the campaign whose cached candidates should be read
     * @return the cached candidate IDs, or {@code null} on a cache miss
     */
    @Cacheable(value = "campaign-candidates", key = "#campaignId")
    public List<UUID> getCachedCandidates(UUID campaignId) {
        return null;
    }
}
