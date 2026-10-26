package com.vibematch.service.youtube;

import com.vibematch.service.exception.EmotionAnalysisException;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;

/** Only controlled domain messages may cross the public analysis boundary. */
public final class AnalysisFailureDetails {
    private AnalysisFailureDetails() {}

    public static String message(Throwable failure) {
        while ((failure instanceof CompletionException || failure instanceof ExecutionException) && failure.getCause() != null)
            failure = failure.getCause();
        if (failure instanceof YoutubeQuotaExceededException || failure instanceof YoutubeConflictException)
            return failure.getMessage();
        if (failure instanceof EmotionAnalysisException && failure.getMessage() != null && !failure.getMessage().isBlank()) {
            String detail = failure.getMessage().replaceAll("[\\r\\n]+", " ");
            return detail.substring(0, Math.min(detail.length(), 250)) + " Previous results are preserved.";
        }
        return "Analysis could not complete. Previous results are preserved; retry explicitly.";
    }
}
