# Campaign Creator Filtering: Frontend Integration Guide

This document explains the campaign creator filtering feature from the outside: what it does, how a user moves through it, and exactly what the two HTTP endpoints expect and return. It assumes no prior knowledge of the backend and describes only what is observable by calling the API. If you are building or maintaining the creator-discovery screens in the React app, this is the reference you need.

## 1. What this feature does

A campaign describes, among other things, which social media platforms a creator must be on, what content categories they should cover, and what follower range they should sit in on each required platform. Filtering is the step where the backend takes those requirements and returns the list of creator IDs that currently satisfy them. That list is called the campaign's candidate shortlist.

Filtering is not the same as matching. Filtering answers "which creators are even eligible for this campaign?" using simple, fast, structural checks (platform presence, category overlap, follower range). Matching is a heavier, more expensive process: it takes the candidate shortlist filtering produced, scores each of those creators against the campaign's emotional profile, category overlap, and platform compatibility, and saves a vibe-match score for each one. Matching only ever scores the creators that filtering already selected; it never scores every creator in the system.

Because of that relationship, filtering is a mandatory step, not an optional one. The backend does not keep a live, always-up-to-date candidate list for every campaign; it computes one only when you call the filter endpoint, and it holds onto the result in a short-lived, per-campaign cache. When you call the matching endpoint, it reads directly from that cache. If nothing has been cached yet for that campaign (because filtering was never run, or because the cached result expired), matching refuses to run and returns an error rather than silently falling back to scoring everyone. The frontend must call the filter endpoint at least once for a campaign before it can successfully call the match endpoint for that same campaign.

Each successful filter call overwrites whatever was previously cached for that campaign. There is no history of past filter runs; only the most recent one is ever available to matching.

## 2. User journey

This section walks through the situations the UI needs to handle, in terms of what the user sees and what the frontend does about it.

**Happy path.** The user opens a campaign's creator-discovery screen with every filter dimension chip switched on by default. The frontend calls the filter endpoint with all dimensions active (or simply omits the dimensions field, which the backend treats the same way). The response comes back with a non-zero `matchCount` and the list of candidate IDs. The user reviews the count, is satisfied, and clicks "Run Matching." The frontend calls the match endpoint for the same campaign, which scores exactly the creators from that last filter call and returns the qualified shortlist.

**Zero results.** The user filters with all dimensions on and gets `matchCount: 0`. The UI should not treat this as an error; it is a valid, meaningful outcome meaning no creator currently satisfies every active constraint simultaneously. The UI should prompt the user to relax one of the toggle chips (for example, turn off the follower-range constraint) and re-filter. The frontend calls the filter endpoint again with the same campaign ID but a smaller `activeDimensions` set.

**Multi-round relaxation.** The user may need to turn off more than one dimension before finding any candidates, for example disabling follower range first, seeing `matchCount` still at zero, then also disabling content category. Each toggle change should trigger a fresh call to the filter endpoint with the updated `activeDimensions` set; there is no partial or incremental filtering, each call is a complete recomputation from scratch based on whatever dimensions are active at that moment.

**Structurally unmatchable campaign.** If the user disables every toggleable dimension (sending an explicit empty `activeDimensions` set, not omitting the field) and `matchCount` is still zero, this means something more fundamental than any toggle can fix: no creator in the system is present on any of the platforms the campaign requires. Platform presence is not a toggle the user can turn off (see Section 4), so a zero result with zero active dimensions is a hard floor. The UI should recognise this specific combination (`matchCount: 0` and an empty `activeDimensions` array in the response) and show a distinct message explaining that no creators exist on the campaign's required platforms at all, and suggest the user go back and edit the campaign's platform requirements rather than continuing to toggle chips that cannot help.

**Re-filter before matching.** If the user changes chips and re-filters multiple times before ever clicking "Run Matching", that is fine: each filter call simply overwrites the previous cached result for that campaign. Only the most recent filter call's candidates are what matching will use. The UI does not need to do anything special here beyond making sure it is always displaying and acting on the response from the most recent filter call, not a stale one (see Section 6 for a note on race conditions between requests).

