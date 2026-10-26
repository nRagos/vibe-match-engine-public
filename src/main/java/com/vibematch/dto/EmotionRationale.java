package com.vibematch.dto;

/** Public justification for a suggestion; an inferred reading may have no explicit brief cue. */
public record EmotionRationale(String reason, String briefCue, Boolean inferred) {
    public boolean validFor(String brief) {
        return reason != null && !reason.isBlank() && reason.length() <= 600 && inferred != null
                && (briefCue == null || briefCue.length() <= 300)
                && (Boolean.TRUE.equals(inferred) || (briefCue != null && !briefCue.isBlank()))
                && (briefCue == null || briefCue.isBlank()
                    || brief.toLowerCase(java.util.Locale.ROOT).contains(briefCue.toLowerCase(java.util.Locale.ROOT)));
    }
}
