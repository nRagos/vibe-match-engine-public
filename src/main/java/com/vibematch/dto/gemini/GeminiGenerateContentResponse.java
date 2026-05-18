package com.vibematch.dto.gemini;

import java.util.List;

/**
 * Minimal DTO for the subset of Gemini generateContent responses used by VibeMatch.
 * <p>
 * The analysis service requests JSON output, then reads the text from the first
 * candidate part and deserialises that text into a domain-specific response DTO.
 * </p>
 *
 * @param candidates candidate responses returned by Gemini
 */
public record GeminiGenerateContentResponse(List<Candidate> candidates) {

    /**
     * One Gemini candidate response.
     */
    public record Candidate(Content content) {}

    /**
     * Content wrapper containing generated parts.
     */
    public record Content(List<Part> parts) {}

    /**
     * Generated text part. For this project the text is expected to be JSON.
     */
    public record Part(String text) {}
}
