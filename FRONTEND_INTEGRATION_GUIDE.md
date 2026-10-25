# Frontend Integration Guide: Connecting to the Hosted Backend

This guide explains what changes in the React frontend now that the Spring Boot backend is hosted on Azure App Service, rather than only running on `localhost:8080`. It also documents the current REST API surface so frontend work can be done without re-reading the Java source each time.

## 1. Base URL Change

The backend is now hosted on Azure App Service. The production base URL is:

```
https://vibematch-dagzcwhehwbpdkh8.austriaeast-01.azurewebsites.net
```

Every controller file under `react/com/vibematch/src/controllers/` currently hardcodes the local backend address as a module-level constant:

```js
const API_BASE = "http://localhost:8080/api/v1";
```

This appears in all four controller files:

- `react/com/vibematch/src/controllers/campaignController.js`
- `react/com/vibematch/src/controllers/creatorController.js`
- `react/com/vibematch/src/controllers/statsController.js`
- `react/com/vibematch/src/controllers/youtubeController.js`

Hardcoding the address means the frontend can only ever talk to a backend running on the developer's own machine. To support both local development and the hosted backend, the recommended pattern is a Vite environment variable.

### Setting up the environment variable

Create a `.env` file at the React project root (`react/com/vibematch/`, alongside `package.json` and `vite.config.js`). For local development, point it at the local backend:

```
VITE_API_BASE=http://localhost:8080/api/v1
```

To point the same frontend at the hosted backend instead, use:

```
VITE_API_BASE=https://vibematch-dagzcwhehwbpdkh8.austriaeast-01.azurewebsites.net/api/v1
```

Vite only exposes environment variables prefixed with `VITE_` to client-side code, and only reads `.env` at startup, so `npm run dev` needs to be restarted after changing this value.

### Updating the controller files

In each of the four files above, replace the hardcoded constant:

```js
// Before
const API_BASE = "http://localhost:8080/api/v1";

// After
const API_BASE = import.meta.env.VITE_API_BASE;
```

No other line in these files needs to change, since every request already builds its URL from `API_BASE`.

`.env` should not be committed if it points at anything other than the shared local default, so add it to `.gitignore` if it is not already ignored, and keep a `.env.example` alongside it documenting the expected variable.

## 2. CORS Configuration

CORS (Cross-Origin Resource Sharing) is a browser security mechanism: a script running on one origin (scheme, host, and port) is blocked by the browser from reading the response of a request made to a different origin, unless the server explicitly opts in by sending permissive `Access-Control-Allow-Origin` (and related) response headers. This is enforced by the browser, not by the calling code, so nothing in the React app can work around a missing header. The backend is what controls which origins are allowed, and that is where any fix has to happen.

### Where the allowed origins are declared

CORS origins are configured centrally in `SecurityConfig.corsConfigurationSource()`. Use an origin already allowed there for local development, or add the project's actual frontend origin to that explicit list. Controllers do not need separate CORS annotations.

## 3. API Endpoints Reference

All paths below are relative to the base URL described in Section 1 (`{VITE_API_BASE}`, e.g. `http://localhost:8080/api/v1` locally). The Java backend has no `server.servlet.context-path` configured, so the `/api/v1` prefix shown here is the full path from the domain root.

### CampaignController (`/api/v1/campaigns`)

#### `POST /api/v1/campaigns`

Creates a new campaign from a submitted brief.

Request body (`CreateCampaignDTO`):

| Field | Type | Required |
|---|---|---|
| `campaignName` | string | yes, not blank |
| `brand` | string | yes, not blank |
| `description` | string | no |
| `launchDate` | string (ISO date, e.g. `"2026-08-01"`) | no |
| `region` | string | no |
| `platformRequirements` | array of `{ platform: string, followerMin: number, followerMax: number }` | no, defaults to `[]` |
| `keywords` | array of strings | no, defaults to `[]` |
| `vibeThreshold` | integer, 0 to 100 | no, server defaults to 70 when omitted |
| `emotionalProfile` | object, see below | yes |

`emotionalProfile` (also used in responses and in `suggest-vibe`) is a flat object with exactly eight numeric fields: `joy`, `trust`, `fear`, `surprise`, `sadness`, `disgust`, `anger`, `anticipation`. All fields are independent strengths from 0 to 100; at least one must be positive.

Response: `201 Created`, body `CampaignResponseDTO`:

