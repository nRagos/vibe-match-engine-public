package com.vibematch.service.parser;

import com.vibematch.dto.gemini.GeminiGenerateContentResponse;
import com.vibematch.service.exception.EmotionAnalysisException;

/**
 * Extracts the generated text payload from Gemini's generateContent response shape.
 * <p>
 * The Gemini client asks for JSON text inside the first candidate content part.
 * This parser centralises null and empty-response checks so callers receive a domain
 * exception with a meaningful message instead of a nested NullPointerException.
 * </p>
 *
 * @author Karabo Motsileng
 * @author Gabriel Chetty
 * @version 2.0
 * @since 2026-08-09
 */
public class GeminiGenerateContentResponseParser {

    /** Prevents instantiation of this stateless response utility. */
    private GeminiGenerateContentResponseParser() {
    }

    /**
     * Returns the text from the first Gemini candidate.
     *
     * @param response raw Gemini response DTO
     * @return generated text content
     * @throws EmotionAnalysisException if Gemini returns no usable text
     */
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
