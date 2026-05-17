import cv2
import whisper
import uuid
import json
from pathlib import Path
from moviepy import VideoFileClip
from dataclasses import dataclass, field
from typing import Optional


@dataclass
class SeparationResult:
    content_id: str
    source_filename: str
    detected_type: str
    frames: list
    audio_path: Optional[str]
    transcript: Optional[str]
    transcript_segments: Optional[list]
    errors: list = field(default_factory=list)


class ContentSeparator:

    SUPPORTED_VIDEO_TYPES = {".mp4", ".mov", ".avi", ".webm"}
    SUPPORTED_AUDIO_TYPES = {".mp3", ".wav", ".m4a", ".ogg"}
    SUPPORTED_TEXT_TYPES = {".txt", ".srt", ".vtt"}

    FRAME_SAMPLE_EVERY_N_FRAMES = 10

    def __init__(self, working_dir: str = "temp_output"):
        self.working_dir = Path(working_dir)
        self.working_dir.mkdir(parents=True, exist_ok=True)
        self._whisper_model = None

    def detect_file_type(self, filename: str) -> str:
        suffix = Path(filename).suffix.lower()
        if suffix in self.SUPPORTED_VIDEO_TYPES:
            return "video"
        if suffix in self.SUPPORTED_AUDIO_TYPES:
            return "audio"
        if suffix in self.SUPPORTED_TEXT_TYPES:
            return "text"
        raise ValueError(f"Unsupported file type: {suffix}")

    def _load_whisper(self):
        if self._whisper_model is None:
            self._whisper_model = whisper.load_model("base")
        return self._whisper_model

    def separate(self, file_path: str, original_filename: str) -> SeparationResult:
        content_id = str(uuid.uuid4())
        detected_type = self.detect_file_type(original_filename)
        output_dir = self.working_dir / content_id
        output_dir.mkdir(parents=True, exist_ok=True)

        frames = []
        audio_path = None
        transcript = None
        transcript_segments = None
        errors = []

        if detected_type == "video":
            try:
                frames = self._extract_frames(file_path, output_dir)
            except Exception as e:
                errors.append(f"Frame extraction failed: {str(e)}")

            try:
                audio_path = self._extract_audio(file_path, output_dir)
            except Exception as e:
                errors.append(f"Audio extraction failed: {str(e)}")

            if audio_path:
                try:
                    transcript, transcript_segments = self._extract_transcript(audio_path)
                    if transcript:
                        transcript_data = {
                            "transcript": transcript,
                            "segments": transcript_segments
                        }
                        transcript_path = str(output_dir / "transcript.json")
                        Path(transcript_path).write_text(
                            json.dumps(transcript_data, indent=2),
                            encoding="utf-8"
                        )
                except Exception as e:
                    errors.append(f"Transcript extraction failed: {str(e)}")

        elif detected_type == "audio":
            audio_path = file_path
            try:
                transcript, transcript_segments = self._extract_transcript(audio_path)
                if transcript:
                    transcript_data = {
                        "transcript": transcript,
                        "segments": transcript_segments
                    }
                    transcript_path = str(output_dir / "transcript.json")
                    Path(transcript_path).write_text(
                        json.dumps(transcript_data, indent=2),
                        encoding="utf-8"
                    )
            except Exception as e:
                errors.append(f"Transcript extraction failed: {str(e)}")

        elif detected_type == "text":
            try:
                transcript = Path(file_path).read_text(encoding="utf-8")
            except Exception as e:
                errors.append(f"Text extraction failed: {str(e)}")

        return SeparationResult(
            content_id=content_id,
            source_filename=original_filename,
            detected_type=detected_type,
            frames=frames,
            audio_path=audio_path,
            transcript=transcript,
            transcript_segments=transcript_segments,
            errors=errors,
        )

    def _extract_frames(self, video_path: str, output_dir: Path) -> list:
        cap = cv2.VideoCapture(video_path)
        fps = cap.get(cv2.CAP_PROP_FPS)
        if fps == 0:
            raise RuntimeError("Could not determine video FPS.")

        interval_frames = self.FRAME_SAMPLE_EVERY_N_FRAMES
        frame_records = []
        frame_index = 0

        while True:
            ret, frame = cap.read()
            if not ret:
                break
            if frame_index % interval_frames == 0:
                timestamp_sec = frame_index / fps
                filename = f"frame_{frame_index:06d}.jpg"
                frame_path = str(output_dir / filename)
                cv2.imwrite(frame_path, frame)
                frame_records.append({
                    "frame_index": frame_index,
                    "timestamp_sec": round(timestamp_sec, 3),
                    "path": frame_path,
                })
            frame_index += 1

        cap.release()
        return frame_records

    def _extract_audio(self, video_path: str, output_dir: Path) -> str:
        audio_output = str((output_dir / "audio.wav").resolve())
        clip = VideoFileClip(video_path)
        clip.audio.write_audiofile(audio_output, logger=None)
        clip.close()
        return audio_output

    def _extract_transcript(self, audio_path: str) -> tuple:
        model = self._load_whisper()
        result = model.transcribe(audio_path)
        transcript = result["text"].strip()
        segments = [
            {
                "start": seg["start"],
                "end": seg["end"],
                "text": seg["text"].strip()
            }
            for seg in result.get("segments", [])
        ]
        return transcript, segments