| Field | Type |
|---|---|
| `id` | string (UUID) |
| `campaignName` | string |
| `brand` | string |
| `description` | string |
| `launchDate` | string |
| `region` | string |
| `platforms` | array of strings, platform display names (e.g. `"TikTok"`) |
| `status` | string, one of `PENDING_APPROVAL`, `APPROVED`, `MATCHING`, `REVIEWING`, `FINALISED`, `ARCHIVED` |
| `creatorCount` | integer, number of creators currently meeting the threshold |
| `platformRequirements` | array of `{ platform, followerMin, followerMax }` |
| `keywords` | array of strings |
| `vibeThreshold` | integer, 0 to 100 |
| `emotionalProfile` | object, the eight emotions |

Newly created campaigns are saved with `status` already set to `APPROVED`; there is no separate manual approval step wired up yet, despite `PENDING_APPROVAL` existing as a status value.

Errors: `400` if `campaignName` or `brand` is blank, or `vibeThreshold` is outside 0 to 100.

#### `POST /api/v1/campaigns/suggest-vibe`

Proposes starting positions for the eight emotion controls from a plain-language campaign brief, using Gemini. This is advisory only: the frontend seeds the sliders with the result and the user remains free to edit them by hand.

Request body (`SuggestVibeRequestDTO`):

| Field | Type | Required |
|---|---|---|
| `description` | string, max 1000 characters | yes, not blank |

Response: `200 OK`, body `VibeSuggestionDTO`:

| Field | Type |
|---|---|
| `emotionalProfile` | object, the eight emotions, each 0 to 100 |
| `summary` | string, one sentence describing the mood |
| `usable` | boolean; apply the profile only when true |
| `rejectionReason` | explanation when unusable |

Errors: `400` blank or missing description, `503` no Gemini API key configured, `502` the Gemini call failed or returned an unusable payload. See Section 5 for how the frontend should handle these.

#### `GET /api/v1/campaigns`

Returns a page of campaigns. Optional `page`, `size`, and `query` parameters select the page. Response: `200 OK`, an object with `content`, `page`, `size`, `totalElements`, and `totalPages`. `content` contains campaign DTOs.

#### `GET /api/v1/campaigns/{id}/creators`

