# Eight-emotion analysis and timeline

The only application dimensions are joy, trust, fear, surprise, sadness, disgust, anger, and anticipation, in that order. Campaign APIs use 0–100; analysis, storage, and matching use 0–1. Scaling never redistributes strengths. The shared frontend palette is in `emotionHeatmapConfig.js`.

## Provider boundary and reproducibility

`ImentivPlutchikMapping` owns the versioned crosswalk. Direct equivalents retain their values. Aliases use the strongest weighted contribution to each target, rather than adding correlated labels. Love splits equally between joy and trust; optimism/excitement split between joy and anticipation; remorse splits between sadness and disgust. Ambiguous and unknown labels remain unmapped. Native vocabularies are bounded, dynamic maps confined to provider DTOs/adapters. Audio never measures trust or anticipation.

Text observations are mapped before equally averaging sentences. The input is explicitly a Gemini-generated summary, and is skipped if missing. No transcript or summary is added to the persisted snapshot. Compact native score observations are private; oversized native snapshots are omitted while mapped source scores remain intact. Remapping an omitted native history requires explicit refresh.

`EmotionBlend` supplies the same per-emotion calculation to live results, persistence, streaming, caches, and timeline generation: Gemini 0.60, audio 0.40, text 0.20, divided by the weights of sources that measured that emotion. Zero is a measurement; null is unmeasured. Changing the mapping/blend version also changes creator-profile eligibility. Current creator profiles replay current-version per-video blends chronologically with the existing recency formula and count each video once. Timeline samples never enter creator scoring.

The analysis response separates `providerScores`, `contentScores`, `creatorEmotionalProfile`, source statuses, effective per-emotion weights, mapping version, and outstanding refresh count. Stored snapshots preserve Imentiv contributions for cached responses. Submitted audio job IDs are saved before polling and reused after interruptions. Per-attempt fencing prevents late workers overwriting a newer claim.

## Campaigns and suggestions

Eight independent controls replace the former campaign axes. Any complete finite target with at least one positive strength is valid. The wheel, charts, DTOs, review editor, and exports use the same keys. Matching compares independent strengths with `1 - sqrt(sum((creator - campaign)^2) / 8)`. Invalid, missing, zero, obsolete, and unreviewed inputs cannot be matched. Profile/target changes invalidate stored matches and filter candidates.

`POST /api/v1/campaigns/suggest-vibe` accepts `{ "description": "..." }`. It returns `usable`, `emotionalProfile`, `summary`, and `rejectionReason`. Complete valid suggestions can be edited and saved. Requests are cached for one hour (maximum 128 briefs), duplicate clicks are suppressed, and late responses cannot overwrite manual edits. Provider metadata and multipart text are tolerated; blocked, truncated, and malformed responses are rejected. Failures preserve controls and expose distinct quota, configuration, timeout, and provider error codes.

The hosted endpoint returned HTTP 502 before this change. Its deployed logs were unavailable, so that deployment's exact cause is unconfirmed. The revised local HTTP endpoint returned a real eight-field Gemini suggestion, and saving/reopening preserved all eight strengths exactly. This does not verify the hosted deployment's configuration.

## Timeline and resource limits

`GET /api/v1/youtube/short-candidates/{id}/timeline` returns current-version metadata. The panel beneath Analyse comments uses the YouTube IFrame API, an SVG line, a fixed centre playhead, and a moving 30-second window. Colour identifies the dominant emotion after timestamped blending; height estimates its strength. Mouse/touch drag previews and seeks once on release, restoring playback; clicks and keyboard controls also seek. Missing timed evidence stays a gap.

The existing Gemini video call requests eight independent scores every two seconds, up to 90 intervals. The application validates grid boundaries and rejects oversized/malformed intervals. Audio segments reuse the existing Imentiv job. Integration averages overlapping speakers, weights by duration, and scales audio influence by interval coverage. Unsupported dimensions remain excluded. Untimed text only affects the whole-video blend. Timeline values are rounded to three decimal places for storage, independently of scoring precision.

Playback and scrubbing never call providers. The player checks local time four times a second while playing; timers stop while hidden and are destroyed on close. Metadata has a 20-video memory cache. One current compact timeline per video is capped at 64 KiB in PostgreSQL. Claims expire after ten minutes. Provider work uses a bounded executor; batches run sequentially and do not retry quota failures.

Older videos require the explicit **Refresh analysis & timeline** action. `YOUTUBE_ANALYSIS_REFRESH_DAILY_LIMIT` defaults to five for each UTC day. This is a shared project allowance because the project has no authenticated per-user quota model. New normal analyses use existing project/provider limits. Refreshing updates content, creator charts, contribution counts, and invalidates the displayed old match score.

## Migration and coordinated rollout

