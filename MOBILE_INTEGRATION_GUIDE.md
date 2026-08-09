# Mobile Client Integration Guide: Planning for Android

This is a planning document for a future Android developer who will build a mobile client for the Vibe Match platform. It describes what already works, what needs to change before a mobile app can ship, and a suggested order of work. It is not an implementation guide: no Android code exists in this repository yet, and this document does not assume any.

## Section 1: Current Backend State

The backend is a Spring Boot application hosted on Azure App Service at:

```
https://vibematch-dagzcwhehwbpdkh8.austriaeast-01.azurewebsites.net
```

All endpoints are accessible over HTTPS. The API is RESTful with JSON request and response bodies. There is currently no authentication: every endpoint under `/api/v1/**` is open (see `SecurityConfig.java`, which permits all requests under that path). The API was designed for a React web frontend, but nothing about it is web-specific. It is a plain JSON-over-HTTPS API and is fully accessible from any HTTP client, including Android's OkHttp/Retrofit.

## Section 2: What Works Today Without Any Backend Changes

Every endpoint currently exposed by the backend is callable from an Android app exactly as it is called from the React frontend today. There are thirteen endpoints across four controllers:

**Campaigns** (`CampaignController`, base path `/api/v1/campaigns`)

- `POST /api/v1/campaigns`, create a campaign
- `POST /api/v1/campaigns/suggest-vibe`, suggest vibe-slider weights from a brief
- `GET /api/v1/campaigns`, list every campaign
- `GET /api/v1/campaigns/{id}/creators`, list the creators currently qualifying for a campaign
- `POST /api/v1/campaigns/{id}/filter-creators`, filter creators against a campaign's requirements and cache the candidate list
- `POST /api/v1/campaigns/{id}/match`, run matching against the cached candidates and return the shortlist

**Creators** (`CreatorController`, base path `/api/v1/creators`)

- `GET /api/v1/creators`, paginated, searchable creator list
- `GET /api/v1/creators/{id}/emotion-heatmap`, a creator's emotion heatmap

**Stats** (`StatsController`, base path `/api/v1/stats`)

- `GET /api/v1/stats/dashboard`, headline numbers for the home page

**YouTube** (`YoutubeController`, base path `/api/v1/youtube`)

- `POST /api/v1/youtube/channels/sync`, sync a YouTube channel and classify Shorts candidates
- `GET /api/v1/youtube/accounts/{accountId}/short-candidates`, list Shorts candidates for an account
- `GET /api/v1/youtube/short-candidates/{candidateId}`, get a single Shorts candidate
- `POST /api/v1/youtube/short-candidates/{candidateId}/analyse`, run emotion analysis on a candidate
- `POST /api/v1/youtube/short-candidates/analyse-batch`, sequentially analyse current-scan candidates oldest-to-newest

Full request and response field details for each of these are in `FRONTEND_INTEGRATION_GUIDE.md` (Section 5 below points there rather than repeating them).

To call any of these from Android, the app needs:

- The `INTERNET` permission in `AndroidManifest.xml`.
- An HTTP client. Retrofit paired with OkHttp is the recommended combination: Retrofit maps the JSON responses above onto Kotlin data classes with minimal boilerplate, and OkHttp gives logging, timeouts, and interceptors for free.
- The base URL configured as a build config field (via `buildConfigField` in `build.gradle`), rather than hardcoded, so debug builds can point at a local backend and release builds point at the hosted Azure URL, without a code change between them.

### CORS does not apply here

CORS is a browser-only enforcement mechanism: it exists because a browser will run script served by one origin and, without CORS, that script could silently call APIs on another origin using the user's cookies or session. A browser therefore sends a preflight request and checks the response headers before letting the calling script read the result. Android's HTTP client does not do this. It is not a browser, it does not send CORS preflight requests, and it does not check `Access-Control-Allow-Origin` or any other CORS header. The current CORS configuration in `SecurityConfig.java` and the controllers' `@CrossOrigin` annotations are therefore irrelevant to the mobile client and need no change to support it.

## Section 3: What Needs to Change Before a Mobile App Ships

### Authentication

The API is currently open: anyone who knows the base URL can call any endpoint, including creating campaigns and reading creator data. This is acceptable while the only client is a React app the team controls, but an Android APK is different: once it is on a device, its network traffic can be inspected, and its base URL and request shapes can be extracted from the compiled app. Before an APK is distributed to anyone outside the team, every endpoint must require a valid token.

Firebase Authentication is the path of least resistance here. The Android SDK handles the sign-in flow (email, Google, or whatever providers are chosen) and issues short-lived ID tokens. On the backend, this becomes a single filter that verifies incoming Firebase ID tokens (Firebase publishes a Java Admin SDK for exactly this) and rejects unauthenticated requests, rather than a bespoke user and session system. Estimate: 1 to 2 days of backend work to add the filter and wire it into `SecurityConfig`, 1 day of Android work to add sign-in and attach the token to outgoing requests.

