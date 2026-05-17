import shutil
import tempfile
import os
from pathlib import Path
from fastapi import APIRouter, UploadFile, File, Form, HTTPException, BackgroundTasks
from app.services.content_separator import ContentSeparator

router = APIRouter(prefix="/api/v1/content", tags=["Content Ingestion"])

separator = ContentSeparator()


@router.post("/separate")
async def separate_content(
    background_tasks: BackgroundTasks,
    file: UploadFile = File(...),
    creator_id: str = Form(...),
):
    # Save the uploaded file temporarily to disk
    suffix = Path(file.filename).suffix
    with tempfile.NamedTemporaryFile(delete=False, suffix=suffix) as tmp:
        shutil.copyfileobj(file.file, tmp)
        tmp_path = tmp.name

    # Run the separation logic
    try:
        result = separator.separate(tmp_path, file.filename)
    except ValueError as e:
        os.unlink(tmp_path)
        raise HTTPException(status_code=415, detail=str(e))

    # Clean up the temp file after the response is sent
    background_tasks.add_task(os.unlink, tmp_path)

    # Decide the status
    if not result.errors:
        status = "success"
    elif result.frames or result.transcript:
        status = "partial"
    else:
        status = "failed"

    return {
        "content_id": result.content_id,
        "creator_id": creator_id,
        "source_filename": result.source_filename,
        "detected_type": result.detected_type,
        "frame_count": len(result.frames),
        "frames": result.frames,
        "audio_path": result.audio_path,
        "transcript": result.transcript,
        "transcript_segments": result.transcript_segments,
        "errors": result.errors,
        "status": status,
    }