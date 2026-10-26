package com.vibematch.dto;

import java.util.UUID;

/**
 * Saved video metadata used for keyword eligibility, independent of analysis state.
 *
 * @author Gabriel Chetty
 */
public record CreatorKeywordVideo(UUID creatorId, String title, String description) {}
