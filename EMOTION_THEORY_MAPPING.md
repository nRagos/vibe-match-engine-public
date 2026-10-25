# Eight-emotion provider mapping

VibeMatch uses only joy, trust, fear, surprise, sadness, disgust, anger, and anticipation. Internal strengths are independent values from 0 to 1; campaign API percentages are direct scaling by 100. No campaign/creator semantic conversion, sum-to-one normalization, or opposing-emotion suppression is applied.

The executable crosswalk is `src/main/java/com/vibematch/service/mapper/ImentivPlutchikMapping.java`, version `imentiv-plutchik-max-v1`. Matching primary names and happy/sad/angry aliases map directly. Additional text labels map as follows:

| Target | Native text labels |
|---|---|
| Joy | amusement, relief |
| Trust | admiration, approval, caring, gratitude |
| Fear | nervousness |
| Sadness | grief, disappointment |
| Anger | annoyance |
| Anticipation | desire |

Love contributes half to joy and half to trust. Optimism and excitement contribute half to joy and half to anticipation. Remorse contributes half to sadness and half to disgust. Each target takes the strongest weighted contribution per observation. Text observations are mapped before equally averaging sentences. Ambiguous or unknown labels remain unmapped. Audio does not measure trust or anticipation.

Blending uses available per-emotion measurements with relative weights Gemini 0.60, Imentiv audio 0.40, and Imentiv text 0.20. Zero counts as a measurement; missing does not.

See [the release and verification guide](EIGHT_EMOTION_RELEASE.md) for contracts, timeline alignment, resource controls, migration, and release gates.
