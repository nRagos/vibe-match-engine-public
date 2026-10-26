package com.vibematch.dto.youtube;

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
        int intervalSeconds, List<Interval> intervals, String analysisState, String failureDetails) {
    public VideoTimeline(String status, String mappingVersion, double durationSeconds, int intervalSeconds, List<Interval> intervals) {
        this(status, mappingVersion, durationSeconds, intervalSeconds, intervals, null, null);
    }
    public VideoTimeline withAnalysisStatus(String state, String failure) {
        return new VideoTimeline(status, mappingVersion, durationSeconds, intervalSeconds, intervals, state, failure);
    }
    public record Interval(double startSeconds, double endSeconds, Map<String, Double> geminiScores,
            Map<String, Double> audioScores, double audioCoverage, Map<String, Double> scores) {}
    public static VideoTimeline missing(double duration) {
        return new VideoTimeline("NOT_GENERATED", null, duration, 2, List.of());
    }
}
