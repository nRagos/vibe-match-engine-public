# vibe-match-engine
An advanced AI-driven engine designed to optimise partnerships by measuring qualitative emotional resonance and brand-partner alignment, ensuring authentic and high-performing relationships.

## What's in this repository

- **Spring Boot backend** (`src/`): campaigns, creator discovery, multimodal emotion analysis and matching. Hosted on Azure App Service (`vibematch`) and deployed by `.github/workflows/main_vibematch.yml`.
- **React 19 frontend** (`react/com/vibematch/`): the web app, also wrapped for Android with Capacitor. Hosted at https://getvibematch.web.app and deployed by `.github/workflows/frontend_firebase.yml`.
- **FastAPI transcript service** (`fastapi-service/`): transcribes a Short's speech for text emotion analysis. Hosted on Azure App Service (`vibematch-transcript`) and deployed by `.github/workflows/transcript_service.yml`.
- **Database:** PostgreSQL hosted on Neon, with the schema managed by Flyway migrations in `src/main/resources/db/migration/`.

Each workflow runs on a push to `main` that changes its part of the repository.

## Running the Project From a ZIP File

Use these steps if someone sent you the whole project as a `.zip` file instead of giving you Git access.

### 1. Install Required Software

Install these first:

- **Java JDK 25 or newer:** https://adoptium.net
- **Node.js LTS:** https://nodejs.org
- **Docker Desktop:** https://www.docker.com/products/docker-desktop
- **Git Bash or another terminal:** optional, but useful on Windows

Optional, depending on what you need to run:

- **Maven:** optional because this project includes the Maven wrapper (`mvnw` / `mvnw.cmd`)
- **Python 3.11:** only needed to run the transcript service (`fastapi-service`) locally for transcript-based text analysis

Check that the required tools are installed:

```bash
java -version
node -v
npm -v
docker -v
```

> Note: this repository is expected to be used with Java 25. VS Code is already configured to use the Java 25 JDK for the workspace, and new integrated terminals should pick it up automatically.

### 2. Unzip and Open the Project

Unzip the project somewhere easy to find, then open a terminal in the unzipped project folder.

On Windows, the folder should be the one that contains files like:

```text
README.md
pom.xml
mvnw.cmd
docker-compose.yml
react/
src/
```

### 3. Create the Environment File

Copy `.env.example` to a new file called `.env` in the project root.

On Windows PowerShell:

```powershell
Copy-Item .env.example .env
```

On macOS/Linux/Git Bash:

```bash
cp .env.example .env
```

Then open `.env` and fill in any API keys your feature needs. The database defaults are already set for local Docker:

```env
DB_URL=jdbc:postgresql://localhost:5432/vibematch
DB_USER=postgres
DB_PASS=postgres
GEMINI_API_KEY=your_gemini_api_key_here
YOUTUBE_API_KEY=your_youtube_data_api_key_here
YOUTUBE_MAX_UPLOADS_PER_SYNC=10
# Imentiv AI (optional -- audio and text analysis disabled when blank)
IMENTIV_API_KEY=your_imentiv_api_key_here
# Transcript service for text analysis (blank uses Gemini's summary instead)
TRANSCRIPT_SERVICE_URL=http://localhost:8000
TRANSCRIPT_READ_TIMEOUT_SECONDS=120
# Audience insight from comments (export only, never scored)
IMENTIV_AUDIENCE_ENABLED=true
# Explicit re-analyses of an already analysed Short allowed per day
YOUTUBE_ANALYSIS_REFRESH_DAILY_LIMIT=5
```

Keep API keys in `.env`; never hardcode or commit them. Gemini-backed analysis
requires `GEMINI_API_KEY`, YouTube discovery requires `YOUTUBE_API_KEY`, and
Imentiv audio and text analysis requires `IMENTIV_API_KEY` (optional). Text
analysis reads the Short's transcript when `TRANSCRIPT_SERVICE_URL` points at a
running transcript service, and Gemini's content summary otherwise.

