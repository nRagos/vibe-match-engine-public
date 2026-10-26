# Final QA — 26–27 October 2026

Reviewed `main` at `629544f`, plus the uncommitted fixes listed below. Times in this report are SAST (UTC+02:00). Visual checks used the computer-use skill and the in-app browser. All test campaigns, creators, and provider results used isolated H2 or disposable PostgreSQL databases; the application's configured database was not used.

## Fixes

- Gemini now continues through its bounded, three-model chain after connection failures and response-body timeouts. The live check exposed a timeout wrapped in `RestClientException` that previously escaped failover. A structured 429 identifying only the attempted model's request/token quota can also use the next configured model. The exhausted model stays in cooldown for at least 60 seconds and respects longer `RetryInfo` / `Retry-After` delays. Unknown, account-wide and spending quotas remain terminal, as do cancellation, TLS, invalid requests and authentication failures. The 31 client regression cases cover ordering, cooldowns, retry dates, mixed quotas, cancellation and transport failures.
- Cooldown updates preserve the longest deadline atomically: an overlapping success or shorter server/transport failure cannot erase a quota wait. Three latch-controlled interleaving tests cover this. Exhausted response-body timeouts now retain the transport category, so campaign suggestions show the recoverable timeout message while preserving the user's strengths; a service regression verifies that response.
- Mobile navigation now keeps all five destinations and Settings reachable at 320px and 375px, with keyboard labels retained and larger touch targets.
- The guided-tour spotlight now shares the modal focus trap. Focus starts on Skip, stays inside when tabbing, remains on Next between steps, and returns to Settings on Escape. Verified in the browser and with a regression test.
- Corrected the single-video evidence label to “1 video contributes”. Made the existing subscriber-count assertion accept the user's locale, including space grouping separators.
- PDF libraries now load only when a report is requested. The initial JavaScript bundle fell from 928.45 kB to 499.14 kB (about 46%); gzip fell from 297.79 kB to 158.34 kB. The remaining large ExcelJS chunk is already loaded only on demand.
- Resolved the Windows Java startup failure by explicitly supplying a short `jdk.net.unixdomain.tmpdir`. Windows gives `TEMP` precedence over `java.io.tmpdir`, so changing the latter alone did not help. The repeatable `scripts/start-visual-qa.ps1` launcher uses the short path and an isolated fixture database. No security settings were changed.
- The H2 visual fixture uses a mock for PostgreSQL-only background comment storage, removing its startup cleanup/recovery SQL warnings. The launcher started successfully with the final code.

## Verification

| Area | Result and scope |
| --- | --- |
| Frontend | Fresh follow-up run: 128 tests passed; lint and production build passed. Only the on-demand ExcelJS bundle retains a large-chunk warning. |
| Backend | Final complete run on 27 October: **296 passed, 11 opt-in/live cases skipped**, no failures or errors (307 discovered). Database cases were enabled. Log: `target/final-qa/backend-complete-final.log`. |
| PostgreSQL | Final rerun: all three migration/history checks, two campaign editing/matching concurrency checks, and six comment-storage checks passed against disposable PostgreSQL 16 on port 55432. Fresh migrations through V14 and both merged migration histories were covered. |
| Campaign creation and editing | Created a manual campaign, edited a decimal strength, discarded a dirty draft and reopened saved values. Save cleared the outdated shortlist and exports; filters stayed selected. Rerunning matching populated scores again. Both card and shortlist editors opened correctly. |
| Lists and restrictions | Campaign and creator search reset pagination correctly. Paging worked. Approved/reviewing campaigns offered editing; matching, pending, finalised, and archived fixture cards explained their read-only state. |
| Scores and explainability | Inspected score qualification, eight signed gaps, timestamps with explicit GMT+2, paired comparisons, formula modal, and expandable source coverage. Disclosure expansion stayed on the shortlist. Browse-only profiles had evidence without a campaign score. |
| Saved rationale | A real suggestion returned all eight valid reasons and provenance and was cached. Saved it in a disposable campaign, reopened it, and verified the original reasons plus “Adjusted by you” after a decimal adjustment. |
| Timeline and playback | Inspected a real analysed video on desktop and mobile. Its ten intervals loaded; keyboard seeking changed the time, and the timeline followed actual playback. Timestamped sources were labelled video + voice, excluding whole-video text. The creator-level single-item timeline correctly showed its insufficient-history message. |
| Exports | CSV, XLSX, and PDF downloads completed through the UI. Parsed the CSV to check the Unicode/quoted creator name, columns, and score. Export unit tests passed. The follow-up downloaded a real 13-page PDF after lazy loading and rendered all pages; the summary, comparisons, names, page numbers and layout were checked. |
| Themes and accessibility | Inspected Classic and Dark Mode, the seven theme choices, mobile layout, editable wheel keyboard control, modal Escape/focus restoration, dirty-draft choices, rationale disclosures, and the guided tour. |

