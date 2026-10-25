package com.vibematch.dto.gemini;
import com.vibematch.dto.EmotionalProfileDTO;
public record GeminiVibeSuggestionResponse(EmotionalProfileDTO weights, String summary, Boolean usable, String rejectionReason) {
    public boolean isUsable() { return Boolean.TRUE.equals(usable); }
}
