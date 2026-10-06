# Vibe Match – FastAPI Separation Service

## What this service does

This is the Content Separation Service for the Vibe Match system. It receives an uploaded media file from the Spring Boot backend and separates it into three streams:

- Visual frames extracted from video files
- An audio track extracted from video files
- A text transcript generated from audio using OpenAI Whisper

The separated outputs are used by the downstream Emotion Extraction services to analyse the emotional content of creator media.

The service also exposes a separate transcript-only path that takes a public YouTube link and returns plain text, with no frames, no retained audio and no timestamps. That path is used for text-based emotion analysis and is documented under "Transcript from a YouTube link" below.

## How it fits into the system

Spring Boot receives the file from the React frontend and forwards it to this service via a POST request. This service processes the file and returns a JSON response containing the extracted data and file locations. Spring Boot then stores the relevant metadata in PostgreSQL.

Large media files (frames and audio) are stored in Amazon S3. Only the S3 keys and transcript text are returned in the JSON response.

## Tech stack

- Python 3.11
- FastAPI
- OpenCV for visual frame extraction
- MoviePy for audio extraction
- OpenAI Whisper (base model) for speech to text transcription
- boto3 for Amazon S3 uploads

## Project structure

fastapi-service/
app/
services/
content_separator.py # Core separation logic
routers/
content.py # API endpoint definitions
init.py
main.py # FastAPI app entry point
requirements.txt # Python dependencies

## Setup instructions

Make sure you have Python 3.9 or higher installed.

Navigate into the fastapi-service folder:
cd fastapi-service

Create and activate a virtual environment:
python -m venv venv
venv\Scripts\activate

Install dependencies:
pip install -r requirements.txt

Run the service:
uvicorn main:app --reload

The service will be available at http://localhost:8000

API documentation is auto-generated at http://localhost:8000/docs

## Environment variables

The following environment variables are required when connecting to Amazon S3:
AWS_ACCESS_KEY_ID=your_key_here
AWS_SECRET_ACCESS_KEY=your_secret_here
AWS_BUCKET_NAME=your_bucket_name_here
AWS_REGION=your_region_here

## Frame sampling

The service extracts every 10th frame from video files. This is controlled by the FRAME_SAMPLE_EVERY_N_FRAMES constant in content_separator.py.

## Transcript from a YouTube link

This path is independent of the upload and separation flow above. It shares no code with
content_separator.py, so changes here cannot affect frame or audio extraction.

POST /api/v1/transcript

Request body:

    {
      "url": "https://www.youtube.com/watch?v=VIDEO_ID",
      "creator_id": "optional-creator-id",
      "source": "auto",
      "write_file": true
    }

The source field controls where the text comes from:

- auto (default): creator-uploaded captions if the video has them, otherwise Whisper on the
  downloaded audio, otherwise auto-generated captions as a last resort.
- whisper: always download the audio and transcribe it. Slowest, most consistent.
- captions: YouTube captions only. Never downloads media, fails if the video has none.

Creator-uploaded captions and Whisper both produce punctuated, capitalised text. YouTube's
auto-generated captions do not, which measurably lowers text emotion-analysis quality, so
they are used only as a fallback and always come back with a warning attached.

The response contains the transcript as one flat string, the same text split into sentences,
and metadata describing where it came from:

    {
      "video_id": "...",
      "title": "...",
      "channel": "...",
      "duration_sec": 356,
      "language": "en",
      "transcript_source": "youtube_captions_manual",
      "transcript": "Plain punctuated text. No timestamps anywhere.",
      "sentences": ["Plain punctuated text.", "No timestamps anywhere."],
      "word_count": 820,
      "has_speech": true,
      "transcript_file": "...\\transcripts\\VIDEO_ID.txt",
      "warnings": [],
      "status": "success"
    }

Videos with no speech return status "empty" and has_speech false rather than an empty
string, so a music-only Short is distinguishable from a failed extraction.

GET /api/v1/transcript/{video_id}/file returns the generated .txt as a download.

## Transcript output files

When write_file is true, the transcript is written to transcripts/<video_id>.txt with one
sentence per line. The folder is gitignored, and re-running the same video overwrites it.

The file is a local development convenience. On a deployed container the filesystem is
ephemeral and is wiped on restart, so the response body is the contract: callers should read
the transcript from the JSON rather than from disk.

## Environment variables for YouTube access

All optional. The first two matter when YouTube challenges the server, which is far more
likely from a datacentre IP than from a laptop:

    YOUTUBE_COOKIES_FILE=/path/to/cookies.txt
    YOUTUBE_COOKIES_FROM_BROWSER=chrome
    YOUTUBE_PROXY=http://user:pass@host:port
    YOUTUBE_MAX_DURATION_SEC=1800

YOUTUBE_MAX_DURATION_SEC caps how long a video may be before the request is rejected,
which keeps a stray link to a multi-hour upload from occupying the service.
