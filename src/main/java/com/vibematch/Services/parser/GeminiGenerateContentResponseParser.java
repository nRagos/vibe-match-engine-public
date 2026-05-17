package com.vibematch.Services.parser;

import com.vibematch.Services.dto.GeminiGenerateContentResponse;
import com.vibematch.Services.exception.EmotionAnalysisException;

public class GeminiGenerateContentResponseParser {

    private GeminiGenerateContentResponseParser() {
    }

    public static String extractText(GeminiGenerateContentResponse response) {
        if (response == null || response.candidates() == null || response.candidates().isEmpty()) {
            throw new EmotionAnalysisException("Gemini returned no candidates.");
        }

        GeminiGenerateContentResponse.Content content = response.candidates().get(0).content();

        if (content == null || content.parts() == null || content.parts().isEmpty()) {
            throw new EmotionAnalysisException("Gemini returned no content parts.");
        }

        String text = content.parts().get(0).text();

        if (text == null || text.isBlank()) {
            throw new EmotionAnalysisException("Gemini returned empty text.");
        }

        return text;
    }
}
