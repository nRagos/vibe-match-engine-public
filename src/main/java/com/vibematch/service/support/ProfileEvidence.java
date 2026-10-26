package com.vibematch.service.support;

import com.vibematch.dto.EvidenceCoverage;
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
            if (candidate.getId() != null && candidate.getAnalysisState() == YoutubeAnalysisState.ANALYSED
                    && candidate.getSourceSnapshot() != null && EmotionBlend.VERSION.equals(candidate.getMappingVersion())) {
                unique.put(candidate.getId(), candidate);
            }
        }
        return unique.values().stream().sorted(Comparator.comparing(YoutubeShortCandidate::getPublishedAt,
                Comparator.nullsLast(Comparator.naturalOrder())).thenComparing(YoutubeShortCandidate::getYoutubeVideoId,
                Comparator.nullsLast(Comparator.naturalOrder()))).toList();
    }

    /** Counts the already-filtered history returned by {@link #contributingVideos}. */
    public static EvidenceCoverage coverage(List<YoutubeShortCandidate> contributors) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String source : List.of("gemini", "imentivAudio", "imentivText")) {
            int count = 0;
            for (var video : contributors) {
                var snapshot = video.getSourceSnapshot();
                var reading = snapshot.sources().get(source);
                if (reading != null && "READY".equals(reading.status()) && snapshot.effectiveWeights().values().stream()
                        .anyMatch(weights -> weights.getOrDefault(source, 0.0) > 0)) count++;
            }
            counts.put(source, count);
        }
        Instant latest = contributors.stream().map(YoutubeShortCandidate::getAnalysedAt).filter(Objects::nonNull)
                .max(Comparator.naturalOrder()).orElse(null);
        return new EvidenceCoverage(contributors.size(), latest, counts, EmotionBlend.VERSION);
    }
}
