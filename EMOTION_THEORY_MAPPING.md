# Emotion Theory Mapping and Averaging

## Purpose

VibeMatch uses two emotional representations:

- The campaign UI captures 12 independent vibe dimensions on a `0–100` scale.
- Creator analysis and matching use Plutchik's 8 primary emotions as weights on a `0.0–1.0` scale.

`EmotionTheoryMapper` projects between these representations. The projection is designed to preserve the source sentiment, prevent composite emotions from receiving extra influence, and avoid inflated values when an 8-emotion profile is displayed as 12 UI vibes.

The implementation is in `src/main/java/com/vibematch/service/support/EmotionTheoryMapper.java`.

## Shared mapping table

The same semantic associations are used in both directions. Every associated Plutchik emotion receives an equal share, so the weights in each row always add up to `1.0`.

| UI vibe | Associated Plutchik emotions | Weight per emotion |
|---|---|---:|
| Excitement | Joy, Anticipation, Surprise | `1/3` |
| Serenity | Joy, Trust | `1/2` |
| Empowerment | Joy, Trust, Anticipation | `1/3` |
| Playfulness | Joy, Surprise | `1/2` |
| Warmth | Joy, Trust | `1/2` |
| Joy | Joy | `1` |
| Anger | Anger | `1` |
| Sadness | Sadness | `1` |
| Intensity | Fear, Surprise, Anger, Anticipation | `1/4` |
| Edginess | Surprise, Disgust, Anger | `1/3` |
| Inspiration | Joy, Trust, Anticipation | `1/3` |
| Seriousness | Trust, Fear, Sadness, Disgust | `1/4` |

This table ensures that all 8 Plutchik emotions remain representable. In particular:

- Fear is conveyed through Intensity and Seriousness.
- Disgust is conveyed through Edginess and Seriousness.
- Joy, Anger, and Sadness retain direct one-to-one UI dimensions.

## Mapping 12 campaign vibes to 8 Plutchik emotions

### 1. Clamp and scale each slider

Each UI value is clamped to `0–100` and converted to `0.0–1.0`:

```text
normalised slider = clamp(slider / 100, 0, 1)
```

### 2. Distribute composite sliders

A slider's normalised value is divided across its associated Plutchik emotions instead of being copied at full strength to every emotion.

For a vibe `v` with normalised value `x` and `n` associated emotions:

```text
contribution to each associated emotion = x / n
```

For example, Excitement `100` becomes a normalised value of `1.0` and contributes:

```text
Joy         += 1/3
Anticipation += 1/3
Surprise     += 1/3
```

The total contribution is still exactly `1.0`. A three-emotion composite therefore has the same total influence as a direct slider such as Anger `100`.

### 3. Accumulate independent sentiments

Contributions from all selected sliders are added. No emotion is subtracted from another, so independently requested sentiments cannot cancel each other.

### 4. Normalise the resulting 8-emotion vector

After accumulation, the 8 raw values are divided by their total so that the stored matching vector sums to `1.0`:

```text
raw[e] = sum(normalisedVibe[v] × mappingWeight[v,e])

plutchik[e] = raw[e] / sum(raw)
```

If every campaign slider is zero, all 8 Plutchik values remain zero.

### Worked campaign example

Given:

```text
Excitement = 100
Anger      = 100
all others = 0
```

The raw contributions are:

| Plutchik emotion | Raw value |
|---|---:|
| Joy | `1/3` |
| Anticipation | `1/3` |
| Surprise | `1/3` |
| Anger | `1` |

The raw total is `2`, so the final matching vector is:

| Plutchik emotion | Final weight |
|---|---:|
| Joy | `1/6` or `16.67%` |
| Anticipation | `1/6` or `16.67%` |
| Surprise | `1/6` or `16.67%` |
| Anger | `1/2` or `50%` |

Excitement and Anger each contributed one equal unit of influence before final normalisation.

## Mapping 8 Plutchik emotions to 12 UI vibes

Composite UI values are calculated with a weighted mean, not a sum:

```text
uiVibe[v] = 100 × sum(plutchik[e] × mappingWeight[v,e])
```

Because every row's weights are non-negative and add up to `1.0`, the result is a convex average. Therefore:

```text
minimum contributing score <= projected score <= maximum contributing score
```

A composite value can never be larger than its strongest contributing Plutchik emotion. This is the main non-inflation guarantee.

### Worked creator example

For a pure Joy vector:

```text
Joy = 1.0
all other Plutchik emotions = 0.0
```

The projected UI values are:

| UI vibe | Calculation | Result |
|---|---|---:|
| Excitement | `(Joy + Anticipation + Surprise) / 3` | `33.33` |
| Serenity | `(Joy + Trust) / 2` | `50.00` |
| Empowerment | `(Joy + Trust + Anticipation) / 3` | `33.33` |
| Playfulness | `(Joy + Surprise) / 2` | `50.00` |
| Warmth | `(Joy + Trust) / 2` | `50.00` |
| Joy | `Joy` | `100.00` |
| Inspiration | `(Joy + Trust + Anticipation) / 3` | `33.33` |
| Anger, Sadness, Intensity, Edginess, Seriousness | No Joy contribution | `0.00` |

Joy remains exact on its direct axis, while related composite vibes receive only Joy's proportional share. The mapper no longer turns a single source emotion into several full-strength `100` values.

## How sentiment is preserved

- All mapping weights are non-negative.
- Positive and negative inputs are accumulated independently rather than subtracted.
- Direct Joy, Anger, and Sadness percentages are preserved exactly in the 8-to-12 direction.
- Fear and Disgust are no longer discarded.
- High-arousal and negative signals are conveyed through Intensity, Edginess, and Seriousness.
- Null or all-zero input produces an all-zero result rather than an invented sentiment.

## What “not inflated” means

The 12 UI values are independent vibe indicators; they are not slices of a pie and are not expected to add up to `100`.

Non-inflation means:

1. A composite campaign slider contributes the same total weight as a direct slider.
2. A reverse-projected composite is an average and never exceeds its strongest source score.
3. The mapper does not duplicate one source value at full strength across every related output.
4. Opposing sentiments do not erase one another through subtraction.

## Accuracy boundaries

Mapping 12 independent values into 8 dimensions cannot be perfectly reversible because four dimensions are compressed. VibeMatch handles this by storing the campaign's original 12 slider values separately for exact campaign readback; the 8-emotion projection is used for matching.

The campaign-side 12-to-8 projection described above normalises its accumulated
values to a total of `1.0`. Creator-analysis profiles use a separate construction
path that preserves independent `0.0..1.0` intensities. The reverse 8-to-12
averaging formula works with either representation and does not itself normalise
across emotions.

## Regression coverage

`src/test/java/com/vibematch/service/support/EmotionTheoryMapperTest.java` verifies:

- equal influence for direct and composite campaign sliders;
- preservation of simultaneous sentiments;
- reachability of all 8 Plutchik emotions;
- direct Joy, Anger, and Sadness values;
- non-inflating reverse projections;
- Fear and Disgust visibility;
- null and zero handling.