The example environment file configures this model order:

```env
GEMINI_MODEL=gemini-3.7-flash
GEMINI_FALLBACK_MODELS=gemini-3.6-flash,gemini-3.5-flash-lite
GEMINI_FALLBACK_COOLDOWN_SECONDS=60
GEMINI_REQUEST_TIMEOUT_SECONDS=60
```

For HTTP 500, 502, 503, or 504 and transport timeouts, the backend tries the next
available model, sequentially, with at most one call per model and three calls
total. Failed models are skipped for the configured cooldown across requests.
A 429 can also use a backup when Google's structured quota details identify
only request/token limits for the attempted model. That model remains skipped
for at least 60 seconds, or longer when `RetryInfo` or `Retry-After` requests it.
Unclassified or account-wide quotas, spending limits, billing, authentication,
permissions, invalid requests, cancellation, TLS failures, unusable briefs, and
malformed outputs stop the operation. There are no background retries. Each
provider call has a five-second connection timeout and the configured response
timeout. A timed-out call may still have been processed by the provider.

The same fallback client serves campaign suggestions, YouTube analysis, and
image/frame analysis. Results retain the actual responding model/version; cached
suggestions retain that metadata too. Fallback does not restart Imentiv or consume
another local video-refresh allowance. Gemini's own limits still apply to each
provider call, and availability across the three models is not guaranteed.
Set `GEMINI_FALLBACK_MODELS=` to disable fallback. Restart the backend after
changing these settings; the cooldown is held in memory and resets on restart.

### 4. Start the Database

Make sure Docker Desktop is running, then start PostgreSQL from the project root:

```bash
docker compose up -d
```

This starts a local PostgreSQL database on port `5432`.

### 5. Run the Spring Boot Backend

Open a terminal in the project root and run:

On Windows:

```cmd
mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local"
```

On macOS/Linux/Git Bash:

```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=local
```

The `local` profile uses the Docker PostgreSQL database even if the root `.env`
contains a remote `DB_URL`. API keys still come from `.env`. Override
`LOCAL_DB_URL`, `LOCAL_DB_USER`, or `LOCAL_DB_PASS` if your local database differs
from `docker-compose.yml`.

The backend runs at:

```text
http://localhost:8080
```

To check it is working, open:

```text
http://localhost:8080/actuator/health
```

Expected response:

```json
{"status":"UP"}
```

Keep this backend terminal running alongside Vite. If the frontend loads but
adding a creator reports a connection error, check this health endpoint and the
backend startup log first. A Flyway validation failure keeps the API offline
even though the React page still loads. V12 upgrades the original V11 schema
without resetting the database or disabling migration validation.

### 6. Run the React Frontend

Open a second terminal and go to the React app folder:

```bash
cd react/com/vibematch
```

Install the frontend dependencies:

```bash
npm install
```

Start the frontend:

```bash
npm run dev
```

Open the URL shown in the terminal. It is usually:

```text
http://localhost:5173
```

Keep the database, backend, and frontend terminals running while using the app.

### Hosted System

The Spring Boot backend runs on Azure App Service (`vibematch`). Every push to `main` that changes `src/`, `pom.xml` or `.github/workflows/` rebuilds and redeploys it through `.github/workflows/main_vibematch.yml`.

The transcript service runs as a container on a separate Azure App Service (`vibematch-transcript`). Every push to `main` that changes `fastapi-service/` builds its image, publishes it to GitHub Container Registry and redeploys it through `.github/workflows/transcript_service.yml`.

The hosted frontend is at https://getvibematch.web.app (Firebase Hosting). Every push to `main` that changes `react/com/vibematch/` rebuilds and redeploys it through `.github/workflows/frontend_firebase.yml`, so anything merged into `main` is live within a few minutes.

The Android app loads this same site instead of a copy bundled into the APK (`server.url` in `react/com/vibematch/capacitor.config.json`), so it picks up each deploy the next time it opens. A new APK is only needed when native code or Capacitor plugins change. If the app can't reach the site, it shows `react/com/vibematch/public/offline.html`.

