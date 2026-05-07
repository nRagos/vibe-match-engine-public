package com.vibematch.model.enums;

import lombok.Getter;

/**
 * Enumeration of social media platforms supported by the VibeMatch platform.
 * 
 * @author Karabo Motsileng
 * @version 1.0
 * @since 2026-05-07
 */
@Getter
public enum Platform {
    TIKTOK("TikTok"),
    INSTAGRAM("Instagram"),
    YOUTUBE("YouTube");

    private final String displayName;

    Platform(String displayName) {
        this.displayName = displayName;
    }
}
