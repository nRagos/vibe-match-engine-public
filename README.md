# vibe-match-engine
An advanced AI-driven engine designed to optimise partnerships by measuring qualitative emotional resonance and brand-partner alignment, ensuring authentic and high-performing relationships.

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
- **Python 3.11:** only needed if you are running the separate `fastapi-service` (not needed just to test our codebase)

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
```

Keep API keys in `.env`; never hardcode or commit them. Gemini-backed analysis
requires `GEMINI_API_KEY`, YouTube discovery requires `YOUTUBE_API_KEY`, and
Imentiv audio and text analysis requires `IMENTIV_API_KEY` (optional).

The example environment file configures this model order:

```env
GEMINI_MODEL=gemini-3.8-flash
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

### Isolated visual QA on Windows

Run `./scripts/start-visual-qa.ps1` from PowerShell to compile and start the
fixture backend at `http://127.0.0.1:8081`. It uses an in-memory database,
blank provider keys, and guarded routes, so it cannot spend AI credits or write
to the configured database. The script gives Java a short local socket path
to avoid `Unable to establish loopback connection` when Windows supplies a
long temporary directory. Stop it with Ctrl+C; its fixture data is discarded.

In a second terminal, from `react/com/vibematch`:

```powershell
$env:VITE_API_BASE='http://127.0.0.1:8081/api/v1'
npm.cmd run dev -- --host 127.0.0.1 --port 5173 --strictPort
```

Open `http://localhost:5173/` for the browser checks. Provider actions are
deliberately unavailable in this fixture host; live tests are separate opt-in
integration checks.

## YouTube Shorts URL Analysis

Creator videos are discovered through YouTube Data API v3 and analysed by Gemini
from their public YouTube watch URLs. The application does not download, proxy, or
store YouTube video files.

Each candidate Short is analysed by up to three concurrent signals. Gemini
provides the visual analysis from the public watch URL. When `IMENTIV_API_KEY`
is configured, Imentiv runs audio prosody analysis concurrently with Gemini
and text emotion analysis on Gemini's content summary once Gemini completes.
Both Imentiv signals degrade gracefully: if the key is blank or analysis
fails, the pipeline continues with whichever signals succeeded.

Configure the API keys in `.env`:

```env
YOUTUBE_API_KEY=your_youtube_data_api_key
GEMINI_API_KEY=your_gemini_api_key
YOUTUBE_MAX_UPLOADS_PER_SYNC=10
# Optional -- audio and text analysis disabled when blank
IMENTIV_API_KEY=your_imentiv_api_key_here
```

Open `http://localhost:5173/analysecreator` to choose an existing creator or
enter a new creator, find every likely Short among their latest 10 uploads, and
automatically analyse them with Gemini from oldest to newest. This ordering lets
the profile's recency heuristic give newer content greater influence.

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
Gemini must not be called.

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

Events arrive in this order: `analysis-started`, `gemini-complete`, then
`imentiv-complete` or `imentiv-skipped` and `text-complete` or `text-skipped`
(in whichever order they finish), and finally `aggregation-complete`. If a
fatal error occurs, `analysis-failed` replaces the remaining events.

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

### Prepare comments for future analysis

Open a Short on a creator's profile and click **Analyse comments**. This currently
prepares the text and shows **Ready for analysis**; it does not call Imentiv or an
LLM, generate emotion scores, or modify the creator's emotional profile. The
existing Imentiv text path analyses Gemini's content summary, not these comments
or the FastAPI transcript.

Preparation is separate from video analysis and channel sync. It collects only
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

For a future backend processor, inject `YoutubeCommentDatasetReader` and call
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

### Hosted Frontend

The hosted frontend is at https://getvibematch.web.app (Firebase Hosting). Every push to `main` that changes `react/com/vibematch/` rebuilds and redeploys it through `.github/workflows/frontend_firebase.yml`, so anything merged into `main` is live within a few minutes.

The Android app loads this same site instead of a copy bundled into the APK (`server.url` in `react/com/vibematch/capacitor.config.json`), so it picks up each deploy the next time it opens. A new APK is only needed when native code or Capacitor plugins change. If the app can't reach the site, it shows `react/com/vibematch/public/offline.html`.

### Optional: Run the FastAPI Separation Service

Only do this if you are working on the separate Python content-separation service.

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

Never push directly to `main`. Always branch off `develop`:

```bash
git checkout develop
git pull origin develop
git checkout -b feature/your-feature-name
```

Open a Pull Request into `develop` when done. At least one team member must approve before merging.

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

Maintain a minimum of 70% test coverage across service classes.

## Eight-emotion release

The application uses eight independent emotion strengths: joy, trust, fear, surprise, sadness, disgust, anger, and anticipation. Gemini and Imentiv readings are blended per available emotion. Generated implementation notes and QA outputs are kept locally and excluded from Git.