### Optional: Run the Transcript Service

The transcript service downloads a Short's audio with yt-dlp and transcribes it
with Whisper, so Imentiv's text model can analyse what is said. Run it locally
only if you want transcript-based text analysis on your machine. Without it,
text analysis uses Gemini's content summary. See `fastapi-service/README.md` for
details.

```bash
cd fastapi-service
python -m venv venv
```

Activate the virtual environment.

On Windows PowerShell:

```powershell
venv\Scripts\Activate.ps1
```

On macOS/Linux/Git Bash:

```bash
source venv/bin/activate
```

Install dependencies and run the service:

```bash
pip install -r requirements.txt
uvicorn main:app --reload
```

The FastAPI service runs at:

```text
http://localhost:8000
```

Its API docs are available at:

```text
http://localhost:8000/docs
```

Point the backend at it in the project-root `.env`, then restart the backend:

```env
TRANSCRIPT_SERVICE_URL=http://localhost:8000
```

From a cloud server, YouTube often asks the downloader to prove it is not a bot.
The hosted service therefore reads cookies from a signed-in throwaway account
through `YOUTUBE_COOKIES_FILE`. Never commit `cookies.txt`; it is listed in
`.gitignore`.

## YouTube Shorts URL Analysis

Creator videos are discovered through YouTube Data API v3 and analysed from their
public YouTube watch URLs. The backend does not download, proxy, or store YouTube
video files; only the transcript service fetches a Short's audio to transcribe it.

Each candidate Short waits for the configured Gemini model chain before choosing
one of two analysis paths:

- **Gemini succeeds:** Gemini supplies the video reading, then Imentiv audio
  reads vocal expression and Imentiv text reads the Short's transcript when `TRANSCRIPT_SERVICE_URL` is
  set, and Gemini's content summary otherwise (needs `IMENTIV_API_KEY`). Videos
  without speech skip the transcript path.
- **Gemini is unavailable or returns unusable scores:** one Imentiv video job
  requests facial, voice and spoken-transcript text analysis for the whole video
  at one frame per second. Linked audio and text results are read from that job;
  no separate audio or text jobs are purchased for this path.

The signals are blended per emotion with base weights of visual 0.60, Imentiv
audio 0.40 and Imentiv text 0.20, renormalised over the sources that actually
measured that emotion. Gemini and Imentiv facial analysis exclusively share the
visual slot. The Short's stored scores are this blend. Facial and voice mappings
cover six emotion axes; trust and anticipation come from measured text or Gemini
scores. Neutral and contempt do not become invented emotion strengths.

Gemini uses its bounded model chain as described above. Full Imentiv fallback
also applies when all Gemini models are cooling down or Gemini is unconfigured.
Invalid input and cancellation do not start paid fallback. Attempts have a
540-second deadline, including at most 300 seconds of Imentiv polling. The saved
video job is reused after interruption; an uncertain submission blocks automatic
resubmission to avoid duplicate charges. Authentication, credit and rejected-media
errors stop that attempt. Setting `IMENTIV_VIDEO_FALLBACK_ENABLED=false` disables
the video path and retains the existing companion-source behaviour.

Missing readings remain null. Partial analyses are displayed, but only complete
eight-emotion readings contribute to a matching profile. An incomplete refresh
preserves the last complete profile and its original evidence time. Accepted
results, timeline, profile evidence and matching invalidation are committed
together. Facial observations describe the content, without identifying the
creator or inferring personality. No raw media, face images or transcript text
are added to storage.

Configure the API keys in `.env`:

```env
YOUTUBE_API_KEY=your_youtube_data_api_key
GEMINI_API_KEY=your_gemini_api_key
YOUTUBE_MAX_UPLOADS_PER_SYNC=10
# Optional -- audio and text analysis disabled when blank
IMENTIV_API_KEY=your_imentiv_api_key_here
IMENTIV_VIDEO_FALLBACK_ENABLED=true
IMENTIV_VIDEO_PROCESSING_FPS=1
# Optional -- text analysis uses Gemini's summary when blank
TRANSCRIPT_SERVICE_URL=http://localhost:8000
```

