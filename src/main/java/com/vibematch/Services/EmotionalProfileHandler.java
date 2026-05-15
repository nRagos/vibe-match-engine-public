package com.vibematch.Services;

import java.time.Clock;
import java.time.Duration;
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
import org.springframework.transaction.annotation.Transactional;

import com.vibematch.model.Creator;
import com.vibematch.model.EmotionVector;
import com.vibematch.model.EmotionalArc;
import com.vibematch.model.EmotionalArcSegment;
import com.vibematch.model.EmotionalProfile;
import com.vibematch.model.enums.ProfileEmotions;

/**
 * Builds creator emotional profiles from analysed creator content.
 * <p>
 * The handler uses the same EmotionalProfile, EmotionVector, EmotionalArc, and
 * EmotionalArcSegment entity graph used by campaigns. That keeps campaign target profiles
 * and creator observed profiles comparable in the database and in matching calculations.
 * </p>
 */
@Service
public class EmotionalProfileHandler {

    public static final String EMOTIONAL_MODEL_VERSION = "VIBEMATCH_PLUTCHIK_V1";
    public static final AggregationMethod AGGREGATION_METHOD =
            AggregationMethod.RECENCY_WEIGHTED_MEAN;

    private static final double RECENCY_HALF_LIFE_DAYS = 90.0;
    private static final double MINIMUM_RECENCY_MULTIPLIER = 0.35;

    //ARC CLASSIFICATION THRESHOLDS///
    private static final double INTENSITY_CHANGE_THRESHOLD = 0.15;
    private static final double SPIKE_THRESHOLD = 0.35;
    private static final double MIXED_VOLATILITY_THRESHOLD = 0.20;

    private final Clock clock;

    public EmotionalProfileHandler() {
        this(Clock.systemUTC());
    }

