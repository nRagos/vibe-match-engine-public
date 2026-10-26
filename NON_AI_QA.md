# Non-AI QA — 26 October 2026

Branch: `pbi/explainability`.

Automated and browser-based visual QA are complete for the workflows listed below. Resetting the browser session restored the supported in-app browser, so the web app could be exercised directly. The Windows native helper still reports `native pipe is unavailable`; native desktop control was not repaired. Web QA used a disposable H2 database and mocked external providers, separate from the user's database.

## Fixes

- Connected form labels and validation messages to their inputs; reject invalid calendar dates and names over the database's 255-character limit.
- Corrected follower-range text editing: negative/decimal input no longer becomes an unrelated positive integer; Enter commits and Escape reverts without advancing the campaign wizard.
- Prevented duplicate manual campaign submissions and preserved entered values after save failures.
- Added nested API validation for follower ranges, including maximum below minimum.
- Kept campaign entity collections mutable for Hibernate persistence.
- Fixed empty-dataset pagination and removed stale results after failed page reads. Added recovery actions and disabled stale cards while loading.
- Made campaign and creator card navigation keyboard accessible, linked the brand to home, and added a home fallback for direct-entry back navigation.
- Shared dialog focus trapping, Escape handling, focus restoration and scroll locking with settings. Added keyboard radio-group navigation and consistent theme selection.
- Clearly identified the existing login form as a validation preview; it does not authenticate users.
- Added dashboard and creator-profile read recovery. A failed content read now displays an error instead of pretending that no analysed content exists.
- Kept follower counts separate by platform and handled unavailable counts. Clamped chart pagination after history shrinks.
- Corrected CSV quoting for names, quotes, commas and multiline values; retained all eight columns and distinguished missing measurements from measured zero.
- Used safe export filenames, more reliable browser download cleanup, recoverable async export errors and duplicate-download prevention.
- Exported campaign profile scores from verified campaign context instead of the browse response's default score; browse-only exports omit campaign scores.
- Reset scroll position when changing pages or campaign wizard steps so headings remain visible.
- Stacked wizard actions on mobile, named the qualification slider for screen readers, reduced duplicate page padding and protected long creator/card titles from overflow.
- Clarified that filter changes apply to the next matching run while saved results remain visible.
- Corrected YouTube subscriber labels in cards and exports. Removed misleading cross-platform total reach from the PDF and added an explicit generation timezone.

## Verification

| Check | Result |
| --- | --- |
| Frontend non-AI QA, exports, modal focus, player cleanup, API errors | 55 passed |
| Campaign emotion editor non-AI regression selection, with mocked controllers | 21 passed; 7 suggestion cases excluded |
| Existing UI integration regressions after merging latest dev | 4 passed |
| Selected backend service, API, filter and local workflow tests | 29 passed |
| ESLint | Passed |
| Production build | Passed; existing large-chunk advisory remains |
| Git whitespace check | Passed |

The local workflow test exercises real controllers, services and a disposable H2 test database: manual campaign creation, campaign/creator browsing, saved profile/content reads, filtering, deterministic matching against fixture profiles, decimal emotion edits, match invalidation, dashboard statistics and deletion. Mutations are flushed at request boundaries and rolled back. Invalid requests and unknown IDs are checked as well.

Merge integration retained dev's three colour-vision themes alongside the original four themes. Keyboard navigation now covers all seven options, including selection persistence after reopening settings and wraparound between the groups. The integrated tree passed 80 selected frontend checks, 29 backend tests, lint and the production build. The seven suggestion-generation cases remained excluded from this merge verification.

Gemini, Imentiv and YouTube clients are mocked and verified unused in that workflow. Frontend unit-test controllers are mocked. No live AI inference, suggestion generation, video analysis or YouTube sync was invoked; no AI credits were consumed. No user campaigns or creators were deleted.

## Browser verification

Used the restored in-app browser at desktop size and a 390 × 844 mobile viewport, then reset the viewport override. Checked Classic, Dark Mode, Cyber and Vibey themes. The final browser console contained no errors or warnings.

- Created a manual campaign through the full wizard, including required-field errors, deadline keyboard entry, independent wheel controls and the default qualification threshold.
- Changed shortlist filters and calculated scores from stored fixture profiles only. Checked 23 ranked creators across three pages and keyboard expansion of score details without navigating the card.
- Checked the emotion editor at mobile size: focus trapping, decimal synchronization, unchanged Save disabled, Escape dirty-draft prompt, Keep editing, Discard, reopen and save. Saving cleared old results/exports and showed the rerun notice; rerunning used the retained filter choices.
- Edited from a campaign card on page two without navigation; saving preserved the page. Verified search empty states and restricted-status explanations.
- Checked creator pagination, page size, search, campaign-context profile, browse-only profile and profile export without an invented campaign score.
- Opened campaign and creator deletion confirmations and cancelled them. Positive deletion paths are covered by the disposable API workflow and automated UI tests.
- Downloaded real CSV, TXT, XLSX and PDF files through the browser. Inspected downloaded CSV headers and rendered the PDF's summary, continuation and creator pages. Regenerated and re-rendered the PDF after the audience/timezone corrections.
- Checked the login validation preview, 404 recovery, navigation, theme keyboard selection and focus restoration. Opened the analysis page only to inspect layout; did not invoke analysis or sync.

Screenshots are saved in `target/visual-qa/`: `shortlist-desktop.jpg`, `profile-mobile.jpg` and `editor-mobile.jpg`. PDF renders are in the same directory.

## Reproduce

From `react/com/vibematch`:

```powershell
npm.cmd test -- src/test/nonAiQa.test.jsx src/test/nonAiExports.test.js src/test/modalFocus.test.jsx src/test/playerCleanup.test.jsx src/test/apiErrors.test.js
node.exe node_modules/vitest/vitest.mjs run src/test/campaignEmotionEditing.test.jsx -t 'loads decimals|keeps matches unchanged|guards dirty|rejects invalid|rejects all|blocks duplicate|keeps the draft|allows unchanged|opens editing|clears old cards|ignores an old|campaign cards read-only|keeps the shortlist editor'
npm.cmd run lint
npm.cmd run build
```

From the repository root:

```powershell
.\mvnw.cmd -q -o '-DargLine=-Djava.io.tmpdir=D:/vibe-match/vibe-match-engine/target/test-tmp' '-Dtest=NonAiWorkflowTest,CampaignServiceTest,CampaignEmotionEditingTest,CampaignEmotionEndpointTest,CreatorQueryServiceTest,CreatorFilterSpecificationsTest' test
git diff --check
```

For isolated browser QA, start the test-only host from the repository root:

```powershell
.\mvnw.cmd -q -o test-compile spring-boot:test-run '-Dspring-boot.run.main-class=com.vibematch.qa.NonAiVisualQaApplication'
```

In another shell, start the frontend from `react/com/vibematch`:

```powershell
$env:VITE_API_BASE='http://localhost:8081/api/v1'
npm.cmd run dev -- --host 127.0.0.1 --port 5173 --strictPort
```

The QA host binds to loopback on port 8081, seeds disposable fixtures and blocks AI/external-sync mutations. Its four provider clients are mocks. Never point this host at a real database.

## Limits

Native Windows desktop control and the Android share sheet remain unverified. Video-player cleanup and interaction use offline fixtures in automated tests; live external playback was not exercised. Authentication remains an existing preview rather than a connected service. AI provider behavior was deliberately excluded. The build's existing large-chunk advisory remains.
