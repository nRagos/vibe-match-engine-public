# Emotion processing pipeline

The current pipeline analyses public YouTube URLs with Gemini video, Imentiv audio, and Imentiv text on a generated summary. The only application emotion dimensions are joy, trust, fear, surprise, sadness, disgust, anger, and anticipation.

Native provider vocabularies are mapped once at the adapter boundary. Independent 0?1 strengths are blended per emotion using only measured sources, with base weights 0.60, 0.40, and 0.20. Measurements are never forced to sum to one or suppress opposing emotions.

Every video stores its source scores, statuses, versions, effective weights, and blend. Current creator profiles replay those video blends chronologically with the established recency rule. Older profiles require explicit refresh and remain available as reference data.

The compact playback timeline uses two-second video scores and timestamped audio segments. Duration and coverage determine audio influence; missing evidence remains a gap. Text only contributes to the overall video result. Playback and seeking do not call providers.

See [the current walkthrough](CREATOR_ANALYSIS_CODE_WALKTHROUGH.md), [mapping table](EMOTION_THEORY_MAPPING.md), and [release guide](EIGHT_EMOTION_RELEASE.md).
