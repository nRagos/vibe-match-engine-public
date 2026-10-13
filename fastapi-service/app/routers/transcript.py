from pathlib import Path
from typing import Literal, Optional

from fastapi import APIRouter, HTTPException
from fastapi.responses import FileResponse
from pydantic import BaseModel, Field

from app.services.transcript_extractor import TranscriptExtractor, TranscriptError

router = APIRouter(prefix="/api/v1/transcript", tags=["Transcript"])

extractor = TranscriptExtractor()


class TranscriptRequest(BaseModel):
    url: str = Field(..., description="Public YouTube watch, youtu.be or Shorts URL.")
    creator_id: Optional[str] = Field(None, description="Optional creator this video belongs to.")
    source: Literal["auto", "whisper", "captions"] = Field(
        "auto",
        description=(
            "auto: creator captions, else Whisper, else auto-captions. "
            "whisper: always transcribe the audio. "
            "captions: YouTube captions only, never download audio."
        ),
    )
    write_file: bool = Field(True, description="Also write transcripts/<video_id>.txt on the server.")


@router.post("")
def create_transcript(payload: TranscriptRequest):
    try:
        result = extractor.extract(
            payload.url,
            source=payload.source,
            write_file=payload.write_file,
        )
    except TranscriptError as e:
        raise HTTPException(status_code=422, detail=str(e))
    except Exception as e:
        raise HTTPException(status_code=502, detail=f"Transcript extraction failed: {str(e)}")

    return {
        "video_id": result.video_id,
        "creator_id": payload.creator_id,
        "url": result.url,
        "title": result.title,
        "channel": result.channel,
        "duration_sec": result.duration_sec,
        "language": result.language,
        "transcript_source": result.transcript_source,
        "transcript": result.transcript,
        "sentences": result.sentences,
        "word_count": result.word_count,
        "has_speech": result.has_speech,
        "transcript_file": result.transcript_file,
        "warnings": result.warnings,
        "status": "success" if result.has_speech else "empty",
    }


@router.get("/{video_id}/file")
def download_transcript(video_id: str):
    if not video_id.isascii() or not video_id.replace("-", "").replace("_", "").isalnum():
        raise HTTPException(status_code=400, detail="Invalid video id.")

    path = Path(extractor.output_dir) / f"{video_id}.txt"
    if not path.exists():
        raise HTTPException(
            status_code=404,
            detail=f"No transcript file for {video_id}. POST to /api/v1/transcript first.",
        )

    return FileResponse(path, media_type="text/plain; charset=utf-8", filename=path.name)
