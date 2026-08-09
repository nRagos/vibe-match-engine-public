# Recently Completed Work — PBI Split

## Scope and approach

This is a retrospective split of the work integrated after merge commit `6acaa03` through `0115bdf` (17–29 July 2026). It includes the older YouTube implementation commit `02d3fb5` because that work only entered `dev` through the recent merge stream.

The items are grouped by user or operational outcome rather than by commit. Some commits cross PBI boundaries and are therefore listed more than once; merge-only, conflict-resolution, and comment-only commits are attached to the feature they support instead of becoming artificial PBIs.

Most PBIs are **Done**. The YouTube discovery and analysis code is merged, but production schema acceptance is not complete: Flyway migrations V1–V8 do not create the candidate or analysis collection tables while production uses `ddl-auto: validate`. Those PBIs are marked **Implemented — migration follow-up required**, and the missing work is captured explicitly as Follow-up PBI-01.

## Summary and dependency order

| ID | PBI | Status | Depends on | Primary commit evidence |
|---|---|---|---|---|
| PBI-01 | Configure follower targeting per platform | Done | — | `9e8633e`, `c1a5fb6` |
| PBI-02 | Configure keyword targeting and shortlist threshold | Done | — | `c1a5fb6`, `ade06a3` |
| PBI-03 | Filter structurally eligible creators before scoring | Done | PBI-01, PBI-02 | `6517e54`, `e8f9323`, `2257ceb` |
| PBI-04 | Safely view, filter, run, and re-run campaign matching | Done | PBI-03, PBI-07 | `ade06a3`, `834083e`, `4d5e116`, `410ac15` |
| PBI-05 | Export a shareable campaign shortlist PDF | Done | PBI-04, PBI-07 | `4d5e116`, `7904964` |
| PBI-06 | Suggest campaign Vibe weights from a brief | Done | — | `0fa3f35` |
| PBI-07 | Score Vibe Match using emotion-only RMSD | Done | PBI-03 | `b3c8727` |
| PBI-08 | Explain filtering and Vibe scoring in the UI | Done | PBI-03, PBI-07 | `cfcb3dc`, `ab20717` |
| PBI-09 | Select, create, and safely link a creator for analysis | Implemented — shares migration blocker | — | `02d3fb5`, `fa64d10`, `cc45c38` |
| PBI-10 | Sync YouTube channels and discover likely Shorts | Implemented — migration follow-up required | PBI-09 | `02d3fb5`, `fa64d10` |
| PBI-11 | Analyse a YouTube Short with Gemini and refresh the creator profile | Implemented — migration follow-up required | PBI-10 | `02d3fb5`, `cc45c38` |
| PBI-12 | Provide an end-to-end creator analysis workspace | Implemented — inherits migration blocker | PBI-09, PBI-10, PBI-11 | `fa64d10`, `40b1b2b` |
| PBI-13 | Stabilise the merged YouTube account schema and wiring | Done | PBI-09 | `cc45c38`, `d6990eb` |
| PBI-14 | Retire the superseded manual upload and CSV ingestion flow | Done | PBI-10, PBI-11, PBI-12 | `02d3fb5` |
| Follow-up PBI-01 | Add the missing YouTube candidate Flyway schema | Open | PBI-10, PBI-11, PBI-13 | Gap found during decomposition |

---

## PBI-01 — Configure follower targeting per platform

**User story**

As a campaign manager, I want to set an independent audience-size range for each selected platform so that creator eligibility reflects how audiences differ across Instagram, TikTok, and YouTube.

**Acceptance criteria**

- Selecting a platform creates its own default minimum/maximum range; deselecting it removes that platform's range.
- Instagram, TikTok, and YouTube ranges can be changed independently through a dual slider or typed values.
- Typed values support readable spaces or commas, reject non-numeric input, preserve an ordered range, and are capped at two billion.
- The campaign request contains one `{ platform, followerMin, followerMax }` entry for each selected platform.
- Both bounds are persisted and returned per platform without being flattened into a campaign-wide range.
- Follower eligibility compares a creator's account only with the requirement for that same platform.
- The database migration moves the maximum follower value to the platform requirement where it belongs.

**Evidence:** `9e8633e`, `c1a5fb6`

## PBI-02 — Configure keyword targeting and shortlist threshold

**User story**

As a campaign manager, I want to define the content niche and minimum acceptable Vibe score so that both eligibility and qualification reflect the campaign's needs.

**Acceptance criteria**

