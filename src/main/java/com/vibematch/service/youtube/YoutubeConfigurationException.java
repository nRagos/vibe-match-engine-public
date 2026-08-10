package com.vibematch.service.youtube;

/**
 * Indicates that required YouTube integration configuration is missing.
 *
 * @author Gabriel Chetty
 * @version 2.0
 * @since 2026-08-09
 */
public class YoutubeConfigurationException extends YoutubeApiException {

    /**
     * Creates a configuration failure with remediation guidance.
     *
     * @param message description of the missing or invalid setting
     */
    public YoutubeConfigurationException(String message) {
        super(message);
    }
}
