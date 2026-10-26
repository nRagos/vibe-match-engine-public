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
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.CachePut;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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
 * two dimensions ({@link FilterDimension#CONTENT_CATEGORY},
 * {@link FilterDimension#FOLLOWER_RANGE}) are applied only when present in
 * {@code activeDimensions}.
 * </p>
 * <p>
 * The legacy {@code CONTENT_CATEGORY} API value represents keyword matching in
 * saved categories and video metadata. Platform and follower predicates run first;
 * {@link CreatorKeywordFilter} then checks only the eligible creator IDs.
 * </p>
 *
 * @author Karabo Motsileng
 * @author Gabriel Chetty
 * @version 1.0
 * @since 2026-07-20
 */
@Service
@RequiredArgsConstructor
public class CreatorFilterService {

    private final CampaignRepository campaignRepository;
    private final CreatorRepository creatorRepository;
    private final CreatorKeywordFilter keywordFilter;

    /**
     * Filters creators against the given campaign's requirements and the caller's
     * chosen toggleable dimensions, caching the resulting candidate ID list under
     * {@code campaignId}.
     * <p>
     * Verification badge is deliberately not a filter dimension: campaign creation
     * always sets {@code verificationBadgeRequired = false}, and neither creators
     * nor social media accounts collect verification data yet, so there is nothing
     * meaningful to filter on.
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

        if (activeDimensions.contains(FilterDimension.FOLLOWER_RANGE)) {
            spec = spec.and(CreatorFilterSpecifications.meetsFollowerRangeOnRequiredPlatforms(campaignId));
        }

        List<UUID> eligible = creatorRepository.findAll(spec).stream()
                .map(Creator::getId)
                .toList();
        if (!activeDimensions.contains(FilterDimension.CONTENT_CATEGORY)) return eligible;

        // Older campaigns stored their terms only as categories; new campaigns use keywords.
        var keywords = campaign.getKeywords();
        return keywordFilter.filter(eligible, keywords == null || keywords.isEmpty()
                ? campaign.getContentCategories() : keywords);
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

    /**
     * Drops a campaign's cached candidate list. Called when the campaign is deleted so a
     * stale entry can't outlive it.
     */
    @CacheEvict(value = "campaign-candidates", key = "#campaignId")
    public void evictCachedCandidates(UUID campaignId) {
        // annotation does the work
    }

    /**
     * Drops every campaign's cached candidate list. Called when a creator is deleted - unlike
     * a campaign delete, a deleted creator's id can be sitting in any campaign's cached
     * candidate list, not just one, so there is no single {@code campaignId} to evict.
     */
    @CacheEvict(value = "campaign-candidates", allEntries = true)
    public void evictAllCachedCandidates() {
        // annotation does the work
    }
}