- The campaign builder accepts comma-separated keywords, including multi-word phrases.
- Keywords are trimmed, lowercased, blank values are removed, and duplicates are discarded.
- Normalized keywords are persisted and mirrored to campaign content categories for creator filtering.
- A campaign-specific shortlist threshold can be set from 0% to 100%; the default is 70%.
- The threshold is stored on the engine's normalized scale and returned to the UI as a whole percentage.
- Matching uses the campaign-specific threshold, and campaign/shortlist views display both keywords and threshold.

**Evidence:** `c1a5fb6`, `ade06a3`

## PBI-03 — Filter structurally eligible creators before scoring

**User story**

As a campaign manager, I want the system to narrow the creator universe before Vibe scoring so that only relevant creators consume matching effort.

**Acceptance criteria**

- `POST /api/v1/campaigns/{id}/filter-creators` returns candidate IDs, a candidate count, and the dimensions actually applied.
- Presence on at least one campaign-required platform is always enforced.
- Content-category and follower-range filters can be enabled or disabled independently.
- Omitted or `null` dimensions apply every supported dimension; an explicit empty set applies only mandatory platform presence.
- Verification is not exposed as a filter because the required source data is not collected.
- Every successful filter run replaces the campaign's cached candidate set.
- Matching scores only the cached candidates and returns a client-visible conflict when no cached result is available; it never silently scores every creator.
- Missing campaigns return a client-visible not-found response.
- Supporting indexes, unit tests, integration tests, endpoint tests, and the frontend integration guide cover the filtering path.

**Evidence:** `6517e54`, `e8f9323`, `2257ceb`

## PBI-04 — Safely view, filter, run, and re-run campaign matching

**User story**

As a campaign manager, I want to inspect saved results and deliberately control new matching runs so that viewing a campaign never causes unexpected recalculation.

**Acceptance criteria**

- Opening an already-matched campaign reads its stored qualifying creators without re-running matching.
- Content-category and follower-range chips default to active and immediately refresh the number of creators that would be considered.
- Slow responses from older filter or read requests cannot overwrite a newer user choice.
- Zero-result states distinguish relaxable filters from the case where no creator exists on any required platform.
- Changing filter inputs invalidates stale candidate state for the next run.
- **Show Creators** performs a read-only retrieval; **Run Matching** and **Re-run Matching** deliberately recalculate scores.
- A matching run refreshes the filter cache first and stops before scoring when filtering returns zero candidates.
- A campaign whose previous run produced no qualifiers explains that nobody cleared its threshold.
- Missing optional brand/platform data and missing route state display safe fallbacks instead of breaking or indefinitely loading the page.

**Evidence:** `ade06a3`, `834083e`, `4d5e116`, `410ac15`, with follow-up integration adjustments in `cc45c38`

## PBI-05 — Export a shareable campaign shortlist PDF

**User story**

As a campaign manager, I want to download the shortlist as a PDF so that it can be reviewed and shared outside VibeMatch.

**Acceptance criteria**

- The shortlist provides an **Export PDF** action and downloads a campaign-named PDF.
- The report includes campaign name, brand, generation time, launch date, platforms, threshold, keywords, and shortlist count.
- Each creator row includes creator name, overall match, emotional alignment, platform/account details, and top emotions.
- Obsolete category and platform score columns are not included in the current emotion-only report.
- Missing optional values render safely, and the landscape table supports multiple rows/pages.

**Evidence:** `4d5e116`, `7904964`

## PBI-06 — Suggest campaign Vibe weights from a brief

**User story**

As a campaign manager, I want AI to turn a plain-language brief into starting Vibe weights so that I can configure the emotional target faster while retaining final control.

**Acceptance criteria**

- The suggestion brief starts with the campaign description and remains editable.
- A non-blank brief can request values for all 12 campaign Vibe axes.
- Gemini returns structured 0–100 weights and a short mood summary.
- Suggestions update only the Vibe sliders; campaign details and the shortlist threshold remain unchanged.
- Every suggested value remains manually adjustable.
- Loading prevents duplicate requests.
- Blank input, missing Gemini configuration, or an upstream failure shows a useful message and leaves the current slider values untouched so the manual path remains available.

**Evidence:** `0fa3f35`; maintainability comments in `51006f3`

## PBI-07 — Score Vibe Match using emotion-only RMSD

**User story**

As a campaign manager, I want the Vibe Match score to measure emotional resonance only so that platform and category eligibility do not distort how closely a creator feels like the campaign.

**Acceptance criteria**

