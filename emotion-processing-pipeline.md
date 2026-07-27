# Emotion Processing Pipeline

> Legacy/local-file pipeline: the active YouTube Shorts workflow now sends public
> YouTube watch URLs directly to Gemini and does not download or store media files.

The emotion processing pipeline is responsible for taking a raw video file and producing a
ranked map of emotion scores that represent the overall emotional content of that video.
It is split across two services: `HumeEmotionExtractionService`, which handles all
communication with the Hume API, and `EmotionProcessingService`, which transforms the raw
API output into a clean, usable emotion profile.

---

## Pipeline Overview

```
  📹 dev-videos/*.mp4
        │
        ▼
┌───────────────────────────┐
│     submitLocalFile()     │  POST /v0/batch/jobs
│                           │  models: face + prosody + language
│     (multipart/form)      │──────────────────────────────► HUME API
└───────────────────────────┘                                    │
        │                                                        │ jobId
        │ jobId                                                   ▼
        ▼                                             ┌─────────────────────┐
┌───────────────────────────┐                         │  Batch job runs     │
│    waitForCompletion()    │◄── GET /v0/batch/jobs   │  (1 to 3 minutes)  │
│                           │         /{id}           └─────────────────────┘
│  Polls with exponential   │
│  backoff (max 30s delay)  │    state: QUEUED → IN_PROGRESS → COMPLETED/FAILED
└───────────────────────────┘
        │
        │ COMPLETED
        ▼
┌───────────────────────────┐
│    getJobPredictions()    │  GET /v0/batch/jobs/{id}/predictions
└───────────────────────────┘
        │
        │  List<HumePredictionResult>
        ▼
┌──────────────────────────────────────────────────────────────────┐
│                      HumePredictionResult                        │
│                                                                  │
│  results                                                         │
│  └── predictions[]          (one entry per submitted file)       │
│       └── models                                                 │
│            ├── face     ──► groupedPredictions[]                 │
│            ├── prosody  ──►   └── predictions[]  (frames)        │
│            └── language ──►       └── emotions[]                 │
│                                       ├── { name, score }        │
│                                       ├── { name, score }        │
│                                       └── ...                    │
└──────────────────────────────────────────────────────────────────┘
        │
        │  raw List<HumePredictionResult>
        ▼
┌──────────────────────────────────────────────────────────────────┐
│                    buildEmotionProfile()                         │
│                                                                  │
│   Step 1: Flatten    collect every EmotionScore across          │
│                       all models × frames × files                │
│                                                                  │
│   Step 2: Average    group by emotion name,                     │
│                       compute mean score per emotion             │
│                                                                  │
│   Step 3: Sort       order descending by score                  │
└──────────────────────────────────────────────────────────────────┘
        │
        ▼
  Map<String, Double>
  ┌──────────────────────────────┐
  │  "Joy"           →  0.823   │
  │  "Concentration" →  0.741   │
  │  "Amusement"     →  0.612   │
  │  "Surprise"      →  0.498   │
  │  ...             →  ...     │
  └──────────────────────────────┘
        │
        ▼
   Emotion Profile  (sorted highest → lowest)
```

---

## Key Methods

### `extractEmotionsFromFile(Path videoPath)`
**Class:** `HumeEmotionExtractionService`

This is the top-level entry point for the entire extraction side of the pipeline. It
orchestrates the three internal steps (submission, polling, and retrieval) into a single
blocking call that the rest of the application can use without needing to know anything
about the Hume API internals.

Internally it calls:

1. `submitLocalFile(videoPath)`: uploads the video as a multipart POST to Hume's batch
   jobs endpoint, requesting analysis from all three models (face, prosody, language).
   Returns a `jobId`.

2. `waitForCompletion(jobId)`: polls `GET /v0/batch/jobs/{id}` on an exponential backoff
   schedule (starting at `initialPollIntervalMs`, doubling each cycle, capped at 30 seconds)
   until the job state reaches `COMPLETED` or `FAILED`, or the configurable timeout elapses.

3. `getJobPredictions(jobId)`: fetches the final predictions from
   `GET /v0/batch/jobs/{id}/predictions` and returns them as a `List<HumePredictionResult>`.

If the job does not complete successfully, a `HumeApiException` is thrown with the reason.

---

### `buildEmotionProfile(List<HumePredictionResult> results)`
**Class:** `EmotionProcessingService`

This method takes the raw, deeply nested prediction output from Hume and reduces it to a
single flat `Map<String, Double>`, the emotion profile.

It works in three steps:

**Step 1: Flatten.** The method walks the full result tree: for every
`HumePredictionResult`, for every `FilePrediction`, for each of the three models (face,
prosody, language), for each `GroupedPrediction`, and for each `FramePrediction`, it
collects every `EmotionScore` object into one flat list. Null models and null grouped
predictions are skipped gracefully.

**Step 2: Average.** The flat list is grouped by emotion name using a stream collector,
and the scores within each group are averaged. This means an emotion that appears in 300
frames across face and prosody is averaged across all 300 readings, giving equal weight
to every frame and model rather than to every file.

**Step 3: Sort.** The averaged map is re-collected into a `LinkedHashMap` sorted by
score in descending order, so callers always receive emotions ranked from strongest to
weakest.

The resulting map is what downstream components use to build a creator's emotional profile
or compute a Vibe Match Score.
