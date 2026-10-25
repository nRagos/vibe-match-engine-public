package com.vibematch.service.youtube;

/**
 * Specialised YouTube API failure used when the provider reports exhausted
 * request quota.
 *
 * @author Gabriel Chetty
 * @version 2.0
 * @since 2026-08-09
 */
public class YoutubeQuotaExceededException extends YoutubeApiException {

    /**
     * Creates a quota failure while preserving the upstream HTTP exception.
     *
     * @param message description of the exhausted quota
     * @param cause provider exception that identified the quota condition
     */
    public YoutubeQuotaExceededException(String message) { super(message, null); }

    public YoutubeQuotaExceededException(String message, Throwable cause) {
        super(message, cause);
    }
}