### API versioning discipline

The web frontend and backend deploy together, so a breaking API change is absorbed the moment both sides redeploy. A mobile app cannot be force-updated the same way: once an APK is in the wild, its expected API contract is frozen until the user updates the app themselves, which may be days, weeks, or never for some users. The backend must therefore never break `/api/v1/` in place. Any breaking change (a renamed field, a changed status code, a removed endpoint) needs to land as `/api/v2/` alongside the existing `/api/v1/`, with both versions served until old clients have aged out. The mobile app should send an `X-Client-Version` header on every request so the backend can see which app versions are actually still active before retiring an old API version.

### Content upload from mobile

There is currently no endpoint that accepts creator content uploads directly from a client. The Spring Boot backend has no upload or multipart-handling code anywhere in it: only four controllers exist (`CampaignController`, `CreatorController`, `StatsController`, `YoutubeController`), none of which touch file uploads. The only upload-shaped endpoint in the system today is `POST /api/v1/content/separate` on the separate `fastapi-service` microservice, which accepts a file and a creator id and extracts frames, audio, and a transcript. That service's own documentation describes an intended flow where Spring Boot receives a file from React and forwards it there, but that Spring Boot side has not been built yet, and nothing in the repository indicates the FastAPI service is deployed to Azure alongside the hosted backend. Content upload from mobile is therefore a feature to design, not an existing feature to change.

When this is built, whichever client drives it first, the recommended pattern is pre-signed URL upload rather than routing the raw file through the API server: the backend generates a time-limited upload URL (to Azure Blob Storage or similar), the client uploads the file directly to storage using that URL, and then the client notifies the backend to start processing once the upload completes. This decouples the upload from the API server's own request lifecycle, avoids holding a large synchronous request open over a mobile connection, and supports resuming after a dropped connection, none of which a direct multipart POST to the API server gives you for free. This is worth deciding before either the web or the mobile upload flow is built, since retrofitting it after a synchronous multipart endpoint already has callers is more disruptive than designing it in from the start.

### Pagination

List endpoints currently return all matching rows in one response, with two different levels of support: `GET /api/v1/creators` already accepts `page` and `size` query parameters and returns a paginated envelope (`content`, `page`, `size`, `totalElements`, `totalPages`). `GET /api/v1/campaigns` does not: it has no query parameters and always returns every campaign in the system. Returning everything is fine for a web dashboard with tens of items, but will cause real performance and memory problems on a mobile device once the campaign count reaches the hundreds or thousands. Before a mobile campaign list screen is built against it, `GET /api/v1/campaigns` needs the same `page`/`size` treatment `GET /api/v1/creators` already has.

### Push notifications

If the platform needs to notify a creator when they are shortlisted for a campaign, Firebase Cloud Messaging is the standard approach on Android. This is a new feature, not a modification of an existing one: nothing in the current backend sends notifications of any kind. It would need the backend to store a device token per creator (a new field, most likely on the creator or a linked device-registration record) and to send a notification through FCM at the point a vibe-match score is calculated and found to exceed the campaign's threshold, most likely from inside `CampaignService.runMatching` where scores are currently persisted.

### Offline resilience

Mobile apps lose connectivity regularly in a way a browser tab generally does not. The Android app should cache the last-fetched campaign list and creator shortlist locally, most likely in a Room database, so the app remains usable (in a read-only, possibly stale way) when the device has no signal. This is purely a client-side concern: the backend does not need to change to support it, since it is just about what the Android app does with responses it has already received.

## Section 4: Recommended First Sprint for Mobile

If the mobile developer has two weeks, this is the recommended order of work:

1. Set up the Android project with Retrofit pointing at the hosted backend.
2. Build a read-only campaign list screen (`GET /api/v1/campaigns`).
3. Build a creator shortlist screen (`GET /api/v1/campaigns/{id}/creators`).
4. Add Firebase Auth to both backend and Android.
5. Add the filter-then-match flow to the Android UI.

The first three steps deliberately avoid touching authentication or the filter-then-match workflow, so the very first thing built is something simple, read-only, and immediately demonstrable end to end against the real hosted backend. Authentication is added once that skeleton exists and works, rather than blocking it, and the filter-then-match flow (the most stateful, order-dependent part of the API, see the workflow section of `FRONTEND_INTEGRATION_GUIDE.md`) comes last, once the simpler screens have already proven the networking layer works.

## Section 5: API Endpoint Reference

For the full endpoint reference, including request and response field names, types, and error status codes, see `FRONTEND_INTEGRATION_GUIDE.md`, Section 3. The same endpoints serve both the web and mobile clients: there are no mobile-specific endpoints at this time, and none are anticipated purely because the client is mobile rather than web, aside from the authentication, pagination, and upload changes already described in Section 3 above, which affect both clients equally.
