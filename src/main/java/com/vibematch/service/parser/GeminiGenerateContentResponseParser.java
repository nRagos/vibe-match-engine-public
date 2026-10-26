package com.vibematch.service.parser;
import com.vibematch.dto.gemini.GeminiGenerateContentResponse;
import com.vibematch.service.exception.EmotionAnalysisException;
import java.util.Objects;
import java.util.stream.Collectors;
public final class GeminiGenerateContentResponseParser {
    private GeminiGenerateContentResponseParser() {}
    public static String extractText(GeminiGenerateContentResponse response) {
        if (response == null) throw new EmotionAnalysisException("Gemini returned no response.");
        if (response.promptFeedback() != null && response.promptFeedback().blockReason() != null)
            throw new EmotionAnalysisException("Gemini could not process this input.");
        if (response.candidates() == null || response.candidates().isEmpty()) throw new EmotionAnalysisException("Gemini returned no candidates.");
        var candidate = response.candidates().getFirst();
        if (candidate.finishReason() != null && !candidate.finishReason().equals("STOP"))
            throw new EmotionAnalysisException(candidate.finishReason().equals("MAX_TOKENS") ? "Gemini response was truncated." : "Gemini did not complete this response.");
        if (candidate.content() == null || candidate.content().parts() == null) throw new EmotionAnalysisException("Gemini returned no content parts.");
        String text = candidate.content().parts().stream().filter(Objects::nonNull).filter(p -> !Boolean.TRUE.equals(p.thought()))
                .map(GeminiGenerateContentResponse.Part::text).filter(Objects::nonNull).collect(Collectors.joining()).trim();
        if (text.isEmpty()) throw new EmotionAnalysisException("Gemini returned empty text.");
        return text;
    }
}
