package com.vibematch.dto.youtube;

import java.util.List;
import java.util.Map;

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