The opt-in `LiveImentivVideoFallbackTest` uses only the disposable local database
`emotion_fallback_live` on port 55432. Enable it with
`VIBEMATCH_LIVE_FULL_FALLBACK=true` and run that test alone. It injects three
offline Gemini failures, permits at most one new Imentiv video submission and
reuses its persisted job on subsequent checks. It never calls separate audio or
text submission services. Keep the database between checks to retain that fence.

Open `http://localhost:5173/analysecreator` to choose an existing creator or
enter a new creator, find every likely Short among their latest 10 uploads, and
analyse them from oldest to newest. This ordering lets the profile's recency
heuristic give newer content greater influence.

The same workflow is available through the REST API. Synchronise a channel and
collect every qualifying Short in the requested scan range:

```bash
curl -X POST http://localhost:8080/api/v1/youtube/channels/sync \
  -H "Content-Type: application/json" \
  -d '{"handle":"@creator_handle","displayName":"Creator Name"}'
```

The sync response includes `shortCandidates` in oldest-to-newest order and keeps
`latestShortCandidate` for callers that only need the newest result. If no
candidate is found, the list is empty, `latestShortCandidate` is `null`, and
no analysis runs.

To change the metadata search depth, pass `maxVideos` in the request body. The
accepted range is `1` to `100`:

```bash
curl -X POST http://localhost:8080/api/v1/youtube/channels/sync \
  -H "Content-Type: application/json" \
  -d '{"handle":"@creator_handle","displayName":"Creator Name","maxVideos":10}'
```

List likely Shorts, starting at medium confidence:

```bash
curl "http://localhost:8080/api/v1/youtube/accounts/{accountId}/short-candidates?minConfidence=MEDIUM"
```

Analyse a selected candidate:

```bash
curl -X POST "http://localhost:8080/api/v1/youtube/short-candidates/{candidateId}/analyse"
```

Analyse all candidates from the current sync as one chronological batch:

```bash
curl -X POST "http://localhost:8080/api/v1/youtube/short-candidates/analyse-batch" \
  -H "Content-Type: application/json" \
  -d '{"candidateIds":["{oldestCandidateId}","{newestCandidateId}"]}'
```

The batch endpoint verifies that every candidate belongs to the same YouTube
account, sorts by publication time, and analyses sequentially rather than in
parallel.

The analysis endpoint is idempotent: an already analysed candidate returns its
stored result and does not update the creator profile twice.

### Real-time streaming analysis

The same analysis is available as a server-sent event stream for real-time
progress in the frontend:

```bash
curl -N "http://localhost:8080/api/v1/youtube/short-candidates/{candidateId}/analyse-stream"
```

The stream opens with `analysis-started`. Each source then reports once, in
whichever order it finishes: `gemini-complete` or `gemini-skipped`,
`imentiv-complete` or `imentiv-skipped` (audio), and `text-complete` or
`text-skipped`. A skipped event carries a `reason`. The stream ends with
`aggregation-complete`, which carries the stored analysis result. If a fatal
error occurs, `analysis-failed` replaces the remaining events.

An already analysed Short replays its stored result. To re-analyse it, add
`refresh=true` to the stream or analyse URL; refreshes are limited per day by
`YOUTUBE_ANALYSIS_REFRESH_DAILY_LIMIT` (default 5).

The creator picker uses:

```bash
curl "http://localhost:8080/api/v1/creators?query=creator&page=0&size=20"
```

### Extract YouTube comments

Comment extraction uses the same `YOUTUBE_API_KEY` as channel discovery. Enable
YouTube Data API v3 for that key in Google Cloud. It retrieves published public
comments from videos and Shorts; it does not invoke an LLM or save comments to
the database. These endpoints take provider IDs, so channel sync is optional.