Returns the creators currently qualifying for a campaign (their saved vibe-match score meets the campaign's threshold).

Path parameter: `id` (campaign UUID).

Response: `200 OK`, array of `CreatorProfileDTO`:

| Field | Type |
|---|---|
| `id` | string (UUID) |
| `name` | string |
| `age` | integer, nullable |
| `gender` | string, nullable |
| `country` | string, nullable |
| `vibeMatchScore` | number, 0 to 100 |
| `emotionalAlignmentScore` | number, nullable, 0 to 100 |
| `platforms` | array of `{ name: string, handle: string, followers: number }` |
| `emotionalProfile` | object, emotion name to number (0 to 100), sorted highest first |

Errors: `404` if the campaign does not exist (including when `id` is not a valid UUID).

#### `POST /api/v1/campaigns/{id}/filter-creators`

Filters creators against a campaign's platform, category, and follower requirements, using whichever toggleable dimensions the caller has enabled, and caches the resulting candidate id list against the campaign for one hour. See Section 4 for the full workflow.

Path parameter: `id` (campaign UUID).

Request body (`FilterRequestDTO`):

| Field | Type | Required |
|---|---|---|
| `activeDimensions` | array of `"CONTENT_CATEGORY"` and/or `"FOLLOWER_RANGE"` | no, `null` or omitted means all dimensions |

Response: `200 OK`, body `FilterResultDTO`:

| Field | Type |
|---|---|
| `candidateIds` | array of strings (UUIDs) |
| `matchCount` | integer, `candidateIds.length` |
| `activeDimensions` | array of the dimensions actually applied (echoes the resolved value, including the "all dimensions" fallback) |

Errors: `404` if the campaign does not exist.

#### `POST /api/v1/campaigns/{id}/match`

Runs matching against the creators most recently cached by `filter-creators` for this campaign, persists the resulting scores, and returns the creators that clear the campaign's threshold.

Path parameter: `id` (campaign UUID). No request body.

Response: `200 OK`, array of `CreatorProfileDTO` (same shape as `/creators`).

Errors: `404` if the campaign does not exist. `409` if the campaign is not in a matchable state (it must be `APPROVED`, `MATCHING`, or `REVIEWING`), or if no filter results are cached for the campaign, either because `filter-creators` was never called or because the one-hour cache entry has expired. See Section 4.

### CreatorController (`/api/v1/creators`)

#### `GET /api/v1/creators`

Returns a paginated, searchable list of creators, used by the creator picker.

Query parameters:

| Parameter | Type | Default |
|---|---|---|
| `query` | string | `""` |
| `page` | integer | `0` |
| `size` | integer | `20` |

Response: `200 OK`, body `PagedResponse<CreatorPickerResponse>`:

| Field | Type |
|---|---|
| `content` | array of `{ id: string (UUID), name: string, youtubeAccountId: string (UUID) or null, youtubeHandle: string or null, analysedContentCount: integer, hasEmotionalProfile: boolean }` |
| `page` | integer |
| `size` | integer |
| `totalElements` | number |
| `totalPages` | integer |

#### `GET /api/v1/creators/{id}/emotion-heatmap`

Returns a creator's overall vibe values plus one column per segment of their emotional arc, for the heatmap on the creator profile page.

Path parameter: `id` (creator UUID).

Response: `200 OK`, body `CreatorEmotionHeatmapDTO`:

| Field | Type |
|---|---|
| `creatorId` | string |
| `creatorName` | string |
| `arcShape` | string, nullable, one of `STABLE`, `RISING`, `FALLING`, `SPIKING`, `MIXED` |
| `peakEmotion` | string, nullable |
| `overall` | object, emotion name to number (0 to 100) |
| `segments` | array of `{ startPosition: number (0 to 1), endPosition: number (0 to 1), startSecond: integer or null, endSecond: integer or null, emotions: object of emotion name to number (0 to 100) }` |

Errors: `404` if the creator does not exist (including when `id` is not a valid UUID).

### StatsController (`/api/v1/stats`)

#### `GET /api/v1/stats/dashboard`

Returns the headline numbers shown in the home page's stat tiles.

No request body or parameters. Response: `200 OK`, body `DashboardStatsDTO`:

| Field | Type |
|---|---|
| `activeCampaigns` | number |
| `creatorsTracked` | number |
| `averageMatchScore` | number, nullable, `null` when nothing has been scored yet |

### ContentUploadController

There is no `ContentUploadController` in this codebase. If content-upload functionality is added later, it should be documented here.

### YoutubeController (`/api/v1/youtube`)

This is the closest existing equivalent to a content-upload controller: it syncs a creator's YouTube channel and runs emotion analysis on Shorts candidates found there. All endpoints share the same error handling, defined in `YoutubeControllerAdvice`: `400` for a bad request, `404` for a missing channel or candidate, `409` for a conflicting operation, `429` if the YouTube Data API quota is exhausted, `503` if the YouTube API key is not configured, and `502` for any other upstream API or analysis failure.

#### `POST /api/v1/youtube/channels/sync`

Syncs (or re-syncs) a YouTube channel by handle: fetches the channel, scans its recent uploads, and classifies which are Shorts candidates.

Request body (`YoutubeChannelSyncRequest`):

| Field | Type | Required |
|---|---|---|
| `handle` | string, max 255 | yes, not blank |
| `creatorId` | string (UUID) | no |
| `displayName` | string, max 255 | no |
| `maxVideos` | integer, 1 to 100 | no |

Response: `200 OK`, body `YoutubeChannelSyncResponse`:

| Field | Type |
|---|---|
| `creatorId`, `youtubeAccountId` | string (UUID) |
| `channelId`, `handle`, `channelTitle` | string |
| `subscriberCount` | number |
| `subscriberCountHidden` | boolean |
| `uploadsScanned`, `candidatesInserted`, `candidatesUpdated`, `highConfidenceCandidates`, `mediumConfidenceCandidates`, `lowConfidenceCandidates` | integer |
| `syncedAt` | string (ISO instant) |
| `latestShortCandidate` | object or `null`, `{ id: string (UUID), title: string, thumbnailUrl: string, watchUrl: string, confidence: "LOW"\|"MEDIUM"\|"HIGH", analysisState: string, publishedAt: string (ISO instant) }` |
| `shortCandidates` | array of the same candidate summaries, ordered oldest-to-newest and limited only by the requested upload scan range |

Errors: `404` if no channel exists for the given handle.

#### `GET /api/v1/youtube/accounts/{accountId}/short-candidates`

Lists Shorts candidates found for a YouTube account, filtered by minimum confidence and paginated.

Path parameter: `accountId` (UUID). Query parameters:

| Parameter | Type | Default |
|---|---|---|
| `minConfidence` | `"LOW"` \| `"MEDIUM"` \| `"HIGH"` | `"MEDIUM"` |
| `page` | integer | `0` |
| `size` | integer | `20` |

Response: `200 OK`, `PagedResponse<YoutubeShortCandidateResponse>` (see the field list under the next endpoint for the item shape).

#### `GET /api/v1/youtube/short-candidates/{candidateId}`

Returns a single Shorts candidate.

Path parameter: `candidateId` (UUID). Response: `200 OK`, body `YoutubeShortCandidateResponse`:

| Field | Type |
|---|---|
| `id`, `youtubeAccountId`, `creatorId` | string (UUID) |
| `youtubeVideoId`, `title`, `description`, `thumbnailUrl`, `watchUrl` | string |
| `tags` | array of strings |
| `publishedAt` | string (ISO instant) |
| `durationSeconds` | number |
| `viewCount`, `likeCount`, `commentCount` | number, nullable |
| `confidence` | `"LOW"` \| `"MEDIUM"` \| `"HIGH"` |
| `classificationReason` | string |
| `analysisState` | string |
| `analysisModel`, `promptVersion` | string, nullable |
| `analysisConfidence` | number, nullable |
| `analysedAt` | string (ISO instant), nullable |
| `failureDetails` | string, nullable |

Errors: `404` if the candidate does not exist.

#### `POST /api/v1/youtube/short-candidates/{candidateId}/analyse`

Runs Gemini-based emotion analysis on a Shorts candidate and persists the result onto the creator's emotional profile.

Path parameter: `candidateId` (UUID). No request body.

Response: `200 OK`, body `YoutubeAnalysisResponse`:

| Field | Type |
|---|---|
| `candidateId`, `creatorId` | string (UUID) |
| `state` | string |
| `model`, `promptVersion` | string |
| `scores` | object, Plutchik emotion scores |
| `confidence` | number |
| `evidence`, `warnings` | array of strings |
| `analysedAt` | string (ISO instant) |
| `analysedContentCount` | integer |
| `creatorEmotionalProfile` | object, emotion name to number |

Errors: `404` if the candidate does not exist. `409` if the candidate is already being analysed.

#### `POST /api/v1/youtube/short-candidates/analyse-batch`

Analyses the exact candidates returned by a channel sync. The server validates
that they belong to one YouTube account, sorts them by `publishedAt` ascending,
and calls Gemini sequentially so the newest Short receives the recency boost.

Request body:

| Field | Type | Required |
|---|---|---|
| `candidateIds` | array of 1 to 100 UUID strings | yes |

Response: `200 OK`, body `YoutubeBatchAnalysisResponse`:

| Field | Type |
|---|---|
| `candidateCount` | integer |
| `analyses` | array of `YoutubeAnalysisResponse`, oldest-to-newest |
| `latestAnalysis` | `YoutubeAnalysisResponse` for the newest candidate |

The batch is fail-fast: if an older candidate fails, newer candidates are not
started. Retrying the same batch is safe because completed candidate analyses
are idempotent.

## 4. Filter-then-Match Workflow

Matching a campaign against creators is a mandatory two-step flow, not a single call:

1. **Filter first.** `POST /api/v1/campaigns/{id}/filter-creators` computes which creators satisfy the campaign's platform presence and (optionally) its content-category and follower-range requirements, and caches the resulting list of candidate ids against the campaign.
2. **Then match.** `POST /api/v1/campaigns/{id}/match` scores only the creators from that cached list, not every creator in the system.

If `match` is called before `filter-creators` has ever run for that campaign, or before it has completed since a rejection, the backend has no cached candidate list to score and returns `409 Conflict`.

The cached candidate list lives for **one hour** (`expireAfterWrite=1h` in the Caffeine cache configuration). After an hour of inactivity, the cache entry is evicted, and the next `match` call returns `409` again until `filter-creators` is re-run.

### `activeDimensions`

`activeDimensions` on the filter request controls which toggleable filter chips are applied:

- Passing `null`, or omitting the field entirely, is treated as "all dimensions active", not "no dimensions". This matters: an empty or missing payload does not silently widen the shortlist back to every platform-eligible creator.
- Passing a subset (e.g. just `["CONTENT_CATEGORY"]`) relaxes filtering to only that dimension, widening the candidate pool.

There are currently two `FilterDimension` values:

- `CONTENT_CATEGORY`, matches creators against the campaign's keywords/content categories.
- `FOLLOWER_RANGE`, matches creators against the campaign's per-platform follower requirements.

**Platform presence is always checked and is not a toggleable dimension.** A creator with no presence on any platform the campaign requires can never qualify, regardless of which `activeDimensions` are enabled or disabled.

### Example: filter, retry with fewer dimensions if empty, then match

```js
const API_BASE = import.meta.env.VITE_API_BASE;

async function filterCreators(campaignId, activeDimensions) {
    const response = await fetch(`${API_BASE}/campaigns/${campaignId}/filter-creators`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ activeDimensions }),
    });
    if (!response.ok) {
        throw new Error(`Filter request failed: ${response.status}`);
    }
    return response.json(); // { candidateIds, matchCount, activeDimensions }
}

async function runMatch(campaignId) {
    const response = await fetch(`${API_BASE}/campaigns/${campaignId}/match`, {
        method: "POST",
    });
    if (response.status === 409) {
        throw new Error("Filtering must be run again before matching.");
    }
    if (!response.ok) {
        throw new Error(`Match request failed: ${response.status}`);
    }
    return response.json(); // CreatorProfileDTO[]
}

async function filterThenMatch(campaignId) {
    // Step 1: filter with every dimension active first.
    let result = await filterCreators(campaignId, ["CONTENT_CATEGORY", "FOLLOWER_RANGE"]);

    // Step 2: if nothing qualifies, relax to a single dimension and try again.
    if (result.matchCount === 0) {
        result = await filterCreators(campaignId, ["CONTENT_CATEGORY"]);
    }

    if (result.matchCount === 0) {
        // Still nothing: platform presence alone found no eligible creators.
        return [];
    }

    // Step 3: match against whichever candidate list is now cached.
    return runMatch(campaignId);
}
```

## 5. Error Handling

At minimum, the frontend should handle:

- **`404`**: the campaign or creator id in the URL does not exist (or is not a valid UUID). Show a "not found" message and offer a way back to the relevant list page (campaigns or creators), rather than leaving the user on a blank detail page.
- **`409`**: `match` was called without a prior `filter-creators` call for that campaign, or the one-hour filter cache has expired. Tell the user filtering needs to be (re-)run, and ideally re-run `filter-creators` automatically before retrying `match`, as in the Section 4 example.
- **`503`** (`suggest-vibe` only): the Gemini API key is not configured on the backend. This is expected to be non-fatal: fall back silently to the manual vibe sliders and let the user set them by hand, since the suggestion is advisory only.
- **`502`** (`suggest-vibe` only): the Gemini call itself failed, or returned a response the backend could not parse. Treat this the same way as `503`: fall back to the manual sliders, optionally with a small "couldn't generate a suggestion, please set these manually" note.

## 6. Environment Setup for Local Development

For a frontend developer who has just cloned the repository and wants to run the React app against the hosted Azure backend rather than a local Spring Boot instance:

1. Open a terminal and navigate to the React project directory:

   ```bash
   cd react/com/vibematch
   ```

2. Create a `.env` file in that directory containing:

   ```
   VITE_API_BASE=https://vibematch-dagzcwhehwbpdkh8.austriaeast-01.azurewebsites.net/api/v1
   ```

3. Install dependencies and start the dev server:

   ```bash
   npm install
   npm run dev
   ```

4. Open the URL Vite prints in the terminal (by default `http://localhost:5173`) in a browser.

This only works once the hosted backend's CORS configuration allows the origin the dev server is actually running on. By default that is `http://localhost:5173`, which is already permitted (see Section 2), so no backend change should be needed for this specific workflow. If Vite falls back to a different port because 5173 is already in use, or the app is later deployed rather than run locally, the backend's allowed origins will need updating first, or requests will fail with a CORS error in the browser console rather than a clear HTTP error.

## Eight-emotion review and timeline contracts

Existing campaigns include `emotionReviewRequired=true`. Show the review editor and submit all eight percentages to `PATCH /api/v1/campaigns/{id}/emotional-profile` before requesting new matching. New campaigns are already reviewed. Suggestion failures use ProblemDetail with an actionable `detail` and `code`: 429 quota, 503 configuration, 504 timeout, or 502 upstream/response failure. Invalid or unusable briefs preserve manual controls.

`GET /api/v1/creators/{id}` supplies the current profile, contribution/refresh counts, and the archived prior profile for reference. Analysis scores use independent 0?1 strengths; creator/campaign display DTOs use percentages. Analysis responses separate `providerScores`, `contentScores`, and `creatorEmotionalProfile`; never substitute the creator aggregate for the current video's blend. Unmeasured provider dimensions are null.

`GET /api/v1/youtube/short-candidates/{id}/timeline` returns versioned two-second samples. Playback does not request providers. Explicit `?refresh=true` on the existing analysis endpoints refreshes older videos, subject to the UTC daily allowance. The analysis page processes older videos first, then streams the latest once. It does not launch stream and batch requests for the same video.

See the [project README](README.md#eight-emotion-release) for the eight-emotion overview and runtime configuration. Generated implementation notes are kept locally and excluded from Git.