**Cache expiry.** If the user filters, then waits too long before clicking "Run Matching", or never filters at all, the backend has nothing cached for that campaign, and the match endpoint returns an error rather than a shortlist. From the frontend's perspective, this looks identical whether the campaign was simply never filtered or was filtered so long ago that the cached result aged out: the backend does not distinguish between those two cases, so the UI shouldn't try to either. The recovery is the same either way: show a message telling the user their candidate selection has expired (or was never generated) and prompt them to filter again, then let them retry matching once filtering succeeds.

## 3. API reference

### `POST /api/v1/campaigns/{id}/filter-creators`

**Purpose.** Computes the candidate shortlist for a campaign given a set of active filter dimensions, caches it, and returns it. Every successful call replaces whatever was previously cached for that campaign.

**Path parameter.** `id`: the campaign's UUID, as a path segment.

**Request body.** A JSON object with a single field:

| Field | Type | Required | Notes |
|---|---|---|---|
| `activeDimensions` | array of `FilterDimension` strings | No | If omitted, `null`, or the key is missing entirely, the backend treats this as "apply every dimension." To apply **no** toggleable dimensions, send an explicit empty array; do not omit the field for that case. |

A request body must still be sent (at minimum `{}`) even when you want the default "all dimensions" behaviour: the endpoint does not accept a completely empty request body.

Example: filter with every dimension active (equivalent to omitting the field).

```json
{
  "activeDimensions": ["CONTENT_CATEGORY", "FOLLOWER_RANGE"]
}
```

Example: filter with only content category active.

```json
{
  "activeDimensions": ["CONTENT_CATEGORY"]
}
```

Example: filter with no toggleable dimensions (baseline platform-presence check only).

```json
{
  "activeDimensions": []
}
```

**Response body.** On success, HTTP 200 with:

| Field | Type | Notes |
|---|---|---|
| `candidateIds` | array of UUID strings | The creator IDs that satisfy every currently applied filter. |
| `matchCount` | integer | Always equal to `candidateIds.length`; the count is provided directly so the UI does not need to compute it. |
| `activeDimensions` | array of `FilterDimension` strings | The dimensions actually applied, including the "all dimensions" default if the request omitted the field. Use this to reconcile the UI's chip state with what the server used, rather than trusting what you sent. |

Example response:

```json
{
  "candidateIds": [
    "51acb491-ea30-47ad-88d7-a475bdcb7125",
    "00ca9f8e-3dab-4d96-89ed-698fe1b8ec41"
  ],
  "matchCount": 2,
  "activeDimensions": ["CONTENT_CATEGORY", "FOLLOWER_RANGE"]
}
```

**Error responses.**

- **404 Not Found**: no campaign exists with the given `id`.

```json
{
  "status": 404,
  "error": "Campaign not found: 11111111-1111-1111-1111-111111111111",
  "timestamp": "2026-07-21T00:07:50.949Z"
}
```

There is no status-based error for this endpoint: it does not check the campaign's lifecycle state, so it can be called against a campaign in any status as long as the campaign exists.

### `POST /api/v1/campaigns/{id}/match`

**Purpose.** Scores every creator in the campaign's currently cached candidate shortlist, saves a vibe-match score for each, moves the campaign to `REVIEWING` status (or leaves it there if it was already `REVIEWING`; matching can be re-run to re-score), and returns the creators whose score cleared the campaign's qualification threshold.

**Path parameter.** `id`: the campaign's UUID, as a path segment.

**Request body.** None.

**Response body.** On success, HTTP 200 with a JSON array of qualified creator objects. Each object includes the creator's id, name, overall vibe-match score, the three component scores behind it (emotional alignment, category overlap, platform compatibility, each 0 to 100 or `null` if not computed), their platforms, and their emotional profile.

Example response:

```json
[
  {
    "id": "51acb491-ea30-47ad-88d7-a475bdcb7125",
    "name": "Qualifying Creator",
    "age": null,
    "gender": null,
    "country": null,
    "vibeMatchScore": 82.5,
    "emotionalAlignmentScore": 90.0,
    "categoryOverlapScore": 100.0,
    "platformCompatibilityScore": 50.0,
    "platforms": [
      { "name": "Instagram", "handle": "qualifying_creator", "followers": 5000 }
    ],
    "emotionalProfile": {
      "joy": 0.8,
      "trust": 0.6
    }
  }
]
```

An empty array is a valid, non-error response: it means the candidates were scored, but none of them cleared the campaign's threshold.

**Error responses.**

- **409 Conflict**: no filter results are cached for this campaign. This is returned whether filtering was never run for this campaign, or was run but the cached result has since expired.

