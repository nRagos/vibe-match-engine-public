# Vibe Match – FastAPI Separation Service

## What this service does

This is the Content Separation Service for the Vibe Match system. It receives an uploaded media file from the Spring Boot backend and separates it into three streams:

- Visual frames extracted from video files
- An audio track extracted from video files
- A text transcript generated from audio using OpenAI Whisper

The separated outputs are used by the downstream Emotion Extraction services to analyse the emotional content of creator media.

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
