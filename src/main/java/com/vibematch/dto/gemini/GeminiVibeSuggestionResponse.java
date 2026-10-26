package com.vibematch.dto.gemini;
import com.vibematch.dto.EmotionalProfileDTO;
public record GeminiVibeSuggestionResponse(EmotionalProfileDTO weights, String summary, Boolean usable, String rejectionReason,
        java.util.Map<String, com.vibematch.dto.EmotionRationale> rationales) {
    public boolean isUsable() { return Boolean.TRUE.equals(usable); }
}
