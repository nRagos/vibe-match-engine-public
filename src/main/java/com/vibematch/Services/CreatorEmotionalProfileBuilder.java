package com.vibematch.Services;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import com.vibematch.Services.dto.ContentEmotionOutput;
import com.vibematch.model.EmotionVector;
import com.vibematch.model.EmotionalArc;
import com.vibematch.model.EmotionalArcSegment;
import com.vibematch.model.EmotionalProfile;
import com.vibematch.model.enums.ProfileEmotions;

/**
 * Calculates creator emotional profiles from analysed creator content.
 */
@Service
public class CreatorEmotionalProfileBuilder {

    public static final String EMOTIONAL_MODEL_VERSION = "VIBEMATCH_PLUTCHIK_V1";
    public static final AggregationMethod AGGREGATION_METHOD =
            AggregationMethod.INCREMENTAL_RECENCY_WEIGHTED_MEAN;

    private static final double INTENSITY_CHANGE_THRESHOLD = 0.15;
    private static final double SPIKE_THRESHOLD = 0.35;
    private static final double MIXED_VOLATILITY_THRESHOLD = 0.20;

    private final Clock clock;

    public CreatorEmotionalProfileBuilder() {
        this(Clock.systemUTC());
    }

    public CreatorEmotionalProfileBuilder(Clock clock) {
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    /**
     * Builds the first EmotionalProfile from one uploaded content item's analysed outputs.
     *
     * @param emotionOutputs analysed emotion outputs from one uploaded content item
     * @return a standard EmotionalProfile entity graph ready to be assigned to a Creator
     */
    public EmotionalProfile buildCreatorEmotionalProfile(Collection<ContentEmotionOutput> emotionOutputs) {
        AggregationResult aggregation = aggregateOutputs(emotionOutputs);
        Instant now = clock.instant();

        return EmotionalProfile.builder()
                .emotionalModel(EMOTIONAL_MODEL_VERSION)
                .emotions(aggregation.emotionVector())
                .shift(buildEmotionalArc(emotionOutputs))
                .createdAt(now)
                .updatedAt(now)
                .build();
    }

    /**
     * Aggregates all analysis outputs for one uploaded content item into one normalised vector.
     *
     * @param emotionOutputs analysed emotion outputs to combine
     * @return a normalised EmotionVector
     */
    public EmotionVector aggregateEmotionOutputs(Collection<ContentEmotionOutput> emotionOutputs) {
        return aggregateOutputs(emotionOutputs).emotionVector();
    }

    private AggregationResult aggregateOutputs(Collection<ContentEmotionOutput> emotionOutputs) {
        EnumMap<ProfileEmotions, Double> weightedScores = zeroScoreMap();
        double totalWeight = 0.0;
        List<ContentEmotionOutput> outputs = new ArrayList<>(safeOutputs(emotionOutputs));

        for (ContentEmotionOutput output : outputs) {
            EnumMap<ProfileEmotions, Double> normalisedOutput = normaliseScores(output.emotionScores());
            if (!hasEmotionSignal(normalisedOutput)) {
                continue;
            }

            double effectiveWeight = output.signalType().getBaseWeight()
                    * output.contentImportanceWeight();

            if (effectiveWeight <= 0.0) {
                continue;
            }

            for (ProfileEmotions emotion : ProfileEmotions.values()) {
                weightedScores.merge(emotion, normalisedOutput.get(emotion) * effectiveWeight, Double::sum);
            }

            totalWeight += effectiveWeight;
        }

        EmotionVector emotionVector = toEmotionVector(normaliseScores(weightedScores));

        return new AggregationResult(
                emotionVector,
                totalWeight,
                AGGREGATION_METHOD
        );
    }

    /// Builds the EMOTIONAL ARC segments and classifies the overall arc shape based on content emotion outputs.
    private EmotionalArc buildEmotionalArc(Collection<ContentEmotionOutput> emotionOutputs) {
        List<ContentAggregate> contentAggregates = groupByContent(emotionOutputs).values()
                .stream()
                .map(this::aggregateContent)
                .filter(contentAggregate -> contentAggregate.aggregation().totalEffectiveWeight() > 0.0)
                .sorted(Comparator.comparing(
                        ContentAggregate::postedAt,
                        Comparator.nullsLast(Comparator.naturalOrder())
                ))
                .toList();

        List<EmotionalArcSegment> segments = buildArcSegments(contentAggregates);
        EmotionalArc emotionalArc = EmotionalArc.builder()
                .segments(new ArrayList<>(segments))
                .arcShape(classifyArcShape(segments))
                .build();

        emotionalArc.setPeakEmotion(calculatePeakEmotion(segments));
        emotionalArc.setPeakIntensity(calculatePeakIntensity(segments));
        emotionalArc.setAverageIntensity(calculateAverageIntensity(segments));
        emotionalArc.setVolatilityScore(calculateVolatilityScore(segments));

        return emotionalArc;
    }

    private Map<String, List<ContentEmotionOutput>> groupByContent(
            Collection<ContentEmotionOutput> emotionOutputs
    ) {
        return safeOutputs(emotionOutputs).stream()
                .collect(Collectors.groupingBy(
                        ContentEmotionOutput::contentId,
                        LinkedHashMap::new,
                        Collectors.toList()
                ));
    }

    private ContentAggregate aggregateContent(List<ContentEmotionOutput> outputs) {
        AggregationResult aggregation = aggregateOutputs(outputs);
        Instant postedAt = outputs.stream()
                .map(ContentEmotionOutput::postedAt)
                .filter(Objects::nonNull)
                .min(Comparator.naturalOrder())
                .orElse(null);

        return new ContentAggregate(postedAt, aggregation);
    }

    private List<EmotionalArcSegment> buildArcSegments(List<ContentAggregate> contentAggregates) {
        if (contentAggregates.isEmpty()) {
            return List.of();
        }

        List<EmotionalArcSegment> segments = new ArrayList<>();
        int segmentCount = contentAggregates.size();

        for (int index = 0; index < segmentCount; index++) {
            EmotionVector vector = contentAggregates.get(index).aggregation().emotionVector();
            double startPosition = (double) index / segmentCount;
            double endPosition = index == segmentCount - 1 ? 1.0 : (double) (index + 1) / segmentCount;

            segments.add(EmotionalArcSegment.builder()
                    .startPosition(startPosition)
                    .endPosition(endPosition)
                    .emotionVector(vector)
                    .dominantEmotion(vector.getDominantEmotion())
                    .intensity(vector.getHighestWeight())
                    .build());
        }

        return segments;
    }

    private EmotionalArc.ArcShape classifyArcShape(List<EmotionalArcSegment> segments) {
        if (segments.size() < 2) {
            return EmotionalArc.ArcShape.STABLE;
        }

        double first = segments.get(0).calculateIntensity();
        double last = segments.get(segments.size() - 1).calculateIntensity();
        double peak = calculatePeakIntensity(segments);
        double average = calculateAverageIntensity(segments);
        double volatility = calculateVolatilityScore(segments);

        boolean hasMidArcSpike = segments.stream()
                .skip(1)
                .limit(Math.max(0, segments.size() - 2L))
                .anyMatch(segment -> segment.calculateIntensity() >= peak);

        if (hasMidArcSpike && peak >= average + SPIKE_THRESHOLD) {
            return EmotionalArc.ArcShape.SPIKING;
        }

        if (volatility >= MIXED_VOLATILITY_THRESHOLD) {
            return EmotionalArc.ArcShape.MIXED;
        }

        if (last > first + INTENSITY_CHANGE_THRESHOLD) {
            return EmotionalArc.ArcShape.RISING;
        }

        if (first > last + INTENSITY_CHANGE_THRESHOLD) {
            return EmotionalArc.ArcShape.FALLING;
        }

        return EmotionalArc.ArcShape.STABLE;
    }

    private ProfileEmotions calculatePeakEmotion(List<EmotionalArcSegment> segments) {
        return segments.stream()
                .max(Comparator.comparingDouble(EmotionalArcSegment::calculateIntensity))
                .map(EmotionalArcSegment::getDominantEmotion)
                .orElse(null);
    }

    private double calculatePeakIntensity(List<EmotionalArcSegment> segments) {
        return segments.stream()
                .mapToDouble(EmotionalArcSegment::calculateIntensity)
                .max()
                .orElse(0.0);
    }

    private double calculateAverageIntensity(List<EmotionalArcSegment> segments) {
        return segments.stream()
                .mapToDouble(EmotionalArcSegment::calculateIntensity)
                .average()
                .orElse(0.0);
    }

    private double calculateVolatilityScore(List<EmotionalArcSegment> segments) {
        if (segments.size() < 2) {
            return 0.0;
        }

        double totalChange = 0.0;
        for (int index = 1; index < segments.size(); index++) {
            double previous = segments.get(index - 1).calculateIntensity();
            double current = segments.get(index).calculateIntensity();
            totalChange += Math.abs(current - previous);
        }

        return totalChange / (segments.size() - 1);
    }

    /// END of emotional arc methods

    private Collection<ContentEmotionOutput> safeOutputs(Collection<ContentEmotionOutput> emotionOutputs) {
        return Optional.ofNullable(emotionOutputs).orElseGet(Collections::emptyList);
    }

    private static EnumMap<ProfileEmotions, Double> normaliseScores(Map<ProfileEmotions, Double> scores) {
        EnumMap<ProfileEmotions, Double> cleanedScores = zeroScoreMap();
        double total = 0.0;

        if (scores != null) {
            for (ProfileEmotions emotion : ProfileEmotions.values()) {
                double score = Optional.ofNullable(scores.get(emotion)).orElse(0.0);
                validateEmotionScore(emotion, score);
                cleanedScores.put(emotion, score);
                total += score;
            }
        }

        if (total == 0.0) {
            return cleanedScores;
        }

        for (ProfileEmotions emotion : ProfileEmotions.values()) {
            cleanedScores.put(emotion, cleanedScores.get(emotion) / total);
        }

        return cleanedScores;
    }

    private static boolean hasEmotionSignal(Map<ProfileEmotions, Double> scores) {
        return scores.values().stream().mapToDouble(Double::doubleValue).sum() > 0.0;
    }

    private static EmotionVector toEmotionVector(Map<ProfileEmotions, Double> scores) {
        EmotionVector vector = new EmotionVector();
        for (ProfileEmotions emotion : ProfileEmotions.values()) {
            vector.setWeight(emotion, scores.getOrDefault(emotion, 0.0));
        }
        return vector;
    }

    private static EnumMap<ProfileEmotions, Double> zeroScoreMap() {
        EnumMap<ProfileEmotions, Double> scores = new EnumMap<>(ProfileEmotions.class);
        for (ProfileEmotions emotion : ProfileEmotions.values()) {
            scores.put(emotion, 0.0);
        }
        return scores;
    }

    private static void validateEmotionScore(ProfileEmotions emotion, double score) {
        if (Double.isNaN(score) || Double.isInfinite(score) || score < 0.0) {
            throw new IllegalArgumentException("Invalid score for " + emotion + ": " + score);
        }
    }

    public enum AggregationMethod {
        INCREMENTAL_RECENCY_WEIGHTED_MEAN
    }

    public record AggregationResult(
            EmotionVector emotionVector,
            double totalEffectiveWeight,
            AggregationMethod aggregationMethod
    ) {
    }

    private record ContentAggregate(
            Instant postedAt,
            AggregationResult aggregation
    ) {
    }
}