## Live provider checks

The provider model catalogue listed all three configured models. These were actual outbound calls, with controlled outages explicitly distinguished below.

| Check | Observed result |
| --- | --- |
| `gemini-3.8-flash` | Returned actual HTTP 503 during the initial small probe, then HTTP 429 for its daily free-tier request quota during the 07:43 retest. This was a provider limit at that time, not a healthy-primary pass. |
| `gemini-3.6-flash` | Answered a small real JSON request. Later returned an actual 503 in the full pipeline, which continued to the final backup. |
| `gemini-3.5-flash-lite` | Answered a small real JSON request; also completed the real video and campaign suggestion requests. |
| Third-model failover | Injected 503 responses for the first two models, then made a real successful request to the third. All three ordered attempts were asserted. |
| Follow-up ordinary chain, 21:23 SAST | No injected errors and no model override: the configured primary returned a real 503; the second model (`gemini-3.6-flash`) answered successfully. Saved as `gemini-chain-live.json`. Per-model quota switching is covered deterministically by regression tests rather than deliberately exhausting paid quotas. |
| Full video pipeline | Used the backup chain in test configuration only, because the configured primary had exhausted its quota. A public 19-second fixture completed with Gemini video, Imentiv voice, and Imentiv text all `READY`; one video contributed to the profile. Cached scores, source blends, and ten timeline intervals were verified. Production configuration was unchanged. |
| Complete Gemini outage → Imentiv | Injected failures for all three Gemini models and reused the real completed Imentiv audio job. Audio remained `READY`; unavailable trust/anticipation stayed absent, rather than becoming zeroes or a fabricated complete profile. |
| Public comments → audience insight | Collected a bounded sample of ten public comments and completed actual Imentiv text analysis. An eight-emotion audience profile was persisted; the creator's content scores and emotional profile stayed unchanged. |

Raw, credential-free result artifacts are saved under `output/final-qa/`. The sample video was explicitly seeded as a provider integration fixture; this does not establish that normal discovery would classify that particular video as a Short.

## Limits and remaining observations

- The primary model did not return a successful response in the recorded checks. The repaired ordinary chain did succeed through the second model during the evening follow-up. Provider availability itself cannot be repaired in this application. The morning full-video pipeline used the documented test-only backup configuration.
- `TRANSCRIPT_SERVICE_URL` was not configured. The real text reading used Gemini's generated summary. The optional Whisper transcript service was not tested live.
- The Java restart issue is resolved. A fresh backend-driven visual pass checked live dashboard statistics, campaign card editing, decimal inputs, dirty-draft discard, shortlist matching, saving/invalidation/rerunning, score disclosure, PDF download, and 320px/375px layouts. Tour focus started on Skip, wrapped to Next, remained on Next across steps, and returned to Settings on Escape. Neither mobile view had page-level horizontal overflow.
- Docker recovery is complete following the user's explicit restart approval. Both temporary socket folders contained only empty socket files; these folders were preserved under timestamped backup names and replaced together. Docker started successfully, the project database restarted on port 5432, and all fresh PostgreSQL tests passed on the separate disposable port 55432. No database files, volumes or credentials were reset.
- An additional Windows-browser spot check on 27 October was stopped by the computer-use tool because that browser does not support its URL safety enforcement. No further browser actions were attempted. The completed in-app-browser visual checks and screenshots from 26 October remain the visual evidence for the UI changes; the final additional code changes affect backend fallback and QA fixtures.
- This is a local QA pass with representative fixtures, not a production deployment check or an exhaustive audit of every device/provider condition. No commits or pushes were made for these fixes.

Screenshots: [mobile score after editing](output/final-qa/mobile-score-fixed.jpg), [tour with working backend](output/final-qa/mobile-tour-fixed.jpg), [desktop live timeline](output/final-qa/live-video-timeline.jpg), [mobile live timeline](output/final-qa/mobile-live-timeline.jpg). PDF render overview: [all 13 pages](output/final-qa/report-contact.png).

Author: Gabriel Chetty
