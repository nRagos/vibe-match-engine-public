package com.vibematch.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.vibematch.dto.CampaignResponseDTO;
import com.vibematch.dto.CreateCampaignDTO;
import com.vibematch.dto.EmotionalProfileDTO;
import com.vibematch.model.Brand;
import com.vibematch.model.Campaign;
import com.vibematch.model.EmotionVector;
import com.vibematch.model.EmotionalProfile;
import com.vibematch.model.PlatformRequirement;
import com.vibematch.model.enums.CampaignStatus;
import com.vibematch.model.enums.Platform;
import com.vibematch.model.enums.ProfileEmotions;
import com.vibematch.repository.BrandRepository;
import com.vibematch.repository.CampaignRepository;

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
 *   <li>The UI's twelve "vibe" axes are mapped onto the eight Plutchik emotions of
 *       {@link ProfileEmotions}; axes with no Plutchik equivalent are dropped.</li>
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

    public CampaignService(CampaignRepository campaignRepository, BrandRepository brandRepository) {
        this.campaignRepository = campaignRepository;
        this.brandRepository = brandRepository;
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

    /**
     * Returns every stored campaign as API responses.
     */
    @Transactional(readOnly = true)
    public List<CampaignResponseDTO> listCampaigns() {
        return campaignRepository.findAll().stream()
                .map(this::toResponse)
                .toList();
    }

    /**
     * Reports whether a campaign with the given id exists.
     */
    @Transactional(readOnly = true)
    public boolean campaignExists(UUID id) {
        return campaignRepository.existsById(id);
    }

    // --- DTO -> entity -------------------------------------------------------

    private Campaign toEntity(CreateCampaignDTO request) {
        Instant now = Instant.now();
        Campaign campaign = Campaign.builder()
                .name(request.getCampaignName())
                .description(request.getDescription())
                .status(CampaignStatus.PENDING_APPROVAL)
                .createdAt(now)
                .updatedAt(now)
                // objective/proposition are mandatory on the entity but not collected
                // by the campaign builder — placeholders until the form captures them.
                .objective(UNSPECIFIED)
                .proposition(UNSPECIFIED)
                .brand(resolveBrand(request.getBrand()))
                .targetEmotionalProfile(buildEmotionalProfile(request.getEmotionalProfile(), now))
                .vibeMatchThreshold(DEFAULT_VIBE_THRESHOLD)
                .contentCategories(new ArrayList<>())
                .verificationBadgeRequired(false)
                .platformRequirements(new ArrayList<>())
                .keywords(new HashSet<>())
                .startDate(parseDate(request.getLaunchDate()))
                .build();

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
        if (request.getPlatforms() == null || request.getPlatforms().isEmpty()) {
            return new ArrayList<>();
        }

        return request.getPlatforms().stream()
                .map(this::toPlatform)
                .distinct()
                .map(platform -> PlatformRequirement.builder()
                        .campaign(campaign)
                        .platform(platform)
                        .minFollowersOrSubscribers((double) request.getFollowerMin())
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
     * Builds the campaign's target emotional profile, mapping the builder's twelve
     * "vibe" axes onto the eight Plutchik emotions. Axes with no Plutchik equivalent
     * (serenity, empowerment, playfulness, intensity, edginess, seriousness) are dropped.
     */
    private EmotionalProfile buildEmotionalProfile(EmotionalProfileDTO vibe, Instant now) {
        EmotionVector vector = EmotionVector.builder().build();
        if (vibe != null) {
            vector.setWeight(ProfileEmotions.JOY, normalise(vibe.getJoy()));
            vector.setWeight(ProfileEmotions.TRUST, normalise(vibe.getWarmth()));
            vector.setWeight(ProfileEmotions.FEAR, 0.0);
            vector.setWeight(ProfileEmotions.SURPRISE, normalise(vibe.getExcitement()));
            vector.setWeight(ProfileEmotions.SADNESS, normalise(vibe.getSadness()));
            vector.setWeight(ProfileEmotions.DISGUST, 0.0);
            vector.setWeight(ProfileEmotions.ANGER, normalise(vibe.getAnger()));
            vector.setWeight(ProfileEmotions.ANTICIPATION, normalise(vibe.getInspiration()));
        }
        return EmotionalProfile.builder()
                .emotionalModel("PLUTCHIK")
                .emotions(vector)
                .createdAt(now)
                .updatedAt(now)
                .build();
    }

    // --- entity -> DTO -------------------------------------------------------

    private CampaignResponseDTO toResponse(Campaign campaign) {
        List<PlatformRequirement> requirements = campaign.getPlatformRequirements() != null
                ? campaign.getPlatformRequirements()
                : new ArrayList<>();
        long followerMin = requirements.stream()
                .map(PlatformRequirement::getMinFollowersOrSubscribers)
                .filter(value -> value != null)
                .mapToLong(Double::longValue)
                .min()
                .orElse(0L);
        List<String> platforms = requirements.stream()
                .map(PlatformRequirement::getPlatform)
                .filter(platform -> platform != null)
                .map(Platform::getDisplayName)
                .toList();

        return CampaignResponseDTO.builder()
                .id(campaign.getId() != null ? campaign.getId().toString() : null)
                .campaignName(campaign.getName())
                .brand(campaign.getBrand() != null ? campaign.getBrand().getName() : null)
                .description(campaign.getDescription())
                .launchDate(campaign.getStartDate() != null ? campaign.getStartDate().toString() : null)
                .region(null)
                .platforms(platforms)
                .status(campaign.getStatus() != null ? campaign.getStatus().name() : null)
                .creatorCount(0)
                .followerMin(followerMin)
                .followerMax(DEFAULT_FOLLOWER_MAX)
                .emotionalProfile(toEmotionalProfileDTO(campaign.getTargetEmotionalProfile()))
                .build();
    }

    private EmotionalProfileDTO toEmotionalProfileDTO(EmotionalProfile profile) {
        EmotionalProfileDTO vibe = new EmotionalProfileDTO();
        if (profile == null || profile.getEmotions() == null) {
            return vibe;
        }
        EmotionVector vector = profile.getEmotions();
        vibe.setJoy(vector.getWeight(ProfileEmotions.JOY) * 100);
        vibe.setWarmth(vector.getWeight(ProfileEmotions.TRUST) * 100);
        vibe.setExcitement(vector.getWeight(ProfileEmotions.SURPRISE) * 100);
        vibe.setSadness(vector.getWeight(ProfileEmotions.SADNESS) * 100);
        vibe.setAnger(vector.getWeight(ProfileEmotions.ANGER) * 100);
        vibe.setInspiration(vector.getWeight(ProfileEmotions.ANTICIPATION) * 100);
        return vibe;
    }

    // --- helpers -------------------------------------------------------------

    private static LocalDate parseDate(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return LocalDate.parse(value);
    }

    /** Converts a 0-100 UI slider value to a 0.0-1.0 emotion weight, clamped to range. */
    private static double normalise(double uiValue) {
        double scaled = uiValue / 100.0;
        if (scaled < 0.0) {
            return 0.0;
        }
        if (scaled > 1.0) {
            return 1.0;
        }
        return scaled;
    }
}
