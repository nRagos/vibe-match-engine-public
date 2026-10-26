package com.vibematch.dto.gemini;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;
@JsonIgnoreProperties(ignoreUnknown = true)
public record GeminiGenerateContentResponse(List<Candidate> candidates, PromptFeedback promptFeedback, String modelVersion) {
    public GeminiGenerateContentResponse(List<Candidate> candidates) { this(candidates, null, null); }
    public GeminiGenerateContentResponse(List<Candidate> candidates, PromptFeedback promptFeedback) { this(candidates, promptFeedback, null); }
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Candidate(Content content, String finishReason) { public Candidate(Content content) { this(content, null); } }
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Content(List<Part> parts) {}
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Part(String text, Boolean thought) { public Part(String text) { this(text, false); } }
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record PromptFeedback(String blockReason) {}
}
