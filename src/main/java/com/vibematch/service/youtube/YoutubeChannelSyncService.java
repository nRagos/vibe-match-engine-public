package com.vibematch.service.youtube;

import com.vibematch.config.YoutubeApiProperties;
import com.vibematch.dto.youtube.YoutubeChannelSyncRequest;
import com.vibematch.dto.youtube.YoutubeChannelSyncResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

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

    @Autowired
    public YoutubeChannelSyncService(
            YoutubeDataApiClient youtubeDataApiClient,
            YoutubeShortClassifier classifier,
            YoutubeChannelSyncPersistenceService persistenceService,
            YoutubeApiProperties properties) {
        this(youtubeDataApiClient, classifier, persistenceService, properties, Clock.systemUTC());
    }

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

    public YoutubeChannelSyncResponse sync(YoutubeChannelSyncRequest request) {
        String handle = normalizeHandle(request.handle());
        int maxUploads = resolveMaxUploads(request);

        YoutubeChannelScan scan = youtubeDataApiClient.scanChannel(handle, maxUploads);
        List<ClassifiedYoutubeVideo> classified = scan.videos().stream()
                .map(video -> classifier.classify(video)
                        .map(result -> new ClassifiedYoutubeVideo(video, result))
                        .orElse(null))
                .filter(java.util.Objects::nonNull)
                .limit(10)
                .toList();

        return persistenceService.persist(
                request,
                handle,
                scan,
                classified,
                Instant.now(clock));
    }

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
