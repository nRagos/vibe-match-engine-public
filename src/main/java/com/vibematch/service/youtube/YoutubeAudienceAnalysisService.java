package com.vibematch.service.youtube;

import com.vibematch.model.enums.ProfileEmotions;
import com.vibematch.service.ImentivTextEmotionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

/**
 * Reads the audience's emotion from a Short's public comments with Imentiv text analysis,
 * and keeps a comment-weighted audience profile per creator.
 * <p>
 * A complementary insight for people reviewing a shortlist: it never feeds creator
 * scoring, the creator emotional profile, or campaign matching. Only aggregate scores
 * are stored; comment text stays in the expiring comment-preparation dataset.
 * </p>
 */
@Service
public class YoutubeAudienceAnalysisService {
    private static final Logger log = LoggerFactory.getLogger(YoutubeAudienceAnalysisService.class);

    private final ImentivTextEmotionService imentiv;
    private final YoutubeAudienceStore store;
    private final boolean enabled;
    private final int minComments;
    private final int maxChars;
    private final Clock clock;

    @Autowired
    public YoutubeAudienceAnalysisService(
            @Nullable ImentivTextEmotionService imentiv,
            YoutubeAudienceStore store,
            @Value("${imentiv.audience.enabled:true}") boolean enabled,
            @Value("${imentiv.audience.min-comments:5}") int minComments,
            @Value("${imentiv.audience.max-chars:20000}") int maxChars) {
        this(imentiv, store, enabled, minComments, maxChars, Clock.systemUTC());
    }

    YoutubeAudienceAnalysisService(@Nullable ImentivTextEmotionService imentiv, YoutubeAudienceStore store,
                                   boolean enabled, int minComments, int maxChars, Clock clock) {
        this.imentiv = imentiv;
        this.store = store;
        this.enabled = enabled;
        this.minComments = minComments;
        this.maxChars = maxChars;
        this.clock = clock;
    }

    public boolean isEnabled() {
        return enabled && imentiv != null && imentiv.isEnabled();
    }

    /** The text sent to Imentiv: one usable comment per line, each ending in sentence punctuation. */
    record AudienceText(String text, int commentCount, boolean truncated) {}

    /**
     * Analyses one Short's comments and refreshes its creator's audience profile.
     * Skips quietly when disabled or when there are too few usable comments.
     */
    public void analyse(UUID candidateId, List<StoredYoutubeComment> comments) {
        if (!isEnabled()) return;
        AudienceText audience = buildText(comments, maxChars);
        if (audience.commentCount() < minComments) {
            log.info("Skipping audience analysis for candidate {}: {} usable comments (minimum {}).",
                    candidateId, audience.commentCount(), minComments);
            return;
        }
        UUID creatorId = store.creatorIdForCandidate(candidateId)
                .orElseThrow(() -> new YoutubeCandidateNotFoundException("YouTube Short candidate not found: " + candidateId));

        var detailed = imentiv.analyseTextDetailed(candidateId, audience.text(), null);
        Map<String, Double> plutchik = new LinkedHashMap<>();
        detailed.output().emotionScores().forEach((emotion, value) -> plutchik.put(key(emotion), value));
        Instant now = clock.instant();
        store.saveShort(candidateId, new YoutubeAudienceStore.Scores(audience.commentCount(), plutchik,
                detailed.rawEmotions()), audience.truncated(), now);

        List<YoutubeAudienceStore.Scores> shorts = store.shortsForCreator(creatorId);
        store.saveCreator(creatorId, shorts.size(), rollup(shorts), now);
        log.info("Audience profile updated for creator {} from {} comments on candidate {}.",
                creatorId, audience.commentCount(), candidateId);
    }

    static AudienceText buildText(List<StoredYoutubeComment> comments, int maxChars) {
        StringBuilder text = new StringBuilder();
        int used = 0;
        boolean truncated = false;
        for (StoredYoutubeComment comment : comments) {
            String line = comment.text() == null ? "" : comment.text().replaceAll("\\s+", " ").trim();
            // emoji-only or punctuation-only comments carry nothing a text model can read
            if (line.codePoints().noneMatch(Character::isLetterOrDigit)) continue;
            if (".!?".indexOf(line.charAt(line.length() - 1)) < 0) line = line + ".";
            if (text.length() + line.length() + 1 > maxChars) {
                truncated = true;
                break;
            }
            text.append(line).append('\n');
            used++;
        }
        return new AudienceText(text.toString().trim(), used, truncated);
    }

    /** Comment-count-weighted mean of each score across the creator's analysed Shorts. */
    static YoutubeAudienceStore.Scores rollup(List<YoutubeAudienceStore.Scores> shorts) {
        int comments = shorts.stream().mapToInt(YoutubeAudienceStore.Scores::commentCount).sum();
        return new YoutubeAudienceStore.Scores(comments,
                weightedMean(shorts, comments, YoutubeAudienceStore.Scores::plutchik),
                weightedMean(shorts, comments, YoutubeAudienceStore.Scores::raw));
    }

    private static Map<String, Double> weightedMean(List<YoutubeAudienceStore.Scores> shorts, int totalComments,
                                                    java.util.function.Function<YoutubeAudienceStore.Scores, Map<String, Double>> field) {
        Map<String, Double> sums = new TreeMap<>();
        for (YoutubeAudienceStore.Scores reading : shorts) {
            field.apply(reading).forEach((label, value) ->
                    sums.merge(label, value * reading.commentCount(), Double::sum));
        }
        sums.replaceAll((label, sum) -> sum / totalComments);
        return sums;
    }

    private static String key(ProfileEmotions emotion) {
        return emotion.name().toLowerCase();
    }
}
