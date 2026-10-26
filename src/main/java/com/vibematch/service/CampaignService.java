package com.vibematch.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.vibematch.dto.AudienceProfileDTO;
import com.vibematch.dto.CampaignResponseDTO;
import com.vibematch.dto.CreateCampaignDTO;
import com.vibematch.dto.CreatorPlatformDTO;
import com.vibematch.dto.CreatorProfileDTO;
import com.vibematch.dto.EmotionalProfileDTO;
import com.vibematch.dto.PlatformFollowerRangeDTO;
import com.vibematch.dto.youtube.PagedResponse;
import com.vibematch.model.Brand;
import com.vibematch.model.Campaign;
import com.vibematch.model.Creator;
import com.vibematch.model.EmotionalProfile;
import com.vibematch.model.PlatformRequirement;
import com.vibematch.model.SocialMediaAccount;
import com.vibematch.model.VibeMatchScore;
import com.vibematch.model.enums.CampaignStatus;
import com.vibematch.model.enums.Platform;
import com.vibematch.repository.BrandRepository;
import com.vibematch.repository.CampaignRepository;
import com.vibematch.repository.CreatorRepository;
import com.vibematch.repository.VibeMatchScoreRepository;
import com.vibematch.service.support.EmotionTheoryMapper;

/**
 * Application service bridging the campaign-builder REST API and the JPA domain model.
 * <p>
 * The React campaign builder works with a flat, lightweight payload, while the
 * {@link Campaign} aggregate is considerably richer. This service owns the
 * (necessarily lossy) translation in both directions:
 * </p>
 * <ul>
 *   <li>Fields the UI does not collect ({@code objective}, {@code proposition},
 *       vibe-match threshold) are filled with documented
 *       placeholder defaults so the entity satisfies its non-null constraints.</li>
 *   <li>The UI's twelve "vibe" axes are mapped onto the eight Plutchik emotions
 *       for matching, while the exact original slider values are preserved for
 *       campaign display.</li>
 *   <li>Builder platform selections are expanded into per-platform requirements that
 *       share the same follower threshold until the UI captures platform-specific
 *       constraints.</li>
 * </ul>
 */
@Service
public class CampaignService {

    /** Vibe-match threshold applied to new campaigns until the UI captures one. */
    private static final BigDecimal DEFAULT_VIBE_THRESHOLD = new BigDecimal("0.70");

    /** Industry assigned to brands auto-created from a campaign submission. */
    private static final String DEFAULT_INDUSTRY = "Unknown";

    /** Placeholder for mandatory campaign fields the builder does not yet collect. */
    private static final String UNSPECIFIED = "To be defined";

    /** Upper follower bound reported back to the UI slider (entity stores only the min). */
    private static final long DEFAULT_FOLLOWER_MAX = 1_000_000L;

    private final CampaignRepository campaignRepository;
    private final BrandRepository brandRepository;
    private final CreatorRepository creatorRepository;
    private final VibeMatchScoreRepository vibeMatchScoreRepository;
    private final VibeMatchService vibeMatchService;
    private final CreatorFilterService creatorFilterService;
    // export-only audience insight; null leaves every creator's audienceProfile empty
    private final CreatorAudienceProfileService audienceProfileService;

    public CampaignService(
            CampaignRepository campaignRepository,
            BrandRepository brandRepository,
            CreatorRepository creatorRepository,
            VibeMatchScoreRepository vibeMatchScoreRepository,
            VibeMatchService vibeMatchService,
            CreatorFilterService creatorFilterService) {
        this(campaignRepository, brandRepository, creatorRepository, vibeMatchScoreRepository,
                vibeMatchService, creatorFilterService, null);
    }

    @Autowired
    public CampaignService(
            CampaignRepository campaignRepository,
            BrandRepository brandRepository,
            CreatorRepository creatorRepository,
            VibeMatchScoreRepository vibeMatchScoreRepository,
            VibeMatchService vibeMatchService,
            CreatorFilterService creatorFilterService,
            @Nullable CreatorAudienceProfileService audienceProfileService) {
        this.campaignRepository = campaignRepository;
        this.brandRepository = brandRepository;
        this.creatorRepository = creatorRepository;
        this.vibeMatchScoreRepository = vibeMatchScoreRepository;
        this.vibeMatchService = vibeMatchService;
        this.creatorFilterService = creatorFilterService;
        this.audienceProfileService = audienceProfileService;
    }