Fetch top-level comments, newest first:

```bash
curl "http://localhost:8080/api/v1/youtube/videos/{videoId}/comments?maxResults=100"
```

Use the 11-character video ID from a watch URL's `v` parameter or a Shorts URL's
`/shorts/{videoId}` path. Each response contains a `comments` array and
`nextPageToken`. Each comment includes `commentId`, `videoId`, `parentId`,
plain `text`, `authorDisplayName`, `authorChannelId`, `likeCount`, `publishedAt`,
`updatedAt`, and `replyCount`. Author fields can be null if unavailable;
`parentId` is null for top-level comments. Unicode and emoji are preserved.

Both endpoints accept `maxResults` from `1` to `100` (default `100`). To continue,
pass the returned token as `pageToken` with the same identifier and page size.
URL-encode the token, for example:

```bash
curl --get "http://localhost:8080/api/v1/youtube/videos/{videoId}/comments" \
  --data-urlencode "maxResults=100" \
  --data-urlencode "pageToken={nextPageToken}"
```

Stop when `nextPageToken` is null. A video with no comments returns an empty
array. To extract conversations, fetch replies for each comment with a positive
`replyCount`, using its `commentId`, and follow each reply page's token:

```bash
curl "http://localhost:8080/api/v1/youtube/comments/{commentId}/replies?maxResults=100"
```