    public EmotionalProfileHandler(Clock clock) {
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    /**
     * Creates and attaches a standardised emotional profile to a creator.
     * <p>
     * The caller can persist the Creator aggregate after this method returns. The attached
     * profile uses the same schema as a Campaign targetEmotionalProfile.
     * </p>
     *
     * @param creator the creator whose profile should be updated
     * @param emotionOutputs analysed emotion outputs from creator content
     * @return the generated creator emotional profile
     */
    @Transactional
    public EmotionalProfile updateCreatorEmotionalProfile(
            Creator creator,
            Collection<ContentEmotionOutput> emotionOutputs
    ) {
        Objects.requireNonNull(creator, "creator must not be null");

        EmotionalProfile emotionalProfile = buildCreatorEmotionalProfile(emotionOutputs);
        creator.updateEmotionalProfile(emotionalProfile);
        return emotionalProfile;
    }

    /**
     * Builds a complete EmotionalProfile from content-level emotion outputs.
     *
     * @param emotionOutputs analysed emotion outputs from captions, transcripts, visuals,
     *                       audio, hashtags, or audience reactions
     * @return a standard EmotionalProfile entity graph ready to be assigned to a Creator
     */
    public EmotionalProfile buildCreatorEmotionalProfile(Collection<ContentEmotionOutput> emotionOutputs) {
        AggregationResult aggregation = aggregateOutputs(emotionOutputs, true);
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
     * Aggregates several emotion outputs into one normalised emotion vector.
     * <p>
     * Each output is first normalised independently, then multiplied by:
     * signal-type weight * content importance * recency multiplier.
     * The final accumulated vector is normalised again so its emotion weights sum to 1.0.
     * </p>
     *
     * @param emotionOutputs analysed emotion outputs to combine
     * @return a normalised EmotionVector
     */
    public EmotionVector aggregateEmotionOutputs(Collection<ContentEmotionOutput> emotionOutputs) {
        return aggregateOutputs(emotionOutputs, true).emotionVector();
    }

    /**
     * Calculates the effective contribution weight for one analysed content output.
     *
     * @param output the analysed output
     * @return the multiplier used by the aggregation method
     */
    public double calculateEffectiveWeight(ContentEmotionOutput output) {
        Objects.requireNonNull(output, "output must not be null");
        return output.signalType().getBaseWeight()
                * output.contentImportanceWeight()
                * calculateRecencyMultiplier(output.postedAt());
    }

    /**
     * Applies a recency bias so newer content carries more creator-profile influence while
     * older content still contributes to long-term creator identity.
     *
     * @param postedAt when the content was posted; null is treated as neutral
     * @return a multiplier between MINIMUM_RECENCY_MULTIPLIER and 1.0
     */
    public double calculateRecencyMultiplier(Instant postedAt) {
        if (postedAt == null) {
            return 1.0;
        }

        long ageDays = Math.max(0, Duration.between(postedAt, clock.instant()).toDays());
        double decay = Math.pow(0.5, ageDays / RECENCY_HALF_LIFE_DAYS);
        return MINIMUM_RECENCY_MULTIPLIER + ((1.0 - MINIMUM_RECENCY_MULTIPLIER) * decay);
    }

    private AggregationResult aggregateOutputs(
            Collection<ContentEmotionOutput> emotionOutputs,
            boolean applyRecencyBias
    ) {
        EnumMap<ProfileEmotions, Double> weightedScores = zeroScoreMap();
        double totalWeight = 0.0;

        for (ContentEmotionOutput output : safeOutputs(emotionOutputs)) {
            EnumMap<ProfileEmotions, Double> normalisedOutput = normaliseScores(output.emotionScores());
            if (!hasEmotionSignal(normalisedOutput)) {
                continue;
            }

            double effectiveWeight = output.signalType().getBaseWeight()
                    * output.contentImportanceWeight();

            if (applyRecencyBias) {
                effectiveWeight *= calculateRecencyMultiplier(output.postedAt());
            }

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


    ///ARC BUILDING METHODS BELOW///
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
        AggregationResult aggregation = aggregateOutputs(outputs, false);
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
    /// END OF ARC BUILDING METHODS///
    /// 
    /// 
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
        EmotionVector vector = EmotionVector.builder().build();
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
        RECENCY_WEIGHTED_MEAN
    }

    /**
     * Weighting rules for the separate emotion extraction outputs that may be available for
     * one content item.
     */
    public enum ContentSignalType {
        CAPTION_TEXT(0.25),
        TRANSCRIPT_TEXT(0.25),
        VISUAL_ANALYSIS(0.25),
        AUDIO_ANALYSIS(0.25);

        private final double baseWeight;

        ContentSignalType(double baseWeight) {
            this.baseWeight = baseWeight;
        }

        public double getBaseWeight() {
            return baseWeight;
        }
    }

    public record ContentEmotionOutput(
            String contentId,
            ContentSignalType signalType,
            Instant postedAt,
            Map<ProfileEmotions, Double> emotionScores,
            double contentImportanceWeight
    ) {
        public ContentEmotionOutput {
            if (contentId == null || contentId.isBlank()) {
                throw new IllegalArgumentException("contentId must not be blank");
            }
            signalType = Objects.requireNonNull(signalType, "signalType must not be null");
            if (contentImportanceWeight < 0.0
                    || Double.isNaN(contentImportanceWeight)
                    || Double.isInfinite(contentImportanceWeight)) {
                throw new IllegalArgumentException("contentImportanceWeight must be a finite non-negative value");
            }

            emotionScores = Collections.unmodifiableMap(normaliseScores(emotionScores));
        }

        public static ContentEmotionOutput fromVector(
                String contentId,
                ContentSignalType signalType,
                Instant postedAt,
                EmotionVector emotionVector,
                double contentImportanceWeight
        ) {
            Objects.requireNonNull(emotionVector, "emotionVector must not be null");
            return new ContentEmotionOutput(
                    contentId,
                    signalType,
                    postedAt,
                    emotionVector.getEmotionWeights(),
                    contentImportanceWeight
            );
        }

        public static ContentEmotionOutput defaultImportance(
                String contentId,
                ContentSignalType signalType,
                Instant postedAt,
                Map<ProfileEmotions, Double> emotionScores
        ) {
            return new ContentEmotionOutput(
                    contentId,
                    signalType,
                    postedAt,
                    emotionScores,
                    1.0
            );
        }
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
