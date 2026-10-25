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

Timeline metadata also reports `analysisState` and safe `failureDetails`, while retaining any previous valid timeline. Failed/in-progress metadata is not cached. The panel shows the provider reason, prevents another refresh while an attempt is active, and allows an expired claim to be retried explicitly. A fatal Gemini failure stops further Imentiv status polling after retaining the submitted job ID for reuse.

If a failed video request already has a usable timed Imentiv result, a `PARTIAL` voice-only timeline can be retained. It is labelled explicitly, keeps unsupported dimensions unmeasured, and preserves gaps without speech readings. It never replaces a current complete timeline or updates content scores, source snapshots, mapping eligibility, or creator profiles. Its explicit retry action requests a full analysis through the same daily refresh allowance.

Older videos require the explicit **Refresh analysis & timeline** action. `YOUTUBE_ANALYSIS_REFRESH_DAILY_LIMIT` defaults to five for each UTC day. This is a shared project allowance because the project has no authenticated per-user quota model. New normal analyses use existing project/provider limits. Refreshing updates content, creator charts, contribution counts, and invalidates the displayed old match score.

## Migration and coordinated rollout

1. Stop analysis jobs and take a verified PostgreSQL backup before deployment. Use the environment's normal database backup mechanism or `pg_dump --format=custom --file=vibematch-before-eight-emotions.dump`; supply connection credentials through PostgreSQL environment variables, never command history. Test restoring into a disposable database.
2. Release the backend and frontend together in a maintenance window: their emotion contracts are incompatible with the previous frontend.
3. Apply forward migrations through V12. Do not edit applied migrations. V11 retains its originally applied checksum, preserves canonical campaign vectors, flags existing campaigns for review, adds bounded source/timeline storage and the refresh budget, drops redundant campaign columns, and invalidates computed matches. V12 adds resumable audio job IDs and archives the prior creator vector/count.
4. Review existing campaigns through the eight-control editor and `PATCH /api/v1/campaigns/{id}/emotional-profile`. Confirmation permits new matching. All-zero preserved targets require an explicit edit.
5. Explicitly refresh creator videos within available quotas. Old aggregates remain reference data and never mix into current aggregates. Current matching only uses profiles rebuilt from refreshed, versioned video results.
6. Verify the hosted suggestion endpoint and the provider mapping against a reviewed live set before enabling broad use. Include clear primary emotions, compounds, neutrality, conflicting video/voice signals, and limited speech. The crosswalk is an engineering interpretation, not an empirically calibrated equivalence.

## Verification

- `./mvnw.cmd test`: mapping, missing-vs-zero, blends, source retention, caching, rebuilds, matching, suggestions, claims, and existing backend checks. Tests requiring paid/external providers are opt-in.
- Disposable PostgreSQL migration test: start PostgreSQL 16 bound only to `127.0.0.1:55432`, database `emotion_tests`, user `postgres`, password `local-test-only`. Run `./mvnw.cmd test -Dtest=PostgresEmotionMigrationTest -Dtest.postgres.url=jdbc:postgresql://127.0.0.1:55432/emotion_tests`. The test creates a separate uniquely named database, applies V10 data and the original V11, checks V11's pinned checksum, upgrades to V12, verifies preservation/review/archive/audio-job storage, then drops only that generated database.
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

## Local startup regression fixed on 25 October 2026

The reported new-creator "Network Error" was reproduced as an unavailable backend: Flyway rejected the edited V11 checksum before the API could start. V11 now matches its original applied checksum (`-265454076`); its later audio-job/history additions are a separate V12 migration. The PostgreSQL regression applies the original V11 before V12 and pins that checksum. No repair command or validation bypass is used.

The explicit `local` Spring profile targets Docker PostgreSQL independently of a remote root `DB_URL`. Local connection failures now tell developers which backend to start. Validation passed: 7 targeted backend checks including the disposable PostgreSQL upgrade and new-creator persistence, 18 frontend tests, lint, and production build. The application database was backed up, upgraded to V12, and retained its existing creator. Health/list requests and the sync endpoint's preflight/validation responses were verified over HTTP with the frontend origin. This check made no new provider analysis calls and did not change an external database.

## Timeline failure handling checked on 25 October 2026

The generic timeline failure was traced to repeated Gemini HTTP 503 responses and an optimistic-lock failure when an Imentiv worker saved its job ID while the HTTP request retained an older entity version. Analysis mutations now reload the candidate under a database lock before checking the attempt token. Regression tests keep a request EntityManager open across independent worker transactions and verify successful completion, failure recording, job retention, and protection of newer attempts.

Gemini failures now expose controlled provider-specific messages through HTTP, streaming, persisted failure details, and timeline metadata. Raw provider response bodies and persistence exceptions are not shown to users. Failed/in-progress timeline responses are not cached; active attempts cannot be resubmitted, and expired claims are shown as interrupted. Imentiv polling stops after a fatal video failure while retaining its submitted job for the next explicit retry.

The full backend run completed with 182 tests, no failures/errors (13 opt-in tests skipped). After adding the partial timeline, all 25 affected backend regressions and 22 frontend tests passed; lint and the production build also passed. The regressions cover voice-only gaps, unmeasured dimensions, unchanged scoring inputs, and preservation of a previous complete timeline.

Two explicit local verification refreshes reused the existing Imentiv job; Gemini returned HTTP 503 on both. The final request retained a PARTIAL timeline with 15 measured two-second intervals from the seven existing voice segments. Trust and anticipation remained unmeasured. A before/after checksum confirmed that the video's scoring inputs, prior result date, mapping eligibility, and audio job ID were unchanged. The streamed and subsequently fetched error identified Gemini; the row was correctly FAILED rather than stuck ANALYSING. The older interrupted batch was exposed as INTERRUPTED. The configured Gemini model metadata returned HTTP 200 and supported generation; the model setting was left unchanged.

The backend remains healthy, and the saved voice timeline is available immediately. The full video blend still requires a successful Gemini response. The two verification refreshes brought the shared local allowance to 5/5 for this UTC day; opening and playing the saved timeline makes no provider requests. No automatic analysis retries were introduced.
