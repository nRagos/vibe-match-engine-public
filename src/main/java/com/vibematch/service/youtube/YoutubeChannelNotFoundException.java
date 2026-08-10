package com.vibematch.service.youtube;

/**
 * Indicates that YouTube returned no channel for a supplied handle.
 *
 * @author Gabriel Chetty
 * @version 2.0
 * @since 2026-08-09
 */
public class YoutubeChannelNotFoundException extends YoutubeApiException {

    /**
     * Creates a channel-not-found failure.
     *
     * @param message description containing the unresolved handle
     */
    public YoutubeChannelNotFoundException(String message) {
        super(message);
    }
}