```json
{
  "status": 409,
  "error": "No filter results cached. Run filtering before matching.",
  "timestamp": "2026-07-21T00:07:50.949Z"
}
```

- **409 Conflict**: the campaign is not in a status that allows matching (it must be `APPROVED`, `MATCHING`, or `REVIEWING`).

```json
{
  "status": 409,
  "error": "Campaign must be APPROVED, MATCHING, or REVIEWING before matching can run. Current state: FINALISED",
  "timestamp": "2026-07-21T00:07:50.949Z"
}
```

- **404 Not Found**: no campaign exists with the given `id`. Same shape as the filter endpoint's 404 above.

Both 409 responses share the same status code and body shape; distinguish them, if you need to, by matching on the `error` message text.

## 4. FilterDimension enum

`FilterDimension` has exactly two values today, and both are optional: the frontend controls which ones are active per filter call.

**`CONTENT_CATEGORY`**: the existing API value for the **Keyword match** chip. A creator qualifies when any campaign keyword or phrase appears in a saved creator category, YouTube video title, description, or tag. Imported creators do not need manually assigned categories or completed emotion analysis for their saved video metadata to be searchable. Older campaigns with terms stored only in their category list remain supported.

Matching ignores case and normalises whitespace. Complete words and contiguous phrases are matched: `fashion` matches `#Fashion` and `fashion tips`, while `art` does not match `party`. A phrase such as `skin care` can span spaces or line breaks within one field, but cannot combine a title ending in `skin` with a description beginning in `care`. Punctuation is literal, so terms cannot act as wildcards or regular expressions. Empty keywords impose no restriction; disabling the chip also skips this check. Keywords select eligible creators and do not change their emotional alignment scores.

Filtering reads metadata already stored by channel synchronisation; it does not fetch videos or call AI providers. A successful channel sync invalidates cached candidates because changed metadata or follower counts can affect eligibility. The next filter or matching flow must refresh the candidates as usual.

**`FOLLOWER_RANGE`**: the creator must have at least one social media account, on one of the campaign's required platforms, whose follower count falls within that specific platform's minimum and maximum follower thresholds. Campaigns can set different follower ranges per platform (for example, a lower threshold for TikTok than for Instagram), and this check respects that: a creator's TikTok follower count is only ever compared against the campaign's TikTok range, never against its Instagram range.

Separate from both of these, **platform presence is always applied and is not a toggleable dimension.** Every filter call, regardless of which values are in `activeDimensions`, first requires that the creator has an account on at least one of the campaign's required platforms. This cannot be turned off because it is not really a filter preference so much as a definition of eligibility: a creator who is not present on any platform the campaign cares about is not a candidate for that campaign in any meaningful sense, independent of how lenient the other criteria are.