- Category overlap and platform compatibility are handled by filtering and do not contribute to the numeric Vibe Match score.
- The 12 campaign Vibe controls are mapped to the eight stored Plutchik emotion dimensions used for matching.
- Emotional alignment is calculated as `1 - sqrt(sum((creator - campaign)^2) / 8)` across normalized emotion values.
- Identical profiles score 1.0; larger per-emotion deviations receive a larger penalty; missing profile data scores 0.
- Overall score and emotional-alignment score are identical, persisted to four decimal places, and evaluated against the campaign threshold.
- Recalculation updates the existing creator/campaign score rather than creating a duplicate.
- Obsolete category/platform score fields and database columns are removed.

**Evidence:** `b3c8727`

## PBI-08 — Explain filtering and Vibe scoring in the UI

**User story**

As a campaign manager, I want to understand who is considered and how scores are produced so that I can trust and interpret the shortlist.

**Acceptance criteria**

- The shortlist presents creator filtering and emotional scoring as two distinct stages.
- The filtering explanation identifies mandatory platform presence and optional follower/category filters.
- The scoring explanation covers the campaign target, measured creator profile, the 12-control-to-eight-emotion mapping, RMSD, aggregation, and threshold qualification.
- A detailed explainer opens from the shortlist and can be closed by its button, backdrop, or Escape key.
- The explainer has dialog semantics and an accessible title.
- Wording and displayed fields match the current emotion-only scoring model.

**Evidence:** `cfcb3dc`, `ab20717`

## PBI-09 — Select, create, and safely link a creator for analysis

**Status:** Implemented — the shared production startup blocker is captured in Follow-up PBI-01.

**User story**

As an analyst, I want to select an existing creator or establish a new one without duplicating channel ownership so that analysis is attached to the correct profile.

**Acceptance criteria**

- `GET /api/v1/creators` provides case-insensitive name search, paging, alphabetical ordering, and a page-size cap of 100.
- Creator search results include identity, linked YouTube handle/account, analysed-content count, and whether a profile exists.
- Sync with a valid creator ID can attach a previously unlinked channel to that creator.
- Sync without a creator ID creates exactly one creator, using the provided display name or handle as fallback, and links one YouTube account.
- Re-syncing the same channel reuses its existing creator/account.
- Attempting to attach a channel already owned by another creator returns a conflict.

**Evidence:** `02d3fb5`, `fa64d10`, with merged controller wiring corrected in `cc45c38`

## PBI-10 — Sync YouTube channels and discover likely Shorts

**Status:** Implemented — production migration follow-up required.

**User story**

As an analyst, I want VibeMatch to discover a creator's recent likely YouTube Shorts so that I can select relevant public content without manually uploading files.

**Acceptance criteria**

- Channel sync accepts an `@handle` or supported `youtube.com/@handle` URL.
- The requested upload search depth is configurable from 1 to 100, with a default of 10.
- Only public, non-live/non-upcoming videos between 1 and 180 seconds are eligible for Short classification.
- Explicit Shorts markers produce high confidence; post-15 October 2024 short-form uploads can produce medium confidence; qualifying legacy uploads up to 60 seconds can produce low confidence.
- Channel metadata, subscriber visibility, engagement data, and Short candidates are persisted without duplicating previously seen channels/videos.
- Sync returns the newest qualifying candidate; when none qualifies, the account is still updated and the candidate is `null`.
- Candidates can be retrieved individually or listed with pagination and a minimum-confidence filter.
- Configuration, channel-not-found, quota, conflict, invalid-input, and upstream API failures are mapped to useful API responses.
- The workflow does not download, proxy, or retain YouTube video files.
- Normal automated tests use mocked YouTube responses; the live quota-consuming smoke test is opt-in.

**Evidence:** `02d3fb5`, `fa64d10`

**Completion caveat:** production cannot validate the candidate entity until Follow-up PBI-01 adds its missing Flyway tables.

## PBI-11 — Analyse a YouTube Short with Gemini and refresh the creator profile

**Status:** Implemented — production migration follow-up required.

**User story**

As an analyst, I want a selected public Short analysed for emotional signals so that the creator's Vibe profile reflects their latest content.

**Acceptance criteria**

- `POST /api/v1/youtube/short-candidates/{id}/analyse` sends only a public HTTPS YouTube watch URL to Gemini.
- Gemini returns eight constrained Plutchik scores plus confidence, evidence, warnings, model, and prompt-version metadata.
- Analysis progress and results are persisted as pending, analysing, analysed, or failed.
- Concurrent attempts to analyse the same in-progress candidate return a conflict.
- Re-requesting an analysed candidate returns the stored result without another Gemini call or second profile update.
- A successful result updates the creator's aggregate emotional profile and analysed-content count exactly once.
- Failed work records a bounded reason and can be retried.
- Non-HTTPS and non-YouTube URLs are rejected before Gemini is called.

