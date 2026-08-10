# Creator Analysis Code Walkthrough

This walkthrough follows the current web flow from choosing **New Creator** on the
Creator Analysis page through the point where that creator's emotional profile is
stored and returned to the UI.

The scope is specifically the YouTube Shorts + Gemini path. The Hume and FastAPI
services are not called by this workflow.

## The shortest useful mental model

The workflow is synchronous and uses two HTTP requests:

1. **Discover and persist**: find the YouTube channel, inspect recent uploads,
   create or reuse the creator/account, and store likely Shorts as candidates.
2. **Analyse and aggregate**: send those candidate URLs to Gemini one at a time,
   store each result, and fold the result into the creator's profile.

There is no event bus, worker, scheduler, or background queue between these steps.
The React page explicitly starts the second request after the first one returns.

```mermaid
sequenceDiagram
    actor Analyst
    participant UI as AnalyseCreatorPage
    participant API as Spring API
    participant YT as YouTube Data API
    participant Gemini
    participant DB as PostgreSQL

    Analyst->>UI: Submit New Creator, handle, and scan depth
    UI->>API: POST /youtube/channels/sync
    API->>YT: Resolve channel and load recent upload metadata
    YT-->>API: Channel, playlist items, and videos
    API->>API: Classify likely Shorts and sort oldest to newest
    API->>DB: Create/reuse Creator + YouTube account
    API->>DB: Insert new PENDING candidates; refresh existing state unchanged
    DB-->>UI: creatorId + ordered shortCandidates

    alt No likely Shorts
        UI-->>Analyst: Stop with NO_SHORT
    else One or more candidates
        UI->>API: POST /youtube/short-candidates/analyse-batch
        loop Each candidate, oldest to newest
            API->>DB: Claim PENDING/FAILED -> ANALYSING
            API->>Gemini: Prompt + public YouTube watch URL
            Gemini-->>API: 8 scores + confidence + evidence + warnings
            API->>DB: Store candidate result
            API->>DB: Create/blend creator emotional profile
            API->>DB: Mark candidate ANALYSED
        end
        API->>DB: Rebuild all-YouTube history in chronological order when safe
        DB-->>UI: Latest result + final creator profile + content count
        UI-->>Analyst: Display COMPLETE state
    end
```

## End-to-end walkthrough

### 1. The UI chooses the new-creator branch

