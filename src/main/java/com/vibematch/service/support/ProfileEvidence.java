package com.vibematch.service.support;

import com.vibematch.dto.EvidenceCoverage;
import com.vibematch.dto.youtube.EmotionAnalysisSnapshot;
import com.vibematch.model.YoutubeShortCandidate;
import com.vibematch.model.enums.YoutubeAnalysisState;
import java.time.Instant;
import java.util.*;

/**
 * Keeps creator-profile membership and evidence coverage on the same video history.
 * <p>
 * Only distinct, analysed candidates with a snapshot from the current blend version
 * contribute. Publication ordering makes recency-weighted rebuilding deterministic.
 * Source counts reflect positive effective contribution, including measured zero
 * strength, rather than merely the presence of a provider response.
 * </p>
 *
 * @author Gabriel Chetty
 */
public final class ProfileEvidence {
    private ProfileEvidence() {}

    public static List<YoutubeShortCandidate> contributingVideos(Collection<YoutubeShortCandidate> candidates) {
        Map<UUID, YoutubeShortCandidate> unique = new LinkedHashMap<>();
        for (var candidate : candidates) {
            if (candidate.getId() != null && snapshotForProfile(candidate) != null) {
                unique.put(candidate.getId(), candidate);
            }
        }
        return unique.values().stream().sorted(Comparator.comparing(YoutubeShortCandidate::getPublishedAt,
                Comparator.nullsLast(Comparator.naturalOrder())).thenComparing(YoutubeShortCandidate::getYoutubeVideoId,
                Comparator.nullsLast(Comparator.naturalOrder()))).toList();
    }

    public static boolean isComplete(EmotionAnalysisSnapshot snapshot) {
        return snapshot != null && EmotionBlend.VERSION.equals(snapshot.mappingVersion())
                && snapshot.contentScores() != null
                && Arrays.stream(com.vibematch.model.enums.ProfileEmotions.values()).allMatch(emotion ->
                EmotionProfiles.isUnit(snapshot.contentScores().get(emotion.name().toLowerCase(Locale.ROOT))));
    }

    /**
     * A reading that measured at least one emotion. Partial readings still count for the
     * emotions they measured; the profile rebuild leaves the other emotions to earlier items.
     */
    public static boolean isUsable(EmotionAnalysisSnapshot snapshot) {
        if (snapshot == null || !EmotionBlend.VERSION.equals(snapshot.mappingVersion()) || snapshot.contentScores() == null)
            return false;
        boolean measured = false;
        for (var emotion : com.vibematch.model.enums.ProfileEmotions.values()) {
            Double value = snapshot.contentScores().get(emotion.name().toLowerCase(Locale.ROOT));
            if (value == null) continue;
            if (!EmotionProfiles.isUnit(value)) return false;
            measured = true;
        }
        return measured;
    }

    /**
     * The reading a video contributes to its creator's profile. A partial refresh does not
     * replace an older complete measurement; otherwise any usable reading counts.
     */
    public static EmotionAnalysisSnapshot snapshotForProfile(YoutubeShortCandidate video) {
        boolean currentEligible = (video.getAnalysisState() == YoutubeAnalysisState.ANALYSED
                || (video.getAnalysisState() == YoutubeAnalysisState.FAILED || video.getAnalysisState() == YoutubeAnalysisState.ANALYSING)
                && video.getAnalysedAt() != null)
                && EmotionBlend.VERSION.equals(video.getMappingVersion());
        if (currentEligible && isComplete(video.getSourceSnapshot()))
            return video.getSourceSnapshot();
        if (video.getAnalysisState() != YoutubeAnalysisState.PENDING
                && video.getPreviousAnalysedAt() != null && isComplete(video.getPreviousAnalysis()))
            return video.getPreviousAnalysis();
        if (currentEligible && isUsable(video.getSourceSnapshot()))
            return video.getSourceSnapshot();
        return null;
    }

    public static Instant analysisTimeForProfile(YoutubeShortCandidate video) {
        return snapshotForProfile(video) == video.getSourceSnapshot() ? video.getAnalysedAt() : video.getPreviousAnalysedAt();
    }

    /** Counts the already-filtered history returned by {@link #contributingVideos}. */
    public static EvidenceCoverage coverage(List<YoutubeShortCandidate> contributors) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        Map<String, List<String>> inputKinds = new LinkedHashMap<>();
        List<String> sourceKeys = new ArrayList<>(List.of("gemini", "imentivAudio", "imentivText"));
        if (contributors.stream().map(ProfileEvidence::snapshotForProfile).filter(Objects::nonNull)
                .anyMatch(snapshot -> snapshot.sources().containsKey("imentivVisual"))) sourceKeys.add("imentivVisual");
        for (String source : sourceKeys) {
            int count = 0;
            Set<String> kinds = new TreeSet<>();
            for (var video : contributors) {
                var snapshot = snapshotForProfile(video);
                var reading = snapshot.sources().get(source);
                if (reading != null && "READY".equals(reading.status()) && snapshot.effectiveWeights().values().stream()
                        .anyMatch(weights -> weights.getOrDefault(source, 0.0) > 0)) {
                    count++;
                    if (reading.inputKind() != null) kinds.add(reading.inputKind());
                }
            }
            counts.put(source, count);
            inputKinds.put(source, List.copyOf(kinds));
        }
        Instant latest = contributors.stream().map(ProfileEvidence::analysisTimeForProfile).filter(Objects::nonNull)
                .max(Comparator.naturalOrder()).orElse(null);
        return new EvidenceCoverage(contributors.size(), latest, counts, EmotionBlend.VERSION, inputKinds);
    }
}
