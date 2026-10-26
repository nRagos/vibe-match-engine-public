# Vibe match AI explainability

The shortlist and campaign-specific creator profile explain the score's actual eight emotion inputs. The score remains `1 - sqrt(mean(squared gaps))` on independent 0–1 strengths, displayed as a percentage. Text summaries and PDF reports use the same deterministic explanation helper.

## Recorded evidence

Successful YouTube analysis and explicit profile rebuilds record `evidenceCoverage` alongside the emotional profile, using the same distinct, current, completed videos that enter the profile calculation. Coverage includes the contributing video count, latest successful analysis timestamp, and counts for each source with an effective contribution. A measured zero remains a reading.

Sources are Gemini video context, Imentiv voice expression, and Imentiv text analysis of Gemini's generated summary. Text coverage depends on the video interpretation. Source availability is evidence coverage, not a calibrated confidence measurement.

Generic content updates clear video provenance. Existing records without provenance remain readable and display an explicit unavailable message; a successful analysis/rebuild records coverage without guessing historical inputs.

## API additions

- Creator responses add optional `evidenceCoverage`, `matchExplanation`, and `profileUpdatedAt` fields. `matchExplanation` freezes `campaignStrengths`, `creatorStrengths` (both 0–100), model/profile time, coverage, and score calculation time. Browse responses have no campaign explanation.
- Suggestion responses add `brief`, `rationales` keyed by the eight canonical emotions, `generatedAt`, and `promptVersion`. Each reason contains `reason`, `briefCue`, and `inferred`. Explicit cues must occur in the input brief.
- Campaign create and flat eight-emotion review requests accept optional `campaignSuggestion`; campaign responses return it. This retains the original suggested strengths, public reasons, model, prompt version, UTC generation time, original brief, and optional current brief. Final campaign strengths remain independent. New manual campaigns record `origin: MANUAL`; legacy null metadata remains distinguishable.

The creator profile refreshes campaign score context before displaying it and after analysis updates. Invalidated or changed profiles require matching to run again. Saved explanation inputs never get recomputed from a newer profile.

## Editing saved campaign emotions

Campaign cards and the shortlist's Target vibe section open the same emotion editor. APPROVED and REVIEWING campaigns can be edited; other statuses are read-only. The wheel and numeric inputs edit the eight independent strengths, including decimals. Suggestions and their rationales remain drafts until saved, and cancelling leaves the campaign untouched.

Saving changed targets (or confirming a required legacy review) returns the campaign to APPROVED, clears its outdated scores and explanations, and evicts matching candidates. Matching runs only when requested. Unchanged current targets preserve scores and timestamps; rationale-only updates preserve the target profile and matching results. Campaign-row locks serialize edits with matching so obsolete scoring inputs cannot return after a save.

The existing PATCH contract and database schema are unchanged. The opt-in `PostgresCampaignEmotionConcurrencyTest` uses the same disposable PostgreSQL URL below and verifies both transaction orderings against real row locks.

## Migration and checks

Flyway V13 adds nullable JSONB columns for profile coverage, score explanations, and campaign suggestions. Existing migrations and results are preserved. Existing scores gain explanations on the next matching run; provenance begins with the next successful analysis/rebuild. Campaign rationales are saved when a new suggestion is accepted.

Run the frontend tests, lint, and build with `npm.cmd test`, `npm.cmd run lint`, and `npm.cmd run build` from `react/com/vibematch`. Run backend checks with `mvnw.cmd test`. On Windows environments with restricted temporary paths, create `target/test-tmp` and pass `-DargLine=-Djava.io.tmpdir=<absolute-workspace-path>/target/test-tmp`.

The PostgreSQL migration test is opt-in with `-Dtest.postgres.url=jdbc:postgresql://127.0.0.1:55432/emotion_tests` against a disposable PostgreSQL database using the test fixture credentials documented in the test. No live AI provider calls are required.
