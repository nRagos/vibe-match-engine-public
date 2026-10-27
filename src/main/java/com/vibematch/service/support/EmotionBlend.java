package com.vibematch.service.support;

import com.vibematch.dto.*;
import com.vibematch.dto.gemini.*;
import com.vibematch.dto.imentiv.ImentivAudioSegment;
import com.vibematch.dto.imentiv.ImentivVisualFrame;
import com.vibematch.dto.youtube.*;
import com.vibematch.model.enums.ProfileEmotions;
import com.vibematch.service.mapper.ImentivPlutchikMapping;
import java.util.*;

/**
 * Shares source blending between persisted analysis, profile rebuilds, and timelines.
 * <p>
 * Base weights are relative contributions, not percentages that must total one.
 * Each emotion renormalises across the sources that actually measured it; a real
 * zero participates while a missing reading does not. Timelines blend only timed
 * video and voice observations, excluding whole-summary text analysis.
 * </p>
 *
 * @author Gabriel Chetty
 */
public final class EmotionBlend {
    public static final String VERSION = "plutchik-blend-v2/" + ImentivPlutchikMapping.VERSION;
    public static final Map<String, Double> BASE_WEIGHTS = Map.of("gemini", .6, "imentivVisual", .6, "imentivAudio", .4, "imentivText", .2);
    public record Result(Map<String, Double> scores, Map<String, Map<String, Double>> weights) {}
    private EmotionBlend() {}
    public static Map<String, Double> named(PlutchikScores scores) {
        Map<String, Double> result = new LinkedHashMap<>();
        double[] values = {scores.joy(), scores.trust(), scores.fear(), scores.surprise(), scores.sadness(), scores.disgust(), scores.anger(), scores.anticipation()};
        int i = 0;
        for (var emotion : ProfileEmotions.values()) {
            double value = values[i++];
            if (!EmotionProfiles.isUnit(value)) throw new IllegalArgumentException("Invalid Gemini score");
            result.put(emotion.name().toLowerCase(Locale.ROOT), value);
        }
        return result;
    }
    public static Map<String, Double> missing() { return EmotionProfiles.named(Map.of()); }
    /** Retains effective weights per emotion so source coverage can count actual contributions. */
    public static Result blend(Map<String, Map<String, Double>> sources, Map<String, Double> weights) {
        if (weights.getOrDefault("gemini", 0.0) > 0 && weights.getOrDefault("imentivVisual", 0.0) > 0
                && measured(sources.get("gemini")) && measured(sources.get("imentivVisual")))
            throw new IllegalArgumentException("Only one visual provider can contribute to an analysis.");
        Map<String, Double> result = new LinkedHashMap<>();
        Map<String, Map<String, Double>> effective = new LinkedHashMap<>();
        for (var e : ProfileEmotions.values()) {
            String key = e.name().toLowerCase(Locale.ROOT);
            double total = 0, numerator = 0;
            Map<String, Double> used = new LinkedHashMap<>();
            for (var source : sources.entrySet()) {
                Double value = source.getValue().get(key);
                double weight = weights.getOrDefault(source.getKey(), 0.0);
                if (value == null || weight <= 0) continue;
                if (!EmotionProfiles.isUnit(value) || !Double.isFinite(weight)) throw new IllegalArgumentException("Invalid blend input");
                numerator += weight * value; total += weight; used.put(source.getKey(), weight);
            }
            result.put(key, total == 0 ? null : numerator / total);
            final double denominator = total;
            used.replaceAll((source, weight) -> weight / denominator);
            effective.put(key, used);
        }
        return new Result(result, effective);
    }
    public static EmotionAnalysisSnapshot snapshot(YoutubeVideoEmotionAnalysisResult gemini,
            ProviderEmotionResult audio, ProviderEmotionResult text) {
        return snapshot(gemini, audio, text, "GEMINI_SUMMARY");
    }
    public static EmotionAnalysisSnapshot snapshot(YoutubeVideoEmotionAnalysisResult gemini,
            ProviderEmotionResult audio, ProviderEmotionResult text, String textInputKind) {
        return snapshot(gemini, null, audio, text, textInputKind);
    }
    /** Imentiv facial readings occupy the existing visual slot; they never masquerade as Gemini. */
    public static EmotionAnalysisSnapshot snapshot(YoutubeVideoEmotionAnalysisResult gemini,
            ProviderEmotionResult visual, ProviderEmotionResult audio, ProviderEmotionResult text, String textInputKind) {
        Map<String, EmotionAnalysisSnapshot.Source> sources = new LinkedHashMap<>();
        sources.put("gemini", gemini == null
                ? new EmotionAnalysisSnapshot.Source("UNAVAILABLE", missing(), null, "VIDEO", List.of())
                : new EmotionAnalysisSnapshot.Source("READY", named(gemini.aggregateScores()), gemini.model(), "VIDEO", List.of()));
        if (visual != null) sources.put("imentivVisual", source(visual, "FACIAL_EXPRESSIONS"));
        sources.put("imentivAudio", source(audio, "VOICE"));
        sources.put("imentivText", source(text, textInputKind));
        Map<String, Map<String, Double>> scores = new LinkedHashMap<>();
        sources.forEach((key, source) -> scores.put(key, source.scores()));
        Result blended = blend(scores, BASE_WEIGHTS);
        return new EmotionAnalysisSnapshot(VERSION, sources, blended.scores(), blended.weights());
    }
    private static EmotionAnalysisSnapshot.Source source(ProviderEmotionResult result, String kind) {
        return result == null || result.output() == null ? new EmotionAnalysisSnapshot.Source(result == null ? "SKIPPED" : result.status(), missing(), null, kind, List.of())
                : new EmotionAnalysisSnapshot.Source("READY", EmotionProfiles.named(result.output().emotionScores()),
                        result.providerId(), kind, result.nativeObservations());
    }
    /** Integrate on disjoint time spans, averaging concurrent speakers before duration weighting. */
    public static VideoTimeline timeline(double duration, List<GeminiTimelineInterval> gemini, List<ImentivAudioSegment> audio) {
        return timeline(duration, gemini, audio, List.of());
    }
    public static VideoTimeline timeline(double duration, List<GeminiTimelineInterval> gemini,
            List<ImentivAudioSegment> audio, List<ImentivVisualFrame> visual) {
        if (!Double.isFinite(duration) || duration <= 0 || duration > 180) return VideoTimeline.missing(duration);
        if (gemini != null && !gemini.isEmpty() && visual != null && !visual.isEmpty())
            throw new IllegalArgumentException("Only one visual provider can supply a video timeline.");
        var intervals = new ArrayList<VideoTimeline.Interval>();
        List<GeminiTimelineInterval> validGemini = gemini == null ? List.of() : gemini.stream().filter(g -> g != null
                && Double.isFinite(g.startSeconds()) && Double.isFinite(g.endSeconds()) && g.startSeconds() >= 0
                && Math.abs(g.startSeconds() / 2 - Math.rint(g.startSeconds() / 2)) < .0001
                && Math.abs(g.endSeconds() - Math.min(duration, g.startSeconds() + 2)) < .001 && g.scores() != null).limit(90).toList();
        List<ImentivAudioSegment> validAudio = audio == null ? List.of() : audio.stream().filter(a -> a != null
                && a.startMillis() != null && a.endMillis() != null && Double.isFinite(a.startMillis()) && Double.isFinite(a.endMillis()) && a.startMillis() >= 0
                && a.endMillis() > a.startMillis() && a.startMillis() < duration * 1000 && a.emotions() != null).limit(1000).distinct().toList();
        List<VisualSpan> validVisual = visualSpans(visual, duration);
        String visualProvider = !validGemini.isEmpty() ? "gemini" : !validVisual.isEmpty() ? "imentivVisual" : null;
        for (double start = 0; start < duration; start += 2) {
            double end = Math.min(duration, start + 2);
            var gScores = timedGemini(validGemini, start, end);
            var a = timedAudio(validAudio, start, end);
            var v = timedVisual(validVisual, start, end);
            boolean imentivVisual = "imentivVisual".equals(visualProvider);
            double visualCoverage = imentivVisual ? v.coverage : measured(gScores) ? 1 : 0;
            Result blended = blend(Map.of("gemini", gScores, "imentivVisual", v.scores, "imentivAudio", a.scores),
                    Map.of("gemini", .6, "imentivVisual", .6 * v.coverage, "imentivAudio", .4 * a.coverage));
            intervals.add(new VideoTimeline.Interval(start, end, imentivVisual ? Map.of() : compact(gScores),
                    compact(a.scores), Math.round(a.coverage * 1000) / 1000.0, compact(blended.scores),
                    imentivVisual ? compact(v.scores) : null, Math.round(visualCoverage * 1000) / 1000.0));
        }
        boolean any = intervals.stream().anyMatch(i -> i.scores().values().stream().anyMatch(Objects::nonNull));
        return new VideoTimeline(any ? "READY" : "NOT_GENERATED", VERSION, duration, 2, intervals, null, null, visualProvider);
    }
    private static boolean measured(Map<String, Double> scores) {
        return scores != null && scores.values().stream().anyMatch(Objects::nonNull);
    }
    private record VisualSpan(double start, double end, Map<String, Double> scores) {}
    private record TimedVisual(Map<String, Double> scores, double coverage) {}
    private static List<VisualSpan> visualSpans(List<ImentivVisualFrame> frames, double duration) {
        if (frames == null) return List.of();
        Map<Double, List<ImentivVisualFrame>> unique = new TreeMap<>();
        frames.stream().filter(frame -> frame != null && Double.isFinite(frame.timestampSeconds())
                && frame.timestampSeconds() >= 0 && frame.timestampSeconds() < duration && frame.faces() != null)
                .limit(1000).forEach(frame -> unique.computeIfAbsent(frame.timestampSeconds(), ignored -> new ArrayList<>()).add(frame));
        var spans = new ArrayList<VisualSpan>();
        unique.forEach((time, atTime) -> {
            // Duplicate frame positions have no unambiguous facial observation.
            if (atTime.size() != 1) return;
            List<Map<ProfileEmotions, Double>> faces = new ArrayList<>();
            for (Map<String, Double> face : atTime.getFirst().faces()) {
                if (face == null) continue;
                try {
                    // The six supported facial axes share these native aliases with voice.
                    var mapped = ImentivPlutchikMapping.audio(face);
                    if (!mapped.isEmpty()) faces.add(mapped);
                } catch (IllegalArgumentException ignored) { /* An invalid face supplies no measurement. */ }
            }
            var scores = missing();
            for (var emotion : ProfileEmotions.values()) {
                var average = faces.stream().map(face -> face.get(emotion)).filter(Objects::nonNull)
                        .mapToDouble(Double::doubleValue).average();
                if (average.isPresent()) scores.put(emotion.name().toLowerCase(Locale.ROOT), average.getAsDouble());
            }
            if (measured(scores)) spans.add(new VisualSpan(time, Math.min(duration, time + 1), scores));
        });
        return spans;
    }
    private static TimedVisual timedVisual(List<VisualSpan> frames, double start, double end) {
        TreeSet<Double> cuts = new TreeSet<>(List.of(start, end));
        var overlaps = frames.stream().filter(frame -> frame.start < end && frame.end > start).toList();
        overlaps.forEach(frame -> { cuts.add(Math.max(start, frame.start)); cuts.add(Math.min(end, frame.end)); });
        var points = new ArrayList<>(cuts);
        Map<String, Double> totals = new HashMap<>(), measuredTime = new HashMap<>();
        double coverage = 0;
        for (int i = 1; i < points.size(); i++) {
            double left = points.get(i - 1), right = points.get(i), mid = (left + right) / 2;
            var active = overlaps.stream().filter(frame -> frame.start <= mid && frame.end > mid).toList();
            // At one frame per second, overlapping sample spans are ambiguous; never double-count them.
            if (active.size() != 1) continue;
            coverage += right - left;
            active.getFirst().scores.forEach((emotion, value) -> {
                if (value != null) { totals.merge(emotion, value * (right - left), Double::sum); measuredTime.merge(emotion, right - left, Double::sum); }
            });
        }
        var scores = missing();
        totals.forEach((emotion, value) -> scores.put(emotion, value / measuredTime.get(emotion)));
        return new TimedVisual(scores, Math.min(1, coverage / (end - start)));
    }
    private static Map<String, Double> compact(Map<String, Double> scores) {
        var result = new LinkedHashMap<String, Double>();
        scores.forEach((key, value) -> result.put(key, value == null ? null : Math.round(value * 1000) / 1000.0));
        return result;
    }
    private static Map<String, Double> timedGemini(List<GeminiTimelineInterval> list, double start, double end) {
        // A bin must be covered by one unambiguous provider interval; do not invent readings in gaps.
        var matching = list.stream().filter(g -> g.startSeconds() <= start + .001 && g.endSeconds() >= end - .001).toList();
        if (matching.size() != 1) return missing();
        try { return named(matching.getFirst().scores()); } catch (IllegalArgumentException ex) { return missing(); }
    }
    private record TimedAudio(Map<String, Double> scores, double coverage) {}
    private static TimedAudio timedAudio(List<ImentivAudioSegment> list, double start, double end) {
        // Split at every segment edge so overlapping speakers cannot double-count elapsed time.
        TreeSet<Double> cuts = new TreeSet<>(List.of(start, end));
        var overlaps = list.stream().filter(a -> a.startMillis()/1000 < end && a.endMillis()/1000 > start).toList();
        overlaps.forEach(a -> { cuts.add(Math.max(start, a.startMillis()/1000)); cuts.add(Math.min(end, a.endMillis()/1000)); });
        var points = new ArrayList<>(cuts);
        Map<String, Double> totals = new HashMap<>(), measured = new HashMap<>();
        double coverage = 0;
        for (int i = 1; i < points.size(); i++) {
            double left = points.get(i-1), right = points.get(i), mid = (left + right)/2;
            Map<Integer, List<Map<ProfileEmotions, Double>>> speakers = new LinkedHashMap<>();
            for (var segment : overlaps) if (segment.startMillis()/1000 <= mid && segment.endMillis()/1000 > mid) {
                try {
                    var mapped = ImentivPlutchikMapping.audio(ImentivPlutchikMapping.nativeScores(segment.emotions()));
                    if (!mapped.isEmpty()) speakers.computeIfAbsent(segment.speakerId(), ignored -> new ArrayList<>()).add(mapped);
                }
                catch (IllegalArgumentException ignored) { /* Invalid optional segment contributes no measurement. */ }
            }
            if (speakers.isEmpty()) continue;
            coverage += right - left;
            for (var emotion : ProfileEmotions.values()) {
                var values = speakers.values().stream().map(readings -> readings.stream().map(m -> m.get(emotion)).filter(Objects::nonNull)
                        .mapToDouble(Double::doubleValue).average()).filter(java.util.OptionalDouble::isPresent).map(java.util.OptionalDouble::getAsDouble).toList();
                if (values.isEmpty()) continue;
                String key = emotion.name().toLowerCase(Locale.ROOT);
                totals.merge(key, values.stream().mapToDouble(Double::doubleValue).average().orElseThrow() * (right-left), Double::sum);
                measured.merge(key, right-left, Double::sum);
            }
        }
        Map<String, Double> result = missing();
        totals.forEach((key, value) -> result.put(key, value / measured.get(key)));
        return new TimedAudio(result, Math.min(1, coverage/(end-start)));
    }
}
