# Creator analysis code walkthrough

The application uses eight independent Plutchik strengths throughout: joy, trust, fear, surprise, sadness, disgust, anger, and anticipation. Video analysis combines Gemini video, Imentiv audio, and Imentiv text on the Gemini-generated summary.

1. `YoutubeChannelSyncService` discovers and persists candidate Shorts. No video files are stored by the application.
2. The frontend's `analyseCandidateSequence` finishes the older batch before opening the latest video's event stream. It never starts the same video through both endpoints. Cancellation stops new client operations; requested server work can finish and persist.
3. Every entry point uses `YoutubeCandidateAnalysisService`. Creator locks and fenced database claims prevent concurrent duplicate jobs. Completed results replay persisted provider scores without provider calls.
4. Gemini and Imentiv audio run concurrently on a bounded executor. Gemini also supplies all eight scores at two-second intervals. Imentiv text follows only when a summary is available, and its input is labelled as a generated summary.
5. `ImentivPlutchikMapping` confines the native vocabulary to one conservative, versioned adapter. It maps individual text observations before averaging, uses maximum weighted contributions, and keeps missing distinct from measured zero.
6. `EmotionBlend` calculates each video's per-emotion weighted mean from available measurements. Base weights are 0.60/0.40/0.20. Audio contributes neither trust nor anticipation. Source availability determines effective weights; changing display mode changes no scores.
7. `YoutubeAnalysisPersistenceService.completeDetailed` stores bounded private source snapshots and a compact timeline, then rebuilds the creator from current-version video blends in publication order. The existing recency formula is preserved and each video counts once. Legacy aggregates stay excluded and archived for reference.
8. Source results, the current video's blend, and the chronological creator profile are separate fields in the public response. The frontend scales strengths directly for display and uses a shared eight-emotion palette.
9. The timeline blends timestamped video/audio evidence, with duration and audio coverage weighting. It selects the dominant emotion after blending. Untimed text never becomes a timestamped reading, and timeline samples never become extra scoring contributions.
10. Campaign review and creator freshness gate matching. Matching compares independent strengths using `1 - sqrt(sum((creator - campaign)^2) / 8)`. Updating either input invalidates derived matches.

See [the release guide](EIGHT_EMOTION_RELEASE.md) for endpoint contracts, versions, limits, migrations, and test commands.
