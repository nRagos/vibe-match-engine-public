package com.vibematch.service.youtube;

import com.vibematch.config.YoutubeApiProperties;
import com.vibematch.dto.youtube.YoutubeChannelSyncRequest;
import com.vibematch.dto.youtube.YoutubeChannelSyncResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Coordinates a YouTube channel scan, Shorts classification, and persistence.
 * <p>
 * Handles are normalised before the provider call, while the classified results
 * are ordered from oldest to newest so later analysis can apply recency weighting
 * deterministically.
 * </p>
 *
 * @author Gabriel Chetty
 * @version 2.0
 * @since 2026-08-09
 */
@Service
public class YoutubeChannelSyncService {

    private static final Pattern HANDLE_PATTERN =
            Pattern.compile("^[A-Za-z0-9._-]{3,100}$");
    private static final Pattern HANDLE_URL_PATTERN =
            Pattern.compile("^(?:https?://)?(?:www\\.)?youtube\\.com/@([^/?#]+).*$", Pattern.CASE_INSENSITIVE);

    private final YoutubeDataApiClient youtubeDataApiClient;
    private final YoutubeShortClassifier classifier;
    private final YoutubeChannelSyncPersistenceService persistenceService;
    private final YoutubeApiProperties properties;
    private final Clock clock;

    /**
     * Creates the production synchronisation service using the system UTC clock.
     *
     * @param youtubeDataApiClient client used to retrieve channel and upload metadata
     * @param classifier classifier used to identify likely Shorts
     * @param persistenceService transaction boundary for account and candidate updates
     * @param properties YouTube integration limits and credentials
     */
    @Autowired
    public YoutubeChannelSyncService(
            YoutubeDataApiClient youtubeDataApiClient,
            YoutubeShortClassifier classifier,
            YoutubeChannelSyncPersistenceService persistenceService,
            YoutubeApiProperties properties) {
        this(youtubeDataApiClient, classifier, persistenceService, properties, Clock.systemUTC());
    }

    /** Creates a synchronisation service with an injectable clock for deterministic tests. */
    YoutubeChannelSyncService(
            YoutubeDataApiClient youtubeDataApiClient,
            YoutubeShortClassifier classifier,
            YoutubeChannelSyncPersistenceService persistenceService,
            YoutubeApiProperties properties,
            Clock clock) {
        this.youtubeDataApiClient = youtubeDataApiClient;
        this.classifier = classifier;
        this.persistenceService = persistenceService;
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * Scans a channel and persists every upload that satisfies the Shorts rules.
     *
     * @param request channel handle, optional creator linkage, and scan depth
     * @return channel statistics and discovered candidates from the completed sync
     * @throws IllegalArgumentException if the handle or requested scan depth is invalid
     * @throws YoutubeApiException if the YouTube Data API call fails
     */
    public YoutubeChannelSyncResponse sync(YoutubeChannelSyncRequest request) {
        String handle = normalizeHandle(request.handle());
        int maxUploads = resolveMaxUploads(request);

        YoutubeChannelScan scan = youtubeDataApiClient.scanChannel(handle, maxUploads);
        List<ClassifiedYoutubeVideo> classified = scan.videos().stream()
                .map(video -> classifier.classify(video)
                        .map(result -> new ClassifiedYoutubeVideo(video, result))
                        .orElse(null))
                .filter(java.util.Objects::nonNull)
                // Stable chronological order is the contract used by batch analysis and
                // recency weighting; the provider's playlist order must not leak through.
                .sorted(Comparator
                        .comparing((ClassifiedYoutubeVideo item) -> item.video().publishedAt())
                        .thenComparing(item -> item.video().videoId()))
                .toList();

        return persistenceService.persist(
                request,
                handle,
                scan,
                classified,
                Instant.now(clock));
    }

    /** Resolves and validates the request override before falling back to configuration. */
    private int resolveMaxUploads(YoutubeChannelSyncRequest request) {
        Integer requestedMaxVideos = request.maxVideos();
        if (requestedMaxVideos != null) {
            if (requestedMaxVideos < 1 || requestedMaxVideos > 100) {
                throw new IllegalArgumentException("maxVideos must be between 1 and 100.");
            }
            return requestedMaxVideos;
        }
        return Math.max(1, Math.min(100, properties.getMaxUploadsPerSync()));
    }

    /**
     * Converts an {@code @handle} or supported channel URL into the lower-case
     * handle accepted by the provider client.
     *
     * @param suppliedHandle handle or {@code youtube.com/@handle} URL
     * @return validated handle without the leading {@code @}
     * @throws IllegalArgumentException if the value is blank or malformed
     */
    String normalizeHandle(String suppliedHandle) {
        if (!StringUtils.hasText(suppliedHandle)) {
            throw new IllegalArgumentException("YouTube handle must not be blank.");
        }

        String value = suppliedHandle.trim();
        Matcher urlMatcher = HANDLE_URL_PATTERN.matcher(value);
        if (urlMatcher.matches()) {
            value = urlMatcher.group(1);
        }
        if (value.startsWith("@")) {
            value = value.substring(1);
        }

        if (!HANDLE_PATTERN.matcher(value).matches()) {
            throw new IllegalArgumentException("Invalid YouTube handle: " + suppliedHandle);
        }
        return value.toLowerCase(Locale.ROOT);
    }
}