1. Stop analysis jobs and take a verified PostgreSQL backup before deployment. Use the environment's normal database backup mechanism or `pg_dump --format=custom --file=vibematch-before-eight-emotions.dump`; supply connection credentials through PostgreSQL environment variables, never command history. Test restoring into a disposable database.
2. Release the backend and frontend together in a maintenance window: their emotion contracts are incompatible with the previous frontend.
3. Apply forward migration V11. Do not edit applied V1–V10 migrations. V11 preserves canonical campaign vectors, flags existing campaigns for review, archives the prior creator vector/count, adds bounded source/timeline storage and the refresh budget, drops redundant campaign columns, and invalidates computed matches.
4. Review existing campaigns through the eight-control editor and `PATCH /api/v1/campaigns/{id}/emotional-profile`. Confirmation permits new matching. All-zero preserved targets require an explicit edit.
5. Explicitly refresh creator videos within available quotas. Old aggregates remain reference data and never mix into current aggregates. Current matching only uses profiles rebuilt from refreshed, versioned video results.
6. Verify the hosted suggestion endpoint and the provider mapping against a reviewed live set before enabling broad use. Include clear primary emotions, compounds, neutrality, conflicting video/voice signals, and limited speech. The crosswalk is an engineering interpretation, not an empirically calibrated equivalence.

## Verification

- `./mvnw.cmd test`: mapping, missing-vs-zero, blends, source retention, caching, rebuilds, matching, suggestions, claims, and existing backend checks. Tests requiring paid/external providers are opt-in.
- Disposable PostgreSQL migration test: start PostgreSQL 16 bound only to `127.0.0.1:55432`, database `emotion_tests`, user `postgres`, password `local-test-only`. Run `./mvnw.cmd test -Dtest=PostgresEmotionMigrationTest -Dtest.postgres.url=jdbc:postgresql://127.0.0.1:55432/emotion_tests`. The test creates a separate uniquely named database, upgrades V10 data to V11, verifies preservation/review/archive, then drops only that generated database.
- Frontend: `npm.cmd test`, `npm.cmd run lint`, `npm.cmd run build`. UI tests cover sequential analysis/cancellation without duplicate provider requests, all eight controls, suggestion failures/races, campaign review, timeline gaps, click/drag/cancel/keyboard seeking, hidden playback timers, and cleanup.
- Real-provider smoke test: `VIBEMATCH_LIVE_VIDEO=true` enables `LiveEightEmotionPipelineTest`. It uses only disposable local database `emotion_live` on the same port and a public 19-second video. It retains completed results and audio job IDs. It requires real configured keys and can consume quota; it does not replace the reviewed emotion-quality set.

Visual checks were completed on 24 October 2026 with the production React components and temporary local API fixtures. The desktop browser window was approximately 930 x 1000 pixels; phone emulation used 390 x 844 pixels, with an additional narrow campaign check around 366 pixels wide.

- The suggestion fixture filled all eight editable campaign controls with the expected strengths. A manual Joy edit changed only Joy, and the fixture received the edited eight-field target on submission. The tally and action buttons fit the phone layout. This visual fixture does not replace the real HTTP suggestion/save/reopen check recorded below.
- The real public YouTube embed played in desktop and phone layouts. The timeline advanced with playback, changed dominant colours and strengths, retained its centre playhead, and displayed an unmeasured interval as a gap. Keyboard seeking updated both video and timeline. The modal scrolled to reveal the legend and source captions beneath Analyse comments.
- Light and dark timeline/provider views were inspected. Unblended audio trust and anticipation remained visibly unmeasured. Switching views preserved the displayed strengths.
- Browser accessibility inspection revealed that the interactive wheel's image role hid its child sliders. Its role is now a group, and all eight named sliders are exposed. Dialogs now receive focus when opened, contain forward/reverse Tab navigation, and restore focus to the opener when closed; these behaviours were verified in the real browser.
- Visual fixes also keep the graph at a consistent 96-pixel height with stable stroke width and a round playhead marker on narrow screens. Emotion/provider names use readable theme text beside their original colour swatches.

Native mouse click, scrolling, and drag input failed with `SendInput sent 0 of 1 events; GetLastError=87`. Pointer/touch interaction still needs a real-device or working-browser-input check before release; automated drag/cancellation tests passed. Earlier URL verification blocks were avoided for the completed checks by bringing the browser forward and navigating within the fixture. No provider calls were made by these fixtures. Temporary files were removed, the QA tab was closed, and the local preview was stopped.

## Verification recorded on 24 October 2026

- Backend unit and H2 integration checks plus disposable PostgreSQL migration: 174 tests, no failures/errors (12 opt-in external tests skipped).
- Frontend: 15 tests passed; lint and production build passed. The added checks cover modal focus containment/return and missing-versus-zero provider readings across view changes. Vite retains its existing large-chunk advisory for the application/export libraries.
- The real local suggestion endpoint returned eight strengths; POST/save and GET/reopen preserved each strength exactly.
- The complete live public-video pipeline passed with Gemini, Imentiv audio, and Imentiv text all READY. Its ten timestamp intervals, one-video count, and cached provider/blend equality passed. The separate live text check mapped 32 native labels into the eight canonical dimensions.
- Live investigation fixed two additional compatibility issues: the video schema's maxItems constraint caused an upstream 400 (the application still caps 90 points); Imentiv now returns sentence readings under root segments, so both that and the prior wrapper are accepted. Transient Gemini 503 responses were also observed; failures preserve prior results and need an explicit retry.
- Broad emotion-quality calibration and real pointer/touch interaction remain release gates. Desktop/phone campaign and provider layouts, real-player playback, timeline synchronization, and keyboard interaction were visually checked with local fixtures as described above. No production data was migrated and no deployment was made.
