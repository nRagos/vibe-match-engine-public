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
    TIKTOK("TikTok", "Followers"),
    INSTAGRAM("Instagram", "Followers"),
    YOUTUBE("YouTube", "Subscribers");

    private final String displayName;
    private final String followerTerm;

    Platform(String displayName, String followerTerm) {
        this.displayName = displayName;
        this.followerTerm = followerTerm;
    }
}
