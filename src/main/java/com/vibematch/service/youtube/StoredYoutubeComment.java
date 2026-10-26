package com.vibematch.service.youtube;

import java.time.Instant;

/**
 * Stores the public comment identifier, original text, and publication/edit times.
 * <p>
 * These are audience reactions to a video, rather than a transcript or a direct
 * measurement of the creator's communicated tone.
 * </p>
 *
 * @author Gabriel Chetty
 */
public record StoredYoutubeComment(String commentId, String text, Instant publishedAt, Instant updatedAt) {}