The route `/analysecreator` renders
[`AnalyseCreatorPage`](react/com/vibematch/src/pages/AnalyseCreatorPage.jsx#L23).
The **New Creator** button changes `mode` to `"new"` in
[`AnalyseCreatorPage.jsx`](react/com/vibematch/src/pages/AnalyseCreatorPage.jsx#L210).

Submitting the form enters `startAnalysis()` at
[`AnalyseCreatorPage.jsx:98`](react/com/vibematch/src/pages/AnalyseCreatorPage.jsx#L98).
The page validates:

- an existing creator was selected when using existing mode;
- a YouTube handle or `youtube.com/@...` URL is present; and
- the upload scan depth is an integer from 1 through 100.

For new mode, the request deliberately sends `creatorId: null` and includes the
optional display name:

```js
{
  handle: youtubeHandle,
  creatorId: null,
  displayName,
  maxVideos: searchDepth
}
```

This request is built at
[`AnalyseCreatorPage.jsx:121`](react/com/vibematch/src/pages/AnalyseCreatorPage.jsx#L121)
and sent by
[`youtubeController.js:23`](react/com/vibematch/src/controllers/youtubeController.js#L23)
to:

```http
POST /api/v1/youtube/channels/sync
```

The backend request contract is
[`YoutubeChannelSyncRequest`](src/main/java/com/vibematch/dto/youtube/YoutubeChannelSyncRequest.java#L26).
The nullable `creatorId` is the backend's new-versus-existing creator switch.

### 2. The backend discovers the channel and recent uploads

[`YoutubeController.syncChannel()`](src/main/java/com/vibematch/controller/YoutubeController.java#L72)
delegates directly to
[`YoutubeChannelSyncService.sync()`](src/main/java/com/vibematch/service/youtube/YoutubeChannelSyncService.java#L83).

That service:

1. normalizes `@handle` or `youtube.com/@handle` into a lowercase handle;
2. resolves the requested scan depth;
3. asks `YoutubeDataApiClient` to scan the channel;
4. classifies each returned video as a likely Short or rejects it;
5. sorts the qualifying videos from oldest to newest; and
6. hands the scan to the transactional persistence service.

The external YouTube calls are coordinated by
[`YoutubeDataApiClient.scanChannel()`](src/main/java/com/vibematch/service/youtube/YoutubeDataApiClient.java#L63):

- `/channels` resolves the handle and supplies channel metadata and the uploads
  playlist ([lines 72-103](src/main/java/com/vibematch/service/youtube/YoutubeDataApiClient.java#L72));
- `/playlistItems` pages through up to `maxVideos` recent upload IDs
  ([lines 105-146](src/main/java/com/vibematch/service/youtube/YoutubeDataApiClient.java#L105)); and
- `/videos` loads snippet, duration, statistics, visibility, and live status
  ([lines 148-197](src/main/java/com/vibematch/service/youtube/YoutubeDataApiClient.java#L148)).

No video file is downloaded or stored. Discovery works from metadata, and later
analysis works from the public watch URL.

### 3. The Short classifier creates a candidate set

[`YoutubeShortClassifier.classify()`](src/main/java/com/vibematch/service/youtube/YoutubeShortClassifier.java#L41)
first rejects any video that is:

- not public;
- live or upcoming;
- shorter than one second; or
- longer than 180 seconds.

An eligible video then receives a confidence level:

| Confidence | Rule |
|---|---|
| `HIGH` | At most 180 seconds and has an explicit `#short`/`#shorts` marker in title, description, or tags. |
| `MEDIUM` | At most 180 seconds and published on or after 15 October 2024. |
| `LOW` | A legacy video of at most 60 seconds without an explicit marker. |

This is a heuristic; the code does not receive an authoritative `isShort` flag
from YouTube. All three confidence levels returned by the current scan are passed
to the analysis batch.

### 4. The creator and YouTube account are created or reused

Persistence starts in
[`YoutubeChannelSyncPersistenceService.persist()`](src/main/java/com/vibematch/service/youtube/YoutubeChannelSyncPersistenceService.java#L76).

`resolveAccount()` first searches for an existing account by immutable YouTube
channel ID, then by handle
([lines 186-203](src/main/java/com/vibematch/service/youtube/YoutubeChannelSyncPersistenceService.java#L186)).
This identity check happens even when the UI says **New Creator**:

- if the YouTube account already exists, its existing creator is reused;
- if the request names a different existing creator for an already-owned channel,
  the request fails with a conflict; and
- only an unknown channel with `creatorId == null` creates a new creator.

For the actual new-creator branch, the service builds a `Creator` whose name is
the supplied display name or `@normalizedHandle`. At this point:

```text
creator.emotionalProfile      = null
creator.analysedContentCount  = 0
```

The creation code is at
[`YoutubeChannelSyncPersistenceService.java:210`](src/main/java/com/vibematch/service/youtube/YoutubeChannelSyncPersistenceService.java#L210).
It creates a `YoutubeAccount`, links both sides through
[`Creator.addSocialMediaAccount()`](src/main/java/com/vibematch/model/Creator.java#L320),
and saves the creator. `Creator.socialMediaAccounts` uses `CascadeType.ALL`, so
the linked account is saved with it
([`Creator.java:222`](src/main/java/com/vibematch/model/Creator.java#L222)).

The service then refreshes account/channel metrics, calculates engagement from
non-LOW candidates with usable view/like data, and copies the YouTube channel
thumbnail URL onto the creator
([`YoutubeChannelSyncPersistenceService.java:89`](src/main/java/com/vibematch/service/youtube/YoutubeChannelSyncPersistenceService.java#L89)).

An invalid or missing YouTube channel fails during the earlier API scan, before
this persistence transaction creates a creator.

### 5. Likely Shorts are persisted as analysis candidates

The service loads existing rows by globally unique YouTube video ID, then inserts
or refreshes each qualifying candidate
([`YoutubeChannelSyncPersistenceService.java:110`](src/main/java/com/vibematch/service/youtube/YoutubeChannelSyncPersistenceService.java#L110)).

Each candidate stores:

- its YouTube account and video ID;
- title, description, tags, thumbnail, and publication time;
- duration and engagement counts;
- a canonical HTTPS watch URL;
- classification confidence and reason; and
- the fetch timestamp.

A new [`YoutubeShortCandidate`](src/main/java/com/vibematch/model/YoutubeShortCandidate.java#L58)
defaults to `PENDING`
([lines 133-138](src/main/java/com/vibematch/model/YoutubeShortCandidate.java#L133)).
The database's unique video-ID index makes channel resync idempotent
([`V9__create_youtube_short_candidates.sql:41`](src/main/resources/db/migration/V9__create_youtube_short_candidates.sql#L41)).
Refreshing an existing row does not reset its analysis state or discard an
already-completed result.

The sync response contains all qualifying candidates found in this completed scan
in chronological order, plus the newest candidate for older callers
([`YoutubeChannelSyncResponse`](src/main/java/com/vibematch/dto/youtube/YoutubeChannelSyncResponse.java#L30)).

### 6. The UI explicitly starts the second request

Back in `startAnalysis()`, the page reads `shortCandidates` from the sync response
([`AnalyseCreatorPage.jsx:131`](react/com/vibematch/src/pages/AnalyseCreatorPage.jsx#L131)).

- An empty list changes the UI to `NO_SHORT`. The creator and account still exist,
  but the emotional profile remains null.
- A non-empty list changes the UI to `ANALYSING` and submits every returned
  candidate ID to the batch endpoint.

[`analyseYoutubeCandidates()`](react/com/vibematch/src/controllers/youtubeController.js#L44)
sends:

```http
POST /api/v1/youtube/short-candidates/analyse-batch
Content-Type: application/json

{"candidateIds":["...", "..."]}
```

The endpoint is exposed at
[`YoutubeController.java:132`](src/main/java/com/vibematch/controller/YoutubeController.java#L132).
Calling only `/channels/sync` from another client will not start Gemini analysis;
that client must make this second request itself.

### 7. The batch protects creator-level ordering

[`YoutubeCandidateBatchAnalysisService.analyse()`](src/main/java/com/vibematch/service/youtube/YoutubeCandidateBatchAnalysisService.java#L80):

1. rejects an empty request and caps it at 100 IDs;
2. removes duplicate IDs;
3. loads every candidate and verifies that all belong to one YouTube account;
4. resolves the owning creator;
5. takes a creator-scoped lock; and
6. sorts candidates by publication time and analyses them sequentially.

The oldest-to-newest loop is at
[`YoutubeCandidateBatchAnalysisService.java:116`](src/main/java/com/vibematch/service/youtube/YoutubeCandidateBatchAnalysisService.java#L116).
It is deliberately sequential because the aggregation algorithm gives later
arrivals more influence.

The lock registry uses 64 fair, in-process `ReentrantLock` stripes
([`YoutubeCreatorAnalysisLockRegistry`](src/main/java/com/vibematch/service/youtube/YoutubeCreatorAnalysisLockRegistry.java#L23)).
It serializes work inside one application process; it is not a durable or
distributed job lock.

### 8. Each candidate is claimed idempotently

[`YoutubeCandidateAnalysisService`](src/main/java/com/vibematch/service/youtube/YoutubeCandidateAnalysisService.java#L70)
resolves the creator, enters the same reentrant creator lock, and asks
`YoutubeAnalysisPersistenceService.claim()` to claim the candidate.

The candidate state machine is:

```mermaid
stateDiagram-v2
    [*] --> PENDING
    PENDING --> ANALYSING: claim
    FAILED --> ANALYSING: retry
    ANALYSING --> ANALYSED: Gemini + profile transaction succeeds
    ANALYSING --> FAILED: analysis or completion fails
    ANALYSED --> ANALYSED: return stored result
```

The claim is a conditional database update that accepts only `PENDING` or
`FAILED`, sets `ANALYSING`, records `analysisStartedAt`, and clears the previous
failure
([`YoutubeShortCandidateRepository.java:186`](src/main/java/com/vibematch/repository/YoutubeShortCandidateRepository.java#L186)).

Important consequences:

- `ANALYSED` is idempotent: the stored result is returned without a Gemini call
  or second profile increment.
- `ANALYSING` returns a conflict rather than running duplicate work.
- `FAILED` can be retried without repeating the YouTube discovery request.

### 9. Gemini analyses the public watch URL

After a successful claim,
[`YoutubeCandidateAnalysisService.java:89`](src/main/java/com/vibematch/service/youtube/YoutubeCandidateAnalysisService.java#L89)
calls `GeminiYoutubeVideoAnalysisService.analyse(candidateId, watchUrl)`.

The service accepts only an HTTPS URL on an allowed YouTube host. Its Gemini
request contains two parts:

1. a fixed prompt; and
2. `file_data.file_uri` containing the public watch URL.

The request construction is at
[`GeminiYoutubeVideoAnalysisService.java:108`](src/main/java/com/vibematch/service/GeminiYoutubeVideoAnalysisService.java#L108).
The prompt asks Gemini to inspect the complete video's visible content and audible
delivery, score communicated audience-facing tone rather than diagnose the
creator, and return schema-constrained JSON
([lines 189-209](src/main/java/com/vibematch/service/GeminiYoutubeVideoAnalysisService.java#L189)).

Gemini returns:

- eight Plutchik scores: joy, trust, fear, surprise, sadness, disgust, anger,
  and anticipation;
- one declared dominant emotion;
- overall confidence;
- evidence strings; and
- warning strings.

The eight returned values are **independent 0-to-1 intensities** and are not
required to add up to one. Each is clamped to `[0, 1]` before use
([`PlutchikScores.clamp()`](src/main/java/com/vibematch/dto/gemini/PlutchikScores.java#L40)).

### 10. Candidate fields are populated before aggregation

On success,
[`YoutubeAnalysisPersistenceService.complete()`](src/main/java/com/vibematch/service/youtube/YoutubeAnalysisPersistenceService.java#L158)
starts the completion transaction, obtains a pessimistic lock on the creator row,
reloads the detailed candidate, and requires its state to be `ANALYSING`.

It copies the clamped per-video scores, Gemini model, prompt version, confidence,
evidence, and warnings onto the candidate
([`YoutubeAnalysisPersistenceService.java:174`](src/main/java/com/vibematch/service/youtube/YoutubeAnalysisPersistenceService.java#L174)).

These values and the profile update are committed together later in this same
transaction; there is no intermediate committed candidate result.

These candidate scores retain Gemini's independent-intensity meaning. They can
sum to less than or greater than one. The creator profile preserves that same
per-emotion scale while combining content history in the next step.

### 11. The Gemini result becomes one profile input

The completion service calls
[`EmotionalProfileHandler.handleGeminiYoutubeVideoAnalysis()`](src/main/java/com/vibematch/service/EmotionalProfileHandler.java#L164).

[`GeminiEmotionAnalysisMapper`](src/main/java/com/vibematch/service/mapper/GeminiEmotionAnalysisMapper.java#L71)
converts the result to one `ContentEmotionOutput` with:

```text
contentId                = candidate UUID
signalType               = VISUAL_ANALYSIS
postedAt                 = YouTube publication timestamp
emotionScores            = the eight clamped Gemini scores
contentImportanceWeight  = 1.0
```

Despite the `VISUAL_ANALYSIS` label, this one Gemini result can reflect both the
visible and audible evidence requested by the prompt. The current path does not
produce separate audio, transcript, or caption signals.

[`ContentEmotionOutput`](src/main/java/com/vibematch/dto/ContentEmotionOutput.java#L16)
validates the input, fills missing axes with zero, and clamps every emotion
independently to `0.0..1.0`. It does not divide an emotion by the combined score
of the others, so strong co-occurring signals such as Joy and Trust remain strong.

Confidence, Gemini's declared dominant emotion, evidence, and warnings are not
inputs to the profile formula. Confidence, evidence, and warnings are retained on
the candidate. The model-declared `dominantEmotion` is currently discarded after
the Gemini response is mapped; dominance can instead be derived from the largest
stored profile weight.

### 12. The first successful Short forms the first profile

[`CreatorEmotionalProfileUpdater.updateCreatorEmotionalProfile()`](src/main/java/com/vibematch/service/CreatorEmotionalProfileUpdater.java#L74)
asks
[`CreatorEmotionalProfileBuilder`](src/main/java/com/vibematch/service/CreatorEmotionalProfileBuilder.java#L57)
to build a profile for the new content item.

The builder:

1. clamps every axis of each supplied signal independently;
2. weights it by `signalType.baseWeight * contentImportanceWeight`;
3. combines the weighted axes; and
4. divides each axis by the total effective signal weight to produce a weighted
   mean without cross-emotion normalization.

That calculation is implemented at
[`CreatorEmotionalProfileBuilder.java:80`](src/main/java/com/vibematch/service/CreatorEmotionalProfileBuilder.java#L80).
All four signal types currently have base weight `0.25`
([`ContentSignalType`](src/main/java/com/vibematch/model/enums/ContentSignalType.java#L6)).
Because the YouTube path supplies exactly one visual signal with importance 1.0,
the `0.25` factor cancels during the weighted mean and does not shrink the
profile.

For a creator with no prior profile, the builder creates:

- emotional model `VIBEMATCH_PLUTCHIK_V1`;
- the independent-intensity eight-axis `EmotionVector`;
- an `EmotionalArc`;
- `createdAt`; and
- `updatedAt`.

The updater assigns that graph to `creator.emotionalProfile`, changes
`analysedContentCount` from `0` to `1`, and updates the creator timestamp
([`CreatorEmotionalProfileUpdater.java:80`](src/main/java/com/vibematch/service/CreatorEmotionalProfileUpdater.java#L80)).

This is the first point at which a new creator has an emotional profile.

### 13. Later Shorts are blended with linear recency weighting

For `n > 0` already-analysed items, let:

- `P_n` be the creator's current intensity profile; and
- `C_(n+1)` be the next content-intensity vector.

The updater calculates:

```text
P_(n+1) = [n / (n + 2)] * P_n + [2 / (n + 2)] * C_(n+1)
```

The implementation is at
[`CreatorEmotionalProfileUpdater.java:174`](src/main/java/com/vibematch/service/CreatorEmotionalProfileUpdater.java#L174)
and
[`CreatorEmotionalProfileUpdater.java:261`](src/main/java/com/vibematch/service/CreatorEmotionalProfileUpdater.java#L261).

When items are applied chronologically, repeated use of that recurrence gives
linear rank weights:

```text
oldest : ... : newest = 1 : ... : N
```

Equivalently:

```text
P_N = (1*C_1 + 2*C_2 + ... + N*C_N) / (1 + 2 + ... + N)
```

For three Shorts whose intensity vectors are entirely joy, trust, and anger,
respectively, the final profile is:

```text
joy   = 1/6
trust = 2/6
anger = 3/6
```

The existing `EmotionalProfile` entity is updated in place, its vector and shift
are refreshed, and `analysedContentCount` increments once per newly completed
candidate.

### 14. The batch rebuilds safe YouTube-only history

After processing the requested candidates, the batch service can rebuild the
profile from all stored `ANALYSED` YouTube candidates, not only the current batch
([`YoutubeCandidateBatchAnalysisService.java:97`](src/main/java/com/vibematch/service/youtube/YoutubeCandidateBatchAnalysisService.java#L97)).

The rebuild is allowed when:

```text
creator.analysedContentCount == number of stored ANALYSED YouTube candidates
```

That equality means the system can reproduce the complete profile from YouTube
history alone. [`YoutubeCreatorProfileRebuildService`](src/main/java/com/vibematch/service/youtube/YoutubeCreatorProfileRebuildService.java#L66)
loads every analysed candidate oldest to newest, converts the stored scores back
to content outputs, and applies the same recurrence from a clean start.

This final pass:

- corrects legacy profiles that were previously updated newest first;
- safely incorporates newly discovered content older than an already-analysed
  Short; and
- makes the final result independent of the request's input ID order.

If the profile count shows that non-YouTube history is also present, the code
cannot reconstruct that missing source history. It therefore rejects an attempt
to insert an older YouTube item behind newer analysed content instead of silently
changing the intended recency order
([`YoutubeAnalysisPersistenceService.java:208`](src/main/java/com/vibematch/service/youtube/YoutubeAnalysisPersistenceService.java#L208)).

### 15. The completion transaction persists the formed profile

Back in `YoutubeAnalysisPersistenceService.complete()`:

1. the handler has assigned or updated the creator profile;
2. the candidate changes to `ANALYSED`;
3. `analysedAt` is recorded;
4. the creator is saved; and
5. the candidate is saved.

These operations are in one transaction
([`YoutubeAnalysisPersistenceService.java:158`](src/main/java/com/vibematch/service/youtube/YoutubeAnalysisPersistenceService.java#L158)).
If completion fails before commit, that candidate's result is not partially folded
into a committed creator profile.

`Creator.emotionalProfile` uses `CascadeType.ALL`
([`Creator.java:250`](src/main/java/com/vibematch/model/Creator.java#L250)), and the
profile cascades to its emotion vector and arc
([`EmotionalProfile.java:71`](src/main/java/com/vibematch/model/EmotionalProfile.java#L71)).
Saving the creator therefore persists the complete profile object graph.

The response is
[`YoutubeAnalysisResponse`](src/main/java/com/vibematch/dto/youtube/YoutubeAnalysisResponse.java#L30),
which contains:

- candidate state and analysis metadata;
- the latest Short's eight Gemini scores;
- confidence, evidence, and warnings;
- creator ID;
- updated analysed-content count; and
- the creator's stored eight-axis emotional profile.

For a multi-candidate request, the batch reloads the responses after the final
YouTube-only rebuild and returns the newest item as `latestAnalysis`
([`YoutubeCandidateBatchAnalysisService.java:143`](src/main/java/com/vibematch/service/youtube/YoutubeCandidateBatchAnalysisService.java#L143)).

### 16. The UI displays, but does not form, the profile

The page stores `batchResult.latestAnalysis`, changes its local status to
`COMPLETE`, and renders the returned result
([`AnalyseCreatorPage.jsx:148`](react/com/vibematch/src/pages/AnalyseCreatorPage.jsx#L148)).

The backend profile remains an eight-axis Plutchik vector. For display only,
[`plutchikToVibeScores()`](react/com/vibematch/src/components/screen%20elements/emotionHeatmapConfig.js#L57)
projects that vector onto the UI's twelve audience-facing vibe labels. This
frontend projection performs no persistence and is not part of profile formation.

## Exactly when is the emotional profile "formed"?

There are two useful boundaries:

1. **First profile exists**: during the first successful candidate's
   `YoutubeAnalysisPersistenceService.complete()` transaction, when the builder's
   new `EmotionalProfile` is assigned to the creator and committed.
2. **Current discovery batch is final**: after all candidates have been processed
   oldest to newest, the safe YouTube-only rebuild has finished, and the batch
   response returns. This is the version shown by the UI's `COMPLETE` state.

The creator itself exists earlier, immediately after channel sync. A creator can
therefore validly exist with a null emotional profile and a content count of zero.

## Failure and retry behavior

| Situation | Result |
|---|---|
| Channel is invalid or not found | Discovery fails before a new creator is persisted. |
| Channel is already known | Its existing creator/account is reused; no duplicate channel owner is created. |
| No likely Short is found | Creator/account metadata is saved, UI stops at `NO_SHORT`, and profile remains null. |
| Candidate is already `ANALYSED` | Stored result is returned; Gemini and the profile increment are skipped. |
| Candidate is `ANALYSING` | Request fails with a conflict. |
| Gemini or completion fails | Candidate becomes `FAILED`, truncated failure details are stored, and that failed item is not folded into the profile. |
| A later item in a batch fails | The batch stops before newer items. Completed earlier items remain committed; a safe YouTube-only prefix rebuild is attempted. |
| User retries from the page | Only the batch analysis request repeats; YouTube discovery/quota use is not repeated. `FAILED` items retry and `ANALYSED` items return idempotently. |
| Gemini supplies no score object | The service substitutes eight zeros. Current code can still create an all-zero profile, mark the item `ANALYSED`, and increment the count. |

Retries are request-driven; there is no automatic retry/backoff. There is also no
current timeout or recovery transition for a candidate left in `ANALYSING` after
an interrupted process.

The failure transition is implemented at
[`YoutubeCandidateAnalysisService.java:89`](src/main/java/com/vibematch/service/youtube/YoutubeCandidateAnalysisService.java#L89)
and
[`YoutubeAnalysisPersistenceService.markFailed()`](src/main/java/com/vibematch/service/youtube/YoutubeAnalysisPersistenceService.java#L238).

## Emotional arc caveat in the current YouTube path

The builder supports multiple content groups and can classify an arc as `STABLE`,
`RISING`, `FALLING`, `SPIKING`, or `MIXED`
([`CreatorEmotionalProfileBuilder.java:116`](src/main/java/com/vibematch/service/CreatorEmotionalProfileBuilder.java#L116)).

However, the current YouTube handler passes exactly one content output to the
builder per update. That creates one arc segment, which is always `STABLE`. When
an existing profile is updated, its prior arc is replaced by this latest-content
arc. The full-history rebuild likewise keeps the latest content profile's shift.

Therefore:

```text
aggregate emotion vector = spans all analysed content
stored emotional arc      = currently represents only the latest content update
```

That distinction is important when reading creator heatmap or arc code: the
aggregate vector is historical, but the current YouTube call graph does not build
a multi-Short arc.

## Core file map

| Responsibility | Primary code |
|---|---|
| UI orchestration | [`AnalyseCreatorPage.jsx`](react/com/vibematch/src/pages/AnalyseCreatorPage.jsx#L98) |
| Frontend API calls | [`youtubeController.js`](react/com/vibematch/src/controllers/youtubeController.js#L23) |
| HTTP endpoints | [`YoutubeController.java`](src/main/java/com/vibematch/controller/YoutubeController.java#L72) |
| Channel scan orchestration | [`YoutubeChannelSyncService.java`](src/main/java/com/vibematch/service/youtube/YoutubeChannelSyncService.java#L83) |
| YouTube Data API calls | [`YoutubeDataApiClient.java`](src/main/java/com/vibematch/service/youtube/YoutubeDataApiClient.java#L63) |
| Likely-Short rules | [`YoutubeShortClassifier.java`](src/main/java/com/vibematch/service/youtube/YoutubeShortClassifier.java#L41) |
| Creator/account/candidate persistence | [`YoutubeChannelSyncPersistenceService.java`](src/main/java/com/vibematch/service/youtube/YoutubeChannelSyncPersistenceService.java#L76) |
| Batch chronology | [`YoutubeCandidateBatchAnalysisService.java`](src/main/java/com/vibematch/service/youtube/YoutubeCandidateBatchAnalysisService.java#L80) |
| Per-candidate orchestration | [`YoutubeCandidateAnalysisService.java`](src/main/java/com/vibematch/service/youtube/YoutubeCandidateAnalysisService.java#L70) |
| State and result persistence | [`YoutubeAnalysisPersistenceService.java`](src/main/java/com/vibematch/service/youtube/YoutubeAnalysisPersistenceService.java#L103) |
| Gemini request/prompt | [`GeminiYoutubeVideoAnalysisService.java`](src/main/java/com/vibematch/service/GeminiYoutubeVideoAnalysisService.java#L108) |
| Gemini-to-profile mapping | [`GeminiEmotionAnalysisMapper.java`](src/main/java/com/vibematch/service/mapper/GeminiEmotionAnalysisMapper.java#L71) |
| Profile facade | [`EmotionalProfileHandler.java`](src/main/java/com/vibematch/service/EmotionalProfileHandler.java#L164) |
| Per-content profile building | [`CreatorEmotionalProfileBuilder.java`](src/main/java/com/vibematch/service/CreatorEmotionalProfileBuilder.java#L57) |
| Cross-content recency blend | [`CreatorEmotionalProfileUpdater.java`](src/main/java/com/vibematch/service/CreatorEmotionalProfileUpdater.java#L74) |
| Full YouTube-history rebuild | [`YoutubeCreatorProfileRebuildService.java`](src/main/java/com/vibematch/service/youtube/YoutubeCreatorProfileRebuildService.java#L66) |

## Tests that encode the important behavior

- [`YoutubeChannelSyncServiceTest`](src/test/java/com/vibematch/service/youtube/YoutubeChannelSyncServiceTest.java)
  covers handle normalization, scanning, classification handoff, and chronological
  candidates.
- [`YoutubeChannelSyncPersistenceServiceTest`](src/test/java/com/vibematch/service/youtube/YoutubeChannelSyncPersistenceServiceTest.java)
  covers creator/account identity, creation, metadata, and candidate persistence.
- [`YoutubeCandidateAnalysisServiceTest`](src/test/java/com/vibematch/service/youtube/YoutubeCandidateAnalysisServiceTest.java#L22)
  covers idempotent analysed results and the failure transition.
- [`YoutubeCandidateBatchAnalysisServiceTest`](src/test/java/com/vibematch/service/youtube/YoutubeCandidateBatchAnalysisServiceTest.java#L30)
  covers sequential oldest-to-newest execution, stop-on-failure, and profile rebuild.
- [`YoutubeAnalysisPersistenceServiceTest`](src/test/java/com/vibematch/service/youtube/YoutubeAnalysisPersistenceServiceTest.java#L31)
  covers creator locking and unsafe mixed-history chronological insertion.
- [`CreatorEmotionalProfileBuilderTest`](src/test/java/com/vibematch/service/CreatorEmotionalProfileBuilderTest.java#L28)
  covers eight-axis intensity preservation, signal weighting, and profile/arc creation.
- [`CreatorEmotionalProfileUpdaterTest`](src/test/java/com/vibematch/service/CreatorEmotionalProfileUpdaterTest.java#L28)
  covers initial creation, count increments, linear recency weights, and rebuilds.
