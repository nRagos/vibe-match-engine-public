package com.vibematch.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.vibematch.dto.ContentEmotionOutput;
import com.vibematch.dto.imentiv.ImentivSentenceEmotion;
import com.vibematch.dto.imentiv.ImentivTextEmotionScores;
import com.vibematch.dto.imentiv.ImentivTextResponse;
import com.vibematch.service.mapper.ImentivTextEmotionMapper;
import com.vibematch.service.exception.EmotionAnalysisException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.util.StringUtils;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.lang.reflect.RecordComponent;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Submits text to Imentiv's Text Emotion API for sentiment and emotion analysis
 * and maps the completed result into the shared creator-profile input contract.
 * <p>
 * An Imentiv API key is optional at startup so the application can run without one
 * (not every environment has one configured); {@link #isEnabled()} reports whether a
 * key was supplied, and {@link #analyseText(UUID, String, Instant)} fails fast with
 * {@link IllegalStateException} if called while disabled.
 * </p>
 */
@Service
public class ImentivTextEmotionService {

    private static final Logger log = LoggerFactory.getLogger(ImentivTextEmotionService.class);
    private static final String API_KEY_HEADER = "X-API-Key";
    private static final String REFERER_HEADER_VALUE = "https://vibematch.azurewebsites.net/";

    private final RestClient restClient;
    private final ObjectMapper objectMapper;
    private final String apiKey;
    private final long pollIntervalMs;
    private final long pollTimeoutSeconds;
    private final boolean enabled;

    /**
     * Creates a configured Imentiv text analysis client.
     *
     * @param restClientBuilder  builder used to create the provider HTTP client
     * @param objectMapper       JSON mapper used for submit and poll responses
     * @param apiKey             Imentiv API key supplied by application configuration, or blank to disable the service
     * @param baseUrl            Imentiv API base URL
     * @param pollIntervalMs     delay in milliseconds between status polls
     * @param pollTimeoutSeconds maximum time in seconds to wait for analysis to complete
     * @throws NullPointerException if {@code restClientBuilder} or {@code objectMapper} is {@code null}
     */
    public ImentivTextEmotionService(
            RestClient.Builder restClientBuilder,
            ObjectMapper objectMapper,
            @Value("${imentiv.api-key}") String apiKey,
            @Value("${imentiv.base-url}") String baseUrl,
            @Value("${imentiv.poll-interval-ms}") long pollIntervalMs,
            @Value("${imentiv.poll-timeout-seconds}") long pollTimeoutSeconds) {

        Objects.requireNonNull(restClientBuilder, "restClientBuilder must not be null");
        this.objectMapper = Objects.requireNonNull(objectMapper, "objectMapper must not be null");
        this.pollIntervalMs = pollIntervalMs;
        this.pollTimeoutSeconds = pollTimeoutSeconds;

        if (StringUtils.hasText(apiKey)) {
            this.apiKey = apiKey.trim();
            this.enabled = true;
        } else {
            log.warn("imentiv.api-key is not configured - "
                    + "text emotion analysis via Imentiv is disabled.");
            this.apiKey = null;
            this.enabled = false;
        }

        this.restClient = restClientBuilder
                .baseUrl(baseUrl)
                .defaultHeader("Referer", REFERER_HEADER_VALUE)
                .build();
    }

    /**
     * Reports whether an Imentiv API key was configured.
     *
     * @return {@code true} if {@link #analyseText(UUID, String, Instant)} can be called
     */
    public boolean isEnabled() {
        return enabled;
    }

    /**
     * Submits text to Imentiv's Text Emotion API and returns the mapped emotion signal.
     *
     * @param contentId identifier of the content item this text belongs to
     * @param text      the text to analyse
     * @param postedAt  original publication time, or {@code null} when unavailable
     * @return mapped text-analysis output for the creator-profile pipeline
     * @throws NullPointerException     if {@code contentId} is {@code null}
     * @throws IllegalArgumentException if {@code text} is blank or {@code null}
     * @throws IllegalStateException    if no Imentiv API key was configured
     */
    public ContentEmotionOutput analyseText(UUID contentId, String text, Instant postedAt) {
        return analyseTextDetailed(contentId, text, postedAt).output();
    }

    /**
     * Imentiv's averaged raw emotions alongside the Plutchik signal mapped from them.
     *
     * @param output      the mapped Plutchik signal, as {@link #analyseText} returns
     * @param rawEmotions Imentiv's 28 text emotions averaged across sentences, keyed by
     *                    lower-case label, each on {@code [0.0, 1.0]}
     */
    public record DetailedTextAnalysis(ContentEmotionOutput output, Map<String, Double> rawEmotions) {}

    /**
     * Same as {@link #analyseText} but also returns Imentiv's raw averaged emotions, for
     * insights that want the full 28-emotion vocabulary rather than only the Plutchik axes.
     *
     * @throws NullPointerException     if {@code contentId} is {@code null}
     * @throws IllegalArgumentException if {@code text} is blank or {@code null}
     * @throws IllegalStateException    if no Imentiv API key was configured
     */
    public DetailedTextAnalysis analyseTextDetailed(UUID contentId, String text, Instant postedAt) {
        Objects.requireNonNull(contentId, "contentId must not be null");
        if (!StringUtils.hasText(text)) {
            throw new IllegalArgumentException("text must not be blank.");
        }
        if (!enabled) {
            throw new IllegalStateException(
                    "Imentiv text analysis is disabled because imentiv.api-key is not configured.");
        }

        try {
            String textId = submit(contentId, text);
            ImentivTextResponse completed = pollUntilComplete(textId);
            return mapToOutput(contentId, completed, postedAt);
        } catch (EmotionAnalysisException ex) {
            throw ex;
        } catch (RestClientResponseException ex) {
            log.error("Imentiv text call failed for content {}: HTTP {} - {}",
                    contentId, ex.getStatusCode().value(), ex.getResponseBodyAsString(), ex);
            throw new EmotionAnalysisException(
                    "Imentiv failed to analyse text for content " + contentId, ex);
        } catch (Exception ex) {
            log.error("Imentiv text call failed for content {}", contentId, ex);
            throw new EmotionAnalysisException(
                    "Imentiv failed to analyse text for content " + contentId, ex);
        }
    }

    /**
     * Submits the text to Imentiv and returns the resulting text analysis ID.
     */
    private String submit(UUID contentId, String text) throws Exception {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("text", text);
        form.add("title", contentId.toString());
        form.add("description", "");

        String rawSubmitResponse = restClient.post()
                .uri("/v2/texts")
                .header(API_KEY_HEADER, apiKey)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .body(String.class);

        log.debug("Imentiv submit raw response: {}", rawSubmitResponse);

        ImentivTextResponse response = objectMapper.readValue(rawSubmitResponse, ImentivTextResponse.class);
        if (response == null || !StringUtils.hasText(response.textId())) {
            throw new EmotionAnalysisException("Imentiv did not return a text analysis ID.");
        }
        return response.textId();
    }

    /**
     * Polls Imentiv for the text analysis until it completes, fails, or times out.
     */
    private ImentivTextResponse pollUntilComplete(String textId) throws Exception {
        Instant deadline = Instant.now().plus(Duration.ofSeconds(pollTimeoutSeconds));

        while (true) {
            if (Instant.now().isAfter(deadline)) {
                throw new EmotionAnalysisException(
                        "Timed out after " + pollTimeoutSeconds
                                + "s waiting for Imentiv text analysis " + textId + " to complete.");
            }

            sleep(pollIntervalMs);

            try {
                String rawResponse = restClient.get()
                        .uri("/v1/texts/{textId}", textId)
                        .header(API_KEY_HEADER, apiKey)
                        .retrieve()
                        .body(String.class);

                log.debug("Imentiv raw response: {}", rawResponse);

                ImentivTextResponse response = objectMapper.readValue(rawResponse, ImentivTextResponse.class);
                if (response == null || response.status() == null) {
                    throw new EmotionAnalysisException(
                            "Imentiv returned an unusable status for text analysis " + textId + ".");
                }

                switch (response.status()) {
                    case "completed" -> {
                        if (response.sentenceEmotions().isEmpty()) {
                            throw new EmotionAnalysisException(
                                    "Imentiv reported text analysis " + textId
                                            + " as completed but returned no sentence emotions.");
                        }
                        return response;
                    }
                    case "failed" -> throw new EmotionAnalysisException(
                            "Imentiv text analysis " + textId + " failed.");
                    default -> {
                        // "queue", "processing", or any other status -- keep polling
                    }
                }
            } catch (HttpServerErrorException ex) {
                log.warn("Imentiv poll returned {} for text {} (will retry): {}",
                        ex.getStatusCode().value(), textId, ex.getMessage());
            }
        }
    }

    private DetailedTextAnalysis mapToOutput(UUID contentId, ImentivTextResponse response, Instant postedAt) {
        ImentivTextEmotionScores averaged = averageAcrossSentences(response.sentenceEmotions());

        log.info("Imentiv text averaged emotions (28): admiration={}, amusement={}, anger={}, "
                        + "annoyance={}, approval={}, caring={}, confusion={}, curiosity={}, desire={}, "
                        + "disappointment={}, disapproval={}, disgust={}, embarrassment={}, excitement={}, "
                        + "fear={}, gratitude={}, grief={}, joy={}, love={}, nervousness={}, optimism={}, "
                        + "pride={}, realization={}, relief={}, remorse={}, sadness={}, surprise={}, neutral={}",
                averaged.admiration(), averaged.amusement(), averaged.anger(),
                averaged.annoyance(), averaged.approval(), averaged.caring(),
                averaged.confusion(), averaged.curiosity(), averaged.desire(),
                averaged.disappointment(), averaged.disapproval(), averaged.disgust(),
                averaged.embarrassment(), averaged.excitement(), averaged.fear(),
                averaged.gratitude(), averaged.grief(), averaged.joy(),
                averaged.love(), averaged.nervousness(), averaged.optimism(),
                averaged.pride(), averaged.realization(), averaged.relief(),
                averaged.remorse(), averaged.sadness(), averaged.surprise(),
                averaged.neutral());

        return new DetailedTextAnalysis(
                ImentivTextEmotionMapper.toTextAnalysisOutput(contentId.toString(), averaged, postedAt),
                toRawEmotionMap(averaged));
    }

    /** Lists the record's 28 scores under their lower-case emotion names. */
    private static Map<String, Double> toRawEmotionMap(ImentivTextEmotionScores scores) {
        Map<String, Double> raw = new LinkedHashMap<>();
        for (RecordComponent component : ImentivTextEmotionScores.class.getRecordComponents()) {
            try {
                raw.put(component.getName(), (Double) component.getAccessor().invoke(scores));
            } catch (ReflectiveOperationException ex) {
                throw new IllegalStateException("Could not read Imentiv emotion " + component.getName(), ex);
            }
        }
        return raw;
    }

    private ImentivTextEmotionScores averageAcrossSentences(List<ImentivSentenceEmotion> sentences) {
        int n = sentences.size();
        if (n == 0) {
            throw new EmotionAnalysisException("No sentence emotions returned.");
        }

        double admiration = 0, amusement = 0, anger = 0, annoyance = 0, approval = 0,
               caring = 0, confusion = 0, curiosity = 0, desire = 0, disappointment = 0,
               disapproval = 0, disgust = 0, embarrassment = 0, excitement = 0, fear = 0,
               gratitude = 0, grief = 0, joy = 0, love = 0, nervousness = 0,
               optimism = 0, pride = 0, realization = 0, relief = 0, remorse = 0,
               sadness = 0, surprise = 0, neutral = 0;

        for (ImentivSentenceEmotion s : sentences) {
            ImentivTextEmotionScores e = s.emotions();
            admiration += e.admiration();
            amusement += e.amusement();
            anger += e.anger();
            annoyance += e.annoyance();
            approval += e.approval();
            caring += e.caring();
            confusion += e.confusion();
            curiosity += e.curiosity();
            desire += e.desire();
            disappointment += e.disappointment();
            disapproval += e.disapproval();
            disgust += e.disgust();
            embarrassment += e.embarrassment();
            excitement += e.excitement();
            fear += e.fear();
            gratitude += e.gratitude();
            grief += e.grief();
            joy += e.joy();
            love += e.love();
            nervousness += e.nervousness();
            optimism += e.optimism();
            pride += e.pride();
            realization += e.realization();
            relief += e.relief();
            remorse += e.remorse();
            sadness += e.sadness();
            surprise += e.surprise();
            neutral += e.neutral();
        }

        return new ImentivTextEmotionScores(
                admiration/n, amusement/n, anger/n, annoyance/n, approval/n,
                caring/n, confusion/n, curiosity/n, desire/n, disappointment/n,
                disapproval/n, disgust/n, embarrassment/n, excitement/n, fear/n,
                gratitude/n, grief/n, joy/n, love/n, nervousness/n,
                optimism/n, pride/n, realization/n, relief/n, remorse/n,
                sadness/n, surprise/n, neutral/n);
    }

    /**
     * Sleeps the calling thread, wrapping interruption in the domain exception.
     */
    private void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new EmotionAnalysisException("Interrupted while waiting for Imentiv text analysis.", ex);
        }
    }
}
