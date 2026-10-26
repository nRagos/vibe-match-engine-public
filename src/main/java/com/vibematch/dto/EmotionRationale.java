package com.vibematch.dto;

/**
 * Connects one suggested emotion to the campaign brief or an explicitly inferred reading.
 * <p>
 * An explicit cue must occur in the original brief. Inferred interpretations may
 * omit a cue, allowing the UI to distinguish interpretation from quoted evidence.
 * </p>
 *
 * @author Gabriel Chetty
 */
public record EmotionRationale(String reason, String briefCue, Boolean inferred) {
    public boolean validFor(String brief) {
        return reason != null && !reason.isBlank() && reason.length() <= 600 && inferred != null
                && (briefCue == null || briefCue.length() <= 300)
                && (Boolean.TRUE.equals(inferred) || (briefCue != null && !briefCue.isBlank()))
                && (briefCue == null || briefCue.isBlank()
                    || brief.toLowerCase(java.util.Locale.ROOT).contains(briefCue.toLowerCase(java.util.Locale.ROOT)));
    }
}
