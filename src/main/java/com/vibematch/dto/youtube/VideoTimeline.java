package com.vibematch.dto.youtube;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;
import java.util.Map;

/**
 * Carries time-local emotion readings for the video player, in seconds and unit strengths.
 * <p>
 * Intervals retain separate video and voice readings alongside the blended scores.
 * Audio coverage describes measured time within a bin, not confidence. Missing
 * readings remain unavailable instead of becoming measured zeroes. Whole-summary
 * text analysis has no timed observations and is excluded from this timeline.
 * </p>
 *
 * @author Gabriel Chetty
 */
public record VideoTimeline(String status, String mappingVersion, double durationSeconds,
        int intervalSeconds, List<Interval> intervals, String analysisState, String failureDetails,
        String visualProvider) {
    public VideoTimeline {
        if (visualProvider == null && intervals != null && intervals.stream().anyMatch(interval -> interval != null
                && interval.geminiScores() != null && interval.geminiScores().values().stream().anyMatch(java.util.Objects::nonNull)))
            visualProvider = "gemini";
    }
    public VideoTimeline(String status, String mappingVersion, double durationSeconds, int intervalSeconds, List<Interval> intervals) {
        this(status, mappingVersion, durationSeconds, intervalSeconds, intervals, null, null, null);
    }
    public VideoTimeline(String status, String mappingVersion, double durationSeconds, int intervalSeconds,
            List<Interval> intervals, String analysisState, String failureDetails) {
        this(status, mappingVersion, durationSeconds, intervalSeconds, intervals, analysisState, failureDetails, null);
    }
    public VideoTimeline withAnalysisStatus(String state, String failure) {
        return new VideoTimeline(status, mappingVersion, durationSeconds, intervalSeconds, intervals, state, failure, visualProvider);
    }
    public record Interval(double startSeconds, double endSeconds, Map<String, Double> geminiScores,
            Map<String, Double> audioScores, double audioCoverage, Map<String, Double> scores,
            @JsonInclude(JsonInclude.Include.NON_NULL) Map<String, Double> visualScores, double visualCoverage) {
        public Interval {
            if (visualScores == null && geminiScores != null && geminiScores.values().stream().anyMatch(java.util.Objects::nonNull))
                visualCoverage = 1;
        }
        /** Legacy Gemini readings remain in their original field, avoiding duplicate stored score maps. */
        public Interval(double startSeconds, double endSeconds, Map<String, Double> geminiScores,
                Map<String, Double> audioScores, double audioCoverage, Map<String, Double> scores) {
            this(startSeconds, endSeconds, geminiScores, audioScores, audioCoverage, scores, null,
                    geminiScores != null && geminiScores.values().stream().anyMatch(java.util.Objects::nonNull) ? 1 : 0);
        }
    }
    public static VideoTimeline missing(double duration) {
        return new VideoTimeline("NOT_GENERATED", null, duration, 2, List.of());
    }
}
