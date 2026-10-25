package com.vibematch.service;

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

import com.vibematch.dto.ContentEmotionOutput;
import com.vibematch.service.support.EmotionScoreNormalizer;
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

    public static final String EMOTIONAL_MODEL_VERSION = "VIBEMATCH/" + com.vibematch.service.support.EmotionBlend.VERSION;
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
     * Builds the first EmotionalProfile from one analysed content item's outputs.
     *
     * @param emotionOutputs emotion outputs from one analysed content item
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
     * Aggregates all analysis outputs for one content item into independent intensities.
     * <p>
     * Outputs are allowed to carry a partial {@code emotionScores} map: a signal type
     * that cannot measure a given {@link ProfileEmotions} axis (e.g. audio prosody has
     * no correlate for Trust or Anticipation) simply omits that key rather than reporting
     * a {@code 0.0} reading for it. Each axis is aggregated independently from only the
     * outputs that actually contain it, so an output's silence on one axis never dilutes
     * another output's real measurement of that same axis.
     * </p>
     *
     * @param emotionOutputs analysed emotion outputs to combine
     * @return an EmotionVector whose axes retain their independent intensity scale
     */
    public EmotionVector aggregateEmotionOutputs(Collection<ContentEmotionOutput> emotionOutputs) {
        return aggregateOutputs(emotionOutputs).emotionVector();
    }

    private AggregationResult aggregateOutputs(Collection<ContentEmotionOutput> emotionOutputs) {
        List<ContentEmotionOutput> outputs = new ArrayList<>(safeOutputs(emotionOutputs));

        // Tracks overall content-item weight for arc-segment filtering; independent of
        // the per-emotion weighting below, which only counts outputs that measured a
        // given axis.
        double totalWeight = 0.0;
        for (ContentEmotionOutput output : outputs) {
            if (!hasEmotionSignal(output.emotionScores())) {
                continue;
            }
            double effectiveWeight = output.signalType().getBaseWeight()
                    * output.contentImportanceWeight();
            if (effectiveWeight <= 0.0) {
                continue;
            }
            totalWeight += effectiveWeight;
        }

        EnumMap<ProfileEmotions, Double> aggregatedScores = new EnumMap<>(ProfileEmotions.class);
        for (ProfileEmotions emotion : ProfileEmotions.values()) {
            double weightedSum = 0.0;
            double emotionWeight = 0.0;

            for (ContentEmotionOutput output : outputs) {
                Double score = output.emotionScores().get(emotion);
                if (score == null) {
                    continue;
                }

                double effectiveWeight = output.signalType().getBaseWeight()
                        * output.contentImportanceWeight();
                if (effectiveWeight <= 0.0) {
                    continue;
                }

                weightedSum += score * effectiveWeight;
                emotionWeight += effectiveWeight;
            }

            aggregatedScores.put(emotion, emotionWeight > 0.0 ? weightedSum / emotionWeight : 0.0);
        }

        EmotionVector emotionVector = EmotionScoreNormalizer.toIntensityEmotionVector(aggregatedScores);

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
        emotionalArc.getSegments().forEach(segment -> segment.setArc(emotionalArc));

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
                    .build());
        }

        return segments;
    }

    // public so CreatorEmotionalProfileUpdater can recompute these over an appended arc's
    // full segment history using the exact same formulas a fresh build would use
    public EmotionalArc.ArcShape classifyArcShape(List<EmotionalArcSegment> segments) {
        if (segments.size() < 2) {
            return EmotionalArc.ArcShape.STABLE;
        }

        double first = segments.get(0).getIntensity();
        double last = segments.get(segments.size() - 1).getIntensity();
        double peak = calculatePeakIntensity(segments);
        double average = calculateAverageIntensity(segments);
        double volatility = calculateVolatilityScore(segments);

        boolean hasMidArcSpike = segments.stream()
                .skip(1)
                .limit(Math.max(0, segments.size() - 2L))
                .anyMatch(segment -> segment.getIntensity() >= peak);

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

    public ProfileEmotions calculatePeakEmotion(List<EmotionalArcSegment> segments) {
        return segments.stream()
                .max(Comparator.comparingDouble(EmotionalArcSegment::getIntensity))
                .map(EmotionalArcSegment::getDominantEmotion)
                .orElse(null);
    }

    public double calculatePeakIntensity(List<EmotionalArcSegment> segments) {
        return segments.stream()
                .mapToDouble(EmotionalArcSegment::getIntensity)
                .max()
                .orElse(0.0);
    }

    public double calculateAverageIntensity(List<EmotionalArcSegment> segments) {
        return segments.stream()
                .mapToDouble(EmotionalArcSegment::getIntensity)
                .average()
                .orElse(0.0);
    }

    public double calculateVolatilityScore(List<EmotionalArcSegment> segments) {
        if (segments.size() < 2) {
            return 0.0;
        }

        double totalChange = 0.0;
        for (int index = 1; index < segments.size(); index++) {
            double previous = segments.get(index - 1).getIntensity();
            double current = segments.get(index).getIntensity();
            totalChange += Math.abs(current - previous);
        }

        return totalChange / (segments.size() - 1);
    }

    /// END of emotional arc methods

    private Collection<ContentEmotionOutput> safeOutputs(Collection<ContentEmotionOutput> emotionOutputs) {
        return Optional.ofNullable(emotionOutputs).orElseGet(Collections::emptyList);
    }

    private static boolean hasEmotionSignal(Map<ProfileEmotions, Double> scores) {
        return scores.values().stream().mapToDouble(Double::doubleValue).sum() > 0.0;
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
