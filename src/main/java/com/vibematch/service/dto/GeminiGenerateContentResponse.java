package com.vibematch.service.dto;

import java.util.List;

public record GeminiGenerateContentResponse(List<Candidate> candidates) {

    public record Candidate(Content content) {}

    public record Content(List<Part> parts) {}

    public record Part(String text) {}
}