Replies include their `parentId`, have `replyCount=0`, and may have a null
`videoId` if YouTube omits it. Keep the originating video's ID when collecting
replies. Replies use the separate
[YouTube comments API](https://developers.google.com/youtube/v3/docs/comments/list)
to avoid relying on incomplete inline reply lists from the
[comment threads API](https://developers.google.com/youtube/v3/docs/commentThreads/list).

Invalid IDs, page sizes, and rejected page tokens return HTTP `400`; disabled
comments return `403`; unavailable videos/comments return `404`; exhausted
quota returns `429`; missing API configuration returns `503`; other provider
failures return `502`. Errors use the existing problem-detail response shape.

### Comment preparation and audience insight

Comment preparation starts automatically in the background after each Short is
analysed. It can also be started by opening a Short on a creator's profile and
clicking **Analyse comments**.

Once a Short's comments are prepared, Imentiv text analysis reads them to build
an audience emotional profile. Shorts with fewer than 5 usable comments are
skipped, and the text sent per Short is capped at 20,000 characters. Each Short's
reading is stored in `youtube_audience_analyses`, and a comment-weighted rollup
per creator is stored in `creator_audience_profiles` (both hold scores only,
never comment text). The audience profile appears in the shortlist PDF and the
creator profile TXT/CSV/XLSX exports as a complementary insight. It never changes
the creator's emotional profile, match scores or matching. Set
`IMENTIV_AUDIENCE_ENABLED=false` to turn it off.

Preparation runs independently of channel sync. It collects only
top-level comments, newest first. A capped collection is explicitly marked as a
recent sample. Closing the modal stops browser polling, not the background work.
Clicking again refreshes the dataset; a failed refresh preserves the previous
successful dataset until it expires.

The backend endpoints accept the saved Short's UUID, not its YouTube video ID:

```text
POST /api/v1/youtube/short-candidates/{candidateId}/comments/prepare  -> 202
GET  /api/v1/youtube/short-candidates/{candidateId}/comments/status
```

Status contains the attempt ID, state (`NOT_STARTED`, `QUEUED`, `FETCHING`,
`READY`, `FAILED`, `EXPIRED`), timestamps, safe failure details, and a nullable
`dataset` summary. The summary includes its ID, count, text bytes, sampling reason,
collection time, and expiry. It never contains comment text. A busy queue returns
`429`; missing candidates return `404`; missing YouTube configuration returns `503`.
Provider failures after acceptance appear in the attempt's status.

Neon storage is limited to one replaceable JSONB array per Short. Each stored
comment has only `commentId`, `text`, `publishedAt`, and `updatedAt`. No author
details, raw API responses, historical datasets, intermediate pages, or generated
files are retained. JSON/index overhead and PostgreSQL's temporary old row
versions are additional to the UTF-8 text budgets below.

| Environment variable | Default | Purpose |
| --- | ---: | --- |
| `YOUTUBE_COMMENTS_MAX_COMMENTS` | 500 | Maximum unique comments per Short |
| `YOUTUBE_COMMENTS_MAX_TEXT_BYTES` | 1048576 | Per-Short UTF-8 text budget (1 MiB) |
| `YOUTUBE_COMMENTS_MAX_PAGES` | 5 | Maximum pages per preparation |
| `YOUTUBE_COMMENTS_MAX_TOTAL_TEXT_BYTES` | 16777216 | Feature-wide text budget (16 MiB) |
| `YOUTUBE_COMMENTS_RETENTION_DAYS` | 29 | Retention; configurable from 1 to 29 days |

Limits stop collection without truncating individual comments. Global capacity
checks and successful replacement are serialized with a PostgreSQL transaction
advisory lock. Expired payloads are removed before preparation, at startup, and
daily at 01:00 UTC. Reads reject expiry immediately. Short/creator deletion
cascades to the comment row through the Short's database foreign key.

One background worker and ten queued tasks are allowed per application instance.
Database claims and two-minute renewable leases prevent concurrent workers from
publishing the same attempt. Restart/status recovery retries from the first page;
there is no continuous database job poll that keeps Neon compute awake. YouTube
HTTP requests use 10-second connect and 30-second read timeouts. Transient server
and network failures get up to three retries; quota and disabled-comment errors
do not.

For other backend processors, inject `YoutubeCommentDatasetReader` and call
`read(datasetId)` for individual inputs or `writeJsonl(datasetId, outputStream)`
for UTF-8 JSON Lines. This loads one bounded, consistent dataset and rejects
expired/superseded IDs. Each line includes schema version 1, dataset/Short/video
IDs, comment ID, exact text, publication/update/collection times, and a computed
SHA-256 text hash. Dataset metadata reports coverage and expiry. JSONL is produced
on demand, not persisted or exposed as a user download. Audience reactions remain
separate from content/transcript emotion signals.

Run the comment tests with:

```powershell
.\mvnw.cmd "-Dtest=YoutubeComment*Test,YoutubeDataApiClientTest" test
```

PostgreSQL tests use a random isolated schema and run only when
`COMMENT_TEST_POSTGRES_URL` points to an explicitly supplied local disposable
PostgreSQL instance (`jdbc:postgresql://localhost:5432/comment_tests`). Set
`COMMENT_TEST_POSTGRES_USER` and `COMMENT_TEST_POSTGRES_PASSWORD` if needed (both
default to `postgres`). These tests apply V10 and verify concurrent budget checks,
replacement, worker fencing, expiry, and cascading deletion. They never read
database credentials from `.env` or connect to Neon. The comment-test GitHub
Actions workflow supplies disposable PostgreSQL automatically.

### Optional: Run a Live YouTube API Smoke Test

Normal tests use mocked HTTP responses and do not consume YouTube quota. To make
one real YouTube Data API call and scan exactly one upload, keep
`YOUTUBE_API_KEY` in `.env`, then enable and run only the opt-in test.

Add this to `.env` when you want the live smoke test enabled:

```env
RUN_YOUTUBE_INTEGRATION_TESTS=true
YOUTUBE_TEST_HANDLE=@YouTube
```

Or leave `.env` unchanged and enable it for a single Maven run with the system
property below.

Windows PowerShell:

```powershell
.\mvnw.cmd -DrunYoutubeIntegrationTests=true -Dtest=YoutubeDataApiIntegrationTest test
```

macOS/Linux/Git Bash:

```bash
./mvnw -DrunYoutubeIntegrationTests=true -Dtest=YoutubeDataApiIntegrationTest test
```

## Team Setup Guide

Follow these steps after cloning the repository to get your local environment running.

### 1. Prerequisites

Verify the following tools are installed by running each command in your terminal. Each should return a version number.

```bash
java -version   # requires Java 25+
mvn -version
git -version
docker -version
```

If any are missing, install from:

- **JDK 25:** https://adoptium.net
- **Maven:** https://maven.apache.org
- **Docker Desktop:** https://docker.com

### 2. Clone the Repository

HTTPS:

```bash
git clone https://github.com/Karabo-Motsileng/vibe-match-engine.git
```

SSH:

I do not have public SSH keys guys, let me know if you need one.

### 3. Configure Git Identity (repo-level only)

Run these commands inside the project folder. Do not use `--global`.

```bash
git config user.name "Your Full Name"
git config user.email "yourname@example.com"
```

### 4. Set Up Environment Variables

Copy the example file and fill in your local values:

```bash
cp .env.example .env
```

> **Important:** never commit the `.env` file. It is already listed in `.gitignore`.

### 5. Start the Database

Use Docker Compose to spin up PostgreSQL locally:

```bash
docker compose up -d
```

To stop the container:

```bash
docker compose down
```

To stop and wipe all data:

```bash
docker compose down -v
```

#### Inspecting the Database

To open a `psql` shell inside the running container:

```bash
docker exec -it vibe-match-engine-db-1 psql -U postgres -d vibematch
```

Once inside, use these commands:

| Command | Description |
|---|---|
| `\dt` | List all tables |
| `\d table_name` | Show a table's structure |
| `\q` | Quit |

### 6. Run the Application

Use the Maven wrapper:

```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=local
```

On Windows:

```cmd
mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local"
```

### 7. Verify It Works

Visit the health endpoint in a browser or run:

```bash
curl http://localhost:8080/actuator/health
```

Expected response: `{"status":"UP"}`

If this does not appear, check that the Docker container is running and that your `.env` values are correct.

### 8. Branching

Never push directly to `main`. Always branch off `main`:

```bash
git checkout main
git pull origin main
git checkout -b feature/your-feature-name
```

Open a Pull Request into `main` when done. At least one team member must approve before merging. Merging into `main` deploys, so make sure the tests pass first.

### 9. Commit Message Format

Follow Conventional Commits and always include the Azure Boards task ID:

```
feat: add campaign controller AB#<TaskID>
fix: null check in VibeMatchService AB#<TaskID>
chore: update dependencies AB#<TaskID>
```

### 10. Mapping Commits to Azure Boards Tasks

Every commit must reference its Azure Boards task ID so that the commit appears automatically on the board. Use `AB#` followed by the task ID in every commit message:

```bash
git commit -m "feat: add campaign controller AB#<TaskID>"
```

To also close the task when you commit, use a keyword before the ID:

```bash
git commit -m "feat: add campaign controller fixes AB#<TaskID>"
git commit -m "feat: add campaign controller resolves AB#<TaskID>"
```

To link without closing the task:

```bash
git commit -m "feat: add campaign controller mentions AB#<TaskID>"
```

After pushing, verify the link worked by opening the task on Azure Boards and checking that the commit appears in the Development section on the right side of the task.

Multiple task IDs can be referenced in one commit by including them all in the message:

```bash
git commit -m "feat: add campaign controller AB#86 AB#87"
```

Never commit without a task ID. If no task exists for the work being done, create one on the board first.

### 11. Running Tests

Run the full test suite with:

```bash
./mvnw test
```

Check that the frontend still builds:

```bash
cd react/com/vibematch
npm run build
```

Maintain a minimum of 70% test coverage across service classes.

## Eight-emotion release

The application uses eight independent emotion strengths: joy, trust, fear, surprise, sadness, disgust, anger, and anticipation. Gemini and Imentiv readings are blended per available emotion. Generated implementation notes and QA outputs are kept locally and excluded from Git.