**Evidence:** `02d3fb5`, with runtime wiring corrected in `cc45c38`

**Completion caveat:** production cannot persist or validate analysis results until Follow-up PBI-01 adds the candidate and collection tables.

## PBI-12 — Provide an end-to-end creator analysis workspace

**Status:** Implemented — end-to-end production use inherits the database blocker in Follow-up PBI-01.

**User story**

As an analyst, I want one guided screen for finding, analysing, and reviewing a creator so that I can complete the workflow without using raw APIs.

**Acceptance criteria**

- Creator Analysis is reachable from the sidebar, home quick action, and `/analysecreator`.
- Existing-creator mode provides debounced search and reuses a linked, locked YouTube handle.
- New-creator mode accepts an optional display name and required handle/channel URL.
- Upload search depth is validated as a whole number from 1 to 100.
- The UI separates discovering and analysing states and prevents duplicate submissions while work is running.
- No candidate displays a clear no-Short state and does not call Gemini.
- A failed Gemini step retains the discovered candidate and offers an analysis-only retry.
- Success shows the candidate thumbnail/watch link, classification confidence, eight content scores, Gemini confidence/evidence/warnings, refreshed creator profile, and analysed-content count.
- Creator profile loading ignores stale requests; heatmap and timeline history read oldest-to-newest with consistent emotion colours and safe empty/error states.
- The workspace remains usable on narrow layouts and primary navigation has accessible labels.

**Evidence:** `fa64d10`, `40b1b2b`, plus profile resilience/integration refinements in `410ac15`, `cc45c38`, and `c1a5fb6`

## PBI-13 — Stabilise the merged YouTube account schema and wiring

**Technical outcome**

Make the merged integration compatible with existing account data and ensure the application/test context wires the new services predictably.

**Acceptance criteria**

- Migration V7 adds missing YouTube channel ID, subscriber-hidden, and API-managed columns when absent.
- Existing null flags are backfilled to `false`, then receive defaults and non-null constraints.
- Non-null YouTube channel IDs are unique while unrelated null values remain allowed.
- JPA account mappings match the migrated defaults and nullability.
- Merged controllers and multi-constructor services start with unambiguous dependency injection.
- Flyway is enabled in the integration profile.

**Evidence:** `cc45c38`, `d6990eb`

## PBI-14 — Retire the superseded manual upload and CSV ingestion flow

**Technical outcome**

Remove the obsolete ingestion path after public YouTube discovery and analysis become the supported creator-content workflow.

**Acceptance criteria**

- The content-upload page, file-upload component, and obsolete frontend route/navigation are removed.
- The separate iteration-one upload server and its package files are removed.
- The Spring content-upload controller, DTO, service, and creator CSV import service are removed.
- Navigation and documentation direct users to Creator Analysis instead of the legacy upload flow.
- No production source references remain to the retired upload/CSV components.

**Evidence:** `02d3fb5`

## Follow-up PBI-01 — Add the missing YouTube candidate Flyway schema

**Status:** Open — required before PBIs 10 and 11 are production-complete.

**Technical outcome**

Create and verify the database objects required by the implemented YouTube candidate discovery and analysis entities.

**Acceptance criteria**

- A new versioned Flyway migration creates `youtube_short_candidates` with every column required by `YoutubeShortCandidate`.
- The migration creates `youtube_short_candidate_tags`, `youtube_short_analysis_evidence`, and `youtube_short_analysis_warnings` with foreign keys to the candidate table.
- The candidate video ID uniqueness constraint and the account/published-date, confidence, and analysis-state indexes match the entity contract.
- Defaults, nullability, enum/string lengths, optimistic-lock versioning, and delete behavior are explicitly defined.
- A fresh PostgreSQL database migrates from empty to latest and starts successfully with `ddl-auto: validate`.
- An existing database migrates from V8 to latest without data loss and also passes schema validation.
- Integration coverage exercises channel sync and analysis against the Flyway-created schema rather than relying only on Hibernate `create-drop`.

**Evidence of gap:** `YoutubeShortCandidate` maps the four tables, but migrations V1–V8 contain no `youtube_short_*` table creation; production configuration uses `spring.jpa.hibernate.ddl-auto=validate`.

## Supporting work that is not a standalone PBI

- `fe406e1` is merge-conflict/test-integration cleanup and carries no independent user outcome.
- `51006f3` changes comments only and is evidence of maintainability work for PBI-06, not a separate backlog item.
- Merge commits such as `4a056a6`, `568cdc6`, `4e7edd1`, and `0115bdf` establish delivery history but do not duplicate their child commits as new PBIs.