    /**
     * Persists a new campaign from a builder submission.
     *
     * @param request the campaign brief from {@code NewCampaignPage}
     * @return the saved campaign as an API response
     */
    @Transactional
    public CampaignResponseDTO createCampaign(CreateCampaignDTO request) {
        Campaign saved = campaignRepository.save(toEntity(request));
        return toResponse(saved);
    }

    /** Biggest page we'll build, however much the caller asks for. */
    private static final int MAX_PAGE_SIZE = 100;

    /**
     * Returns one page of campaigns, newest first.
     * <p>
     * Only the requested slice is loaded and mapped, so the cost of this call scales
     * with the page size rather than with how many campaigns exist.
     * </p>
     *
     * @param query   filters to campaigns whose name contains this text,
     *                case-insensitively; blank means no filter
     * @param page zero-based page number; negatives are treated as 0
     * @param size rows per page, clamped to 1..{@value #MAX_PAGE_SIZE}
     * @return the requested slice plus the totals {@code ViewCampaignsPage} needs to
     *         draw its pager
     */
    @Transactional(readOnly = true)
    public PagedResponse<CampaignResponseDTO> listCampaigns(String query, int page, int size) {
        // id breaks ties on createdAt. without a total order the database is free to
        // return equal rows in any order, so a campaign can show up on two pages or
        // slip between them as you click through
        PageRequest pageRequest = PageRequest.of(
                Math.max(0, page),
                Math.max(1, Math.min(MAX_PAGE_SIZE, size)),
                Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.ASC, "id")));

        // findAllBy / findByNameContaining..., not findAll - the @EntityGraph on both attaches
        // brand + target profile in the same query instead of one lookup per campaign
        Page<Campaign> campaigns = StringUtils.hasText(query)
                ? campaignRepository.findByNameContainingIgnoreCase(query.trim(), pageRequest)
                : campaignRepository.findAllBy(pageRequest);

        // one grouped count for the whole page instead of a round trip per campaign
        List<UUID> ids = campaigns.getContent().stream().map(Campaign::getId).filter(Objects::nonNull).toList();
        Map<UUID, Long> counts = ids.isEmpty()
                ? Map.of()
                : vibeMatchScoreRepository.countQualifyingByCampaignIds(ids).stream()
                        .collect(Collectors.toMap(row -> (UUID) row[0], row -> (Long) row[1]));

        // campaigns with no qualifying scores are absent from the grouped result, so default to 0
        return PagedResponse.from(campaigns.map(c -> toResponse(c, counts.getOrDefault(c.getId(), 0L))));
    }

    /**
     * Reports whether a campaign with the given id exists.
     */
    @Transactional(readOnly = true)
    public boolean campaignExists(UUID id) {
        return campaignRepository.existsById(id);
    }

    /**
     * Deletes a campaign and everything that hangs off it.
     *
     * @param id the campaign to delete
     * @throws IllegalArgumentException if no campaign exists with that id
     */
    @Transactional
    public void deleteCampaign(UUID id) {
        if (!campaignRepository.existsById(id)) {
            throw new IllegalArgumentException("Campaign not found: " + id);
        }

        // scores first - vibe_match_scores has a NOT NULL fk to campaigns with no cascade,
        // and Campaign has no collection mapping them, so hibernate won't clean them up itself
        vibeMatchScoreRepository.deleteByCampaignId(id);

        // the rest (platform requirements, keywords, categories, target profile) cascade
        // off the entity mappings
        campaignRepository.deleteById(id);

        // the filter cache is keyed by campaign id - a stale entry would outlive the campaign
        creatorFilterService.evictCachedCandidates(id);
    }

    /**
     * Runs the matching engine for an approved campaign and persists creator scores.
     * <p>
     * Scores only the candidates {@link CreatorFilterService#filter} last cached for
     * this campaign — not every creator in the system. {@code filter} must have run
     * at least once since the cache entry was last populated or evicted; otherwise
     * there is no candidate list to score against.
     * </p>
     *
     * @param campaignId the campaign to score against its cached filter candidates
     * @return the qualifying creator shortlist after scoring completes
     * @throws IllegalStateException if no filter results are cached for this campaign
     */
    @Transactional
    public List<CreatorProfileDTO> runMatching(UUID campaignId) {
        Campaign campaign = campaignRepository.findByIdWithEmotionalProfile(campaignId)
                .orElseThrow(() -> new IllegalArgumentException("Campaign not found: " + campaignId));

        if (campaign.getStatus() == CampaignStatus.APPROVED) {
            campaign.markAsMatching();
        } else if (campaign.getStatus() != CampaignStatus.MATCHING && campaign.getStatus() != CampaignStatus.REVIEWING) {
            throw new IllegalStateException(
                    "Campaign must be APPROVED, MATCHING, or REVIEWING before matching can run. Current state: "
                            + campaign.getStatus());
        }

        List<UUID> candidateIds = creatorFilterService.getCachedCandidates(campaignId);
        if (candidateIds == null) {
            throw new IllegalStateException("No filter results cached. Run filtering before matching.");
        }

        // A matching run is a snapshot of the current filters. Remove scores from
        // earlier runs first so creators that are no longer candidates cannot leak
        // back into the returned shortlist. The surrounding transaction restores
        // the old scores if recalculation fails partway through.
        vibeMatchScoreRepository.deleteByCampaignId(campaignId);

        List<Creator> candidates = creatorRepository.findWithEmotionalProfileByIdIn(candidateIds);
        candidates.forEach(creator -> vibeMatchService.calculateAndSave(creator, campaign));

        if (campaign.getStatus() == CampaignStatus.MATCHING) {
            campaign.markAsReviewing();
        }

        campaignRepository.save(campaign);
        return listQualifiedCreators(campaignId);
    }

    /**
     * Returns creators whose saved vibe-match score meets this campaign's threshold.
     */
    @Transactional(readOnly = true)
    public List<CreatorProfileDTO> listQualifiedCreators(UUID campaignId) {
        List<VibeMatchScore> scores = vibeMatchScoreRepository.findQualifyingScoresByCampaignId(campaignId);
        // one lookup for the whole shortlist instead of one per creator
        Map<UUID, AudienceProfileDTO> audience = audienceProfileService == null
                ? Map.of()
                : audienceProfileService.findByCreatorIds(scores.stream()
                        .map(score -> score.getCreator().getId())
                        .filter(Objects::nonNull)
                        .toList());
        return scores.stream()
                .map(score -> toCreatorProfileDTO(score, audience.get(score.getCreator().getId())))
                .toList();
    }

    // --- DTO -> entity -------------------------------------------------------

    private Campaign toEntity(CreateCampaignDTO request) {
        Instant now = Instant.now();
        Campaign campaign = Campaign.builder()
                .name(request.getCampaignName())
                .description(request.getDescription())
                .status(CampaignStatus.APPROVED)
                .createdAt(now)
                .updatedAt(now)
                // objective/proposition are mandatory on the entity but not collected
                // by the campaign builder — placeholders until the form captures them.
                .objective(UNSPECIFIED)
                .proposition(UNSPECIFIED)
                .brand(resolveBrand(request.getBrand()))
                .targetEmotionalProfile(buildEmotionalProfile(request.getEmotionalProfile(), now))
                .vibeMatchThreshold(resolveThreshold(request.getVibeThreshold()))
                .region(request.getRegion())
                // keywords do double duty: kept on the campaign for display, and mirrored
                // into contentCategories because that is what the CONTENT_CATEGORY filter
                // dimension actually matches creators against
                .contentCategories(safeKeywords(request.getKeywords()))
                .verificationBadgeRequired(false)
                .platformRequirements(new ArrayList<>())
                .keywords(new HashSet<>(safeKeywords(request.getKeywords())))
                .startDate(parseDate(request.getLaunchDate()))
                .build();

        applyOriginalCampaignVibes(campaign, request.getEmotionalProfile());
        campaign.setPlatformRequirements(buildPlatformRequirements(request, campaign));
        return campaign;
    }

    /**
     * Finds the brand by name, creating a minimal record if it does not yet exist.
     */
    private Brand resolveBrand(String brandName) {
        return brandRepository.findByName(brandName)
                .orElseGet(() -> brandRepository.save(
                        Brand.builder()
                                .name(brandName)
                                .industry(DEFAULT_INDUSTRY)
                                .campaigns(new ArrayList<>())
                                .build()));
    }

    private List<PlatformRequirement> buildPlatformRequirements(CreateCampaignDTO request, Campaign campaign) {
        if (request.getPlatformRequirements() == null || request.getPlatformRequirements().isEmpty()) {
            return new ArrayList<>();
        }

        // dedupe by resolved platform - Campaign hard-rejects duplicates, first entry wins
        Map<Platform, PlatformFollowerRangeDTO> byPlatform = new LinkedHashMap<>();
        for (PlatformFollowerRangeDTO range : request.getPlatformRequirements()) {
            byPlatform.putIfAbsent(toPlatform(range.getPlatform()), range);
        }

        return byPlatform.entrySet().stream()
                .map(entry -> PlatformRequirement.builder()
                        .campaign(campaign)
                        .platform(entry.getKey())
                        .minFollowersOrSubscribers((double) entry.getValue().getFollowerMin())
                        .maxFollowersOrSubscribers((double) entry.getValue().getFollowerMax())
                        .minEngagementRate(BigDecimal.ZERO)
                        .required(true)
                        .build())
                .toList();
    }

    private Platform toPlatform(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Platform must not be blank");
        }

        String normalized = value.trim().replace('-', '_').replace(' ', '_').toUpperCase();
        for (Platform platform : Platform.values()) {
            if (platform.name().equals(normalized) || platform.getDisplayName().equalsIgnoreCase(value.trim())) {
                return platform;
            }
        }
        throw new IllegalArgumentException("Unsupported platform: " + value);
    }

    /**
     * Builds the campaign's target emotional profile using the campaign-vibe to
     * Plutchik mapping from the planning model.
     */
    private EmotionalProfile buildEmotionalProfile(EmotionalProfileDTO vibe, Instant now) {
        return EmotionalProfile.builder()
                .emotionalModel(CreatorEmotionalProfileBuilder.EMOTIONAL_MODEL_VERSION)
                .emotions(EmotionTheoryMapper.campaignVibesToPlutchik(vibe))
                .createdAt(now)
                .updatedAt(now)
                .build();
    }

    private void applyOriginalCampaignVibes(Campaign campaign, EmotionalProfileDTO vibe) {
        EmotionalProfileDTO safeVibe = vibe == null ? new EmotionalProfileDTO() : vibe;
        campaign.setTargetExcitement(clampUiPercent(safeVibe.getExcitement()));
        campaign.setTargetSerenity(clampUiPercent(safeVibe.getSerenity()));
        campaign.setTargetEmpowerment(clampUiPercent(safeVibe.getEmpowerment()));
        campaign.setTargetPlayfulness(clampUiPercent(safeVibe.getPlayfulness()));
        campaign.setTargetWarmth(clampUiPercent(safeVibe.getWarmth()));
        campaign.setTargetJoy(clampUiPercent(safeVibe.getJoy()));
        campaign.setTargetAnger(clampUiPercent(safeVibe.getAnger()));
        campaign.setTargetSadness(clampUiPercent(safeVibe.getSadness()));
        campaign.setTargetIntensity(clampUiPercent(safeVibe.getIntensity()));
        campaign.setTargetEdginess(clampUiPercent(safeVibe.getEdginess()));
        campaign.setTargetInspiration(clampUiPercent(safeVibe.getInspiration()));
        campaign.setTargetSeriousness(clampUiPercent(safeVibe.getSeriousness()));
    }

    // --- entity -> DTO -------------------------------------------------------

    // existing single-campaign callers keep working - null means "go look it up"
    private CampaignResponseDTO toResponse(Campaign campaign) {
        return toResponse(campaign, null);
    }

    private CampaignResponseDTO toResponse(Campaign campaign, Long qualifyingCount) {
        List<PlatformRequirement> requirements = campaign.getPlatformRequirements() != null
                ? campaign.getPlatformRequirements()
                : new ArrayList<>();
        List<String> platforms = requirements.stream()
                .map(PlatformRequirement::getPlatform)
                .filter(platform -> platform != null)
                .map(Platform::getDisplayName)
                .toList();
        // each platform keeps its own min/max here - no flattening to a single
        // campaign-wide range, so the UI can read back exactly what it sent on create
        List<PlatformFollowerRangeDTO> platformRanges = requirements.stream()
                .filter(req -> req.getPlatform() != null)
                .map(req -> PlatformFollowerRangeDTO.builder()
                        .platform(req.getPlatform().getDisplayName())
                        .followerMin(req.getMinFollowersOrSubscribers() != null ? req.getMinFollowersOrSubscribers().longValue() : 0L)
                        .followerMax(req.getMaxFollowersOrSubscribers() != null ? req.getMaxFollowersOrSubscribers().longValue() : DEFAULT_FOLLOWER_MAX)
                        .build())
                .toList();

        return CampaignResponseDTO.builder()
                .id(campaign.getId() != null ? campaign.getId().toString() : null)
                .campaignName(campaign.getName())
                .brand(campaign.getBrand() != null ? campaign.getBrand().getName() : null)
                .description(campaign.getDescription())
                .launchDate(campaign.getStartDate() != null ? campaign.getStartDate().toString() : null)
                .region(campaign.getRegion())
                .platforms(platforms)
                .status(campaign.getStatus() != null ? campaign.getStatus().name() : null)
                .creatorCount(resolveCreatorCount(campaign, qualifyingCount))
                .platformRequirements(platformRanges)
                .keywords(campaign.getKeywords() == null ? new ArrayList<>() : new ArrayList<>(campaign.getKeywords()))
                .vibeThreshold(toThresholdPercent(campaign.getVibeMatchThreshold()))
                .emotionalProfile(toEmotionalProfileDTO(campaign))
                .build();
    }

    // the list path hands us a count it already fetched in bulk. anything else pays for its own
    private int resolveCreatorCount(Campaign campaign, Long precomputed) {
        if (campaign.getId() == null) return 0;
        if (precomputed != null) return Math.toIntExact(precomputed);
        return Math.toIntExact(vibeMatchScoreRepository.countByCampaignIdAndMeetsThresholdTrue(campaign.getId()));
    }

    private EmotionalProfileDTO toEmotionalProfileDTO(Campaign campaign) {
        EmotionalProfileDTO original = toOriginalCampaignVibes(campaign);
        if (original != null) {
            return original;
        }

        EmotionalProfile profile = campaign.getTargetEmotionalProfile();
        if (profile == null || profile.getEmotions() == null) {
            return new EmotionalProfileDTO();
        }
        return EmotionTheoryMapper.plutchikToCampaignVibes(profile.getEmotions());
    }

    private EmotionalProfileDTO toOriginalCampaignVibes(Campaign campaign) {
        if (campaign.getTargetExcitement() == null
                && campaign.getTargetSerenity() == null
                && campaign.getTargetEmpowerment() == null
                && campaign.getTargetPlayfulness() == null
                && campaign.getTargetWarmth() == null
                && campaign.getTargetJoy() == null
                && campaign.getTargetAnger() == null
                && campaign.getTargetSadness() == null
                && campaign.getTargetIntensity() == null
                && campaign.getTargetEdginess() == null
                && campaign.getTargetInspiration() == null
                && campaign.getTargetSeriousness() == null) {
            return null;
        }

        return EmotionalProfileDTO.builder()
                .excitement(valueOrZero(campaign.getTargetExcitement()))
                .serenity(valueOrZero(campaign.getTargetSerenity()))
                .empowerment(valueOrZero(campaign.getTargetEmpowerment()))
                .playfulness(valueOrZero(campaign.getTargetPlayfulness()))
                .warmth(valueOrZero(campaign.getTargetWarmth()))
                .joy(valueOrZero(campaign.getTargetJoy()))
                .anger(valueOrZero(campaign.getTargetAnger()))
                .sadness(valueOrZero(campaign.getTargetSadness()))
                .intensity(valueOrZero(campaign.getTargetIntensity()))
                .edginess(valueOrZero(campaign.getTargetEdginess()))
                .inspiration(valueOrZero(campaign.getTargetInspiration()))
                .seriousness(valueOrZero(campaign.getTargetSeriousness()))
                .build();
    }

    private CreatorProfileDTO toCreatorProfileDTO(VibeMatchScore score, AudienceProfileDTO audienceProfile) {
        var creator = score.getCreator();
        return CreatorProfileDTO.builder()
                .id(creator.getId() != null ? creator.getId().toString() : null)
                .name(creator.getName())
                .profileImageUrl(creator.getProfileImageUrl())
                .vibeMatchScore(score.getOverallScore() != null ? score.getOverallScore().doubleValue() * 100.0 : 0.0)
                // the signal behind the score, so the UI can draw its alignment bar
                .emotionalAlignmentScore(toPercentOrNull(score.getEmotionalAlignmentScore()))
                .platforms(toCreatorPlatformDTOs(creator.getSocialMediaAccounts()))
                .emotionalProfile(toCampaignEmotionMap(creator.getEmotionalProfile()))
                // shortlisted creators always have one (they got scored), but the field
                // is shared with the creator-browse path where that isn't true - keep
                // both mappers setting it explicitly so neither one drifts
                .hasEmotionalProfile(creator.getEmotionalProfile() != null)
                // carried for exports only; the score above never reads it
                .audienceProfile(audienceProfile)
                .build();
    }

    /**
     * Converts a stored 0.0-1.0 sub-score to the UI's 0-100 scale, passing null through.
     */
    private Double toPercentOrNull(java.math.BigDecimal value) {
        return value != null ? value.doubleValue() * 100.0 : null;
    }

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

    // --- helpers -------------------------------------------------------------

    /**
     * Normalises the builder's keyword list into a non-null, trimmed, lowercase,
     * de-duplicated list.
     * <p>
     * Lowercasing matters: {@code CreatorFilterSpecifications.hasCategoryOverlap}
     * matches campaign categories against creator categories with an exact
     * {@code IN} comparison, so a case difference would silently exclude every
     * creator.
     * </p>
     *
     * @param keywords the raw keywords from the campaign builder, possibly null
     * @return a normalised list, empty when none were supplied
     */
    private static List<String> safeKeywords(List<String> keywords) {
        if (keywords == null) {
            return new ArrayList<>();
        }
        return keywords.stream()
                .filter(keyword -> keyword != null && !keyword.isBlank())
                .map(keyword -> keyword.trim().toLowerCase())
                .distinct()
                .collect(Collectors.toCollection(ArrayList::new));
    }

    /**
     * Converts the builder's whole-percent qualification threshold into the
     * {@code 0.0}-{@code 1.0} scale the entity and scoring engine use.
     *
     * @param percent the requested threshold as a whole percent, or null for the default
     * @return the threshold as a decimal, defaulting to {@link #DEFAULT_VIBE_THRESHOLD}
     */
    private static BigDecimal resolveThreshold(Integer percent) {
        if (percent == null) {
            return DEFAULT_VIBE_THRESHOLD;
        }
        int clamped = Math.max(0, Math.min(100, percent));
        return BigDecimal.valueOf(clamped).divide(BigDecimal.valueOf(100));
    }

    /**
     * Converts a stored {@code 0.0}-{@code 1.0} threshold back to the whole percent
     * the UI displays, falling back to the default when a campaign predates the field.
     *
     * @param threshold the stored threshold, possibly null
     * @return the threshold as a whole percent
     */
    private static int toThresholdPercent(BigDecimal threshold) {
        BigDecimal safe = threshold != null ? threshold : DEFAULT_VIBE_THRESHOLD;
        return safe.multiply(BigDecimal.valueOf(100)).intValue();
    }

    private static LocalDate parseDate(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return LocalDate.parse(value);
    }

    private static double clampUiPercent(double value) {
        if (Double.isNaN(value) || Double.isInfinite(value)) {
            return 0.0;
        }
        return Math.max(0.0, Math.min(100.0, value));
    }

    private static double valueOrZero(Double value) {
        return value == null ? 0.0 : value;
    }

}
