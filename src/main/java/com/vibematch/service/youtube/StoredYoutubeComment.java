package com.vibematch.service.youtube;

import java.time.Instant;

/** The entire persisted per-comment shape. Audience reactions are not transcript signals. */
public record StoredYoutubeComment(String commentId, String text, Instant publishedAt, Instant updatedAt) {}
