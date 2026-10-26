package com.vibematch.dto;

import java.util.UUID;

/**
 * Lightweight internal category or tag reading for keyword eligibility checks.
 *
 * @author Gabriel Chetty
 */
public record CreatorKeywordText(UUID creatorId, String text) {}
