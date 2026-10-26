package com.vibematch.dto.gemini;

public record GeminiTimelineInterval(@com.fasterxml.jackson.annotation.JsonProperty(required=true) double startSeconds, @com.fasterxml.jackson.annotation.JsonProperty(required=true) double endSeconds, @com.fasterxml.jackson.annotation.JsonProperty(required=true) PlutchikScores scores) {}