Verification badge was considered as a third toggleable dimension during design but has been deliberately left out of the current filtering pipeline. The underlying data (whether a creator's social media account is verified) is not yet being collected from creators or their social accounts, so there is nothing meaningful to filter on yet. Do not build UI for a verification toggle against this API; it does not exist server-side and sending it will have no effect (unrecognised values in `activeDimensions` are simply ignored).

## 5. Recommended UI patterns

Represent each entry in `FilterDimension` as a toggle chip, all defaulted to the "on" position when the user first opens the discovery screen for a campaign, since that matches the backend's own default when `activeDimensions` is omitted. Alongside the chips, include a short, read-only note explaining that platform presence is always checked and cannot be toggled off; this avoids the user hunting for a chip that will never appear.

After every filter call, surface `matchCount` prominently near the top of the results area; it is the single number the user is scanning for on every iteration of the filter-relax-refilter loop. When `matchCount` is zero, prompt the user to relax one of the active dimensions rather than leaving them looking at an empty list with no next step. When `matchCount` is zero and the response's `activeDimensions` array is also empty, switch to the structural-mismatch message described in Section 2 and point the user towards editing the campaign's platform requirements instead of toggling chips further.

Disable the "Run Matching" button whenever the current state does not reflect a successful filter call with `matchCount > 0`. Re-enable it only after a filter response comes back with at least one candidate, and disable it again immediately if the user changes any chip (since that invalidates the currently-displayed result until they re-filter). This keeps the button's enabled state always in sync with what would actually happen if it were pressed.

If the match endpoint returns 409, show a message along the lines of "your candidate selection has expired, please filter again" and route the user back to the filter step rather than showing a generic error. Since both 409 causes described in Section 3 share the same status code, this same message is appropriate for either.

## 6. Example integration

The existing frontend uses `axios` for all API calls (see `react/com/vibematch/src/controllers/campaignController.js`), so this example follows the same pattern. These functions would live alongside `submitCampaign`, `fetchCampaigns`, and the existing `runMatchingForCampaign` in that file.

```js
import axios from "axios";

const API_BASE = "http://localhost:8080/api/v1";

// POST /api/v1/campaigns/{id}/filter-creators
export async function filterCreatorsForCampaign(campaignId, activeDimensions) {
    const response = await axios.post(
        `${API_BASE}/campaigns/${campaignId}/filter-creators`,
        { activeDimensions } // pass null/undefined here for "all dimensions"
    );
    return response.data; // { candidateIds, matchCount, activeDimensions }
}
```

Calling the filter endpoint with every dimension active, then reading the result:

```js
const ALL_DIMENSIONS = ["CONTENT_CATEGORY", "FOLLOWER_RANGE"];

filterCreatorsForCampaign(campaign.id, ALL_DIMENSIONS)
    .then((result) => {
        setCandidateCount(result.matchCount);
        setCandidatePreview(result.candidateIds);
        setCanRunMatching(result.matchCount > 0);

        if (result.matchCount === 0) {
            setMessage("No creators match every active filter. Try relaxing one.");
        }
    })
    .catch(() => {
        setMessage("Could not filter creators for this campaign.");
    });
```

Re-filtering after the user turns off the follower-range chip, and detecting the structural-mismatch case:

```js
filterCreatorsForCampaign(campaign.id, ["CONTENT_CATEGORY"])
    .then((result) => {
        setCandidateCount(result.matchCount);
        setCanRunMatching(result.matchCount > 0);

        if (result.matchCount === 0 && result.activeDimensions.length === 0) {
            setMessage(
                "No creators are present on any platform this campaign requires. " +
                "Relax the campaign's platform requirements to continue."
            );
        } else if (result.matchCount === 0) {
            setMessage("Still no matches. Try relaxing another filter.");
        }
    });
```

Running matching once the user is satisfied with the candidate count, and handling an expired or missing cache:

```js
export async function runMatchingForCampaign(campaignId) {
    const response = await axios.post(`${API_BASE}/campaigns/${campaignId}/match`);
    return response.data; // array of qualified creator objects
}

runMatchingForCampaign(campaign.id)
    .then((qualifiedCreators) => {
        setResults(qualifiedCreators);
    })
    .catch((error) => {
        if (error.response?.status === 409) {
            setMessage("Your candidate selection has expired. Please filter again.");
            setCanRunMatching(false);
        } else {
            setMessage("Could not run matching for this campaign.");
        }
    });
```

If your UI allows rapid chip toggling with a filter call fired on every change, guard against out-of-order responses the same way `CreatorShortlistPage.jsx` already guards its matching call: track whether the effect that fired the request is still the latest one before applying its response to state, so a slow response to an earlier filter call cannot overwrite the result of a later one.

## 7. Not part of this feature

Filter results are not persisted anywhere in the database. They live only in a short-lived, in-memory cache keyed by campaign ID, capped at 500 campaigns and expiring one hour after being written, whichever comes first. Once expired or evicted, the only way to get a candidate list again is to call the filter endpoint again; there is no way to retrieve a past filter result through any other API call, and no history is kept.

Editing a campaign's requirements after filtering does not automatically invalidate or refresh the cached candidate list. If a user filters, then goes and changes the campaign's follower range or content categories, the stale candidate list from before the edit remains cached and would be used if matching were run without re-filtering first. The frontend should prompt a re-filter after any campaign edit that could plausibly change eligibility, since the backend will not do this for you.

Filtering never triggers matching automatically, and matching never triggers filtering automatically. They are two distinct user actions connected only by the cache; the UI must always provide an explicit way for the user to trigger each step.

Filtering does not consider engagement rate, verification status, languages, or audience demographic data (age, location, interests) at all, even though some of that data exists elsewhere on the creator model. These are deliberate scope choices for the current version of this feature, not gaps to route around client-side; do not attempt to replicate any of this filtering logic in the frontend using data from other endpoints.
