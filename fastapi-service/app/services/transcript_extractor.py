import json
import os
import re
import shutil
import uuid
from pathlib import Path
from dataclasses import dataclass, field
from typing import Optional

from yt_dlp import YoutubeDL
from yt_dlp.utils import DownloadError


class TranscriptError(RuntimeError):
    """Raised when a YouTube URL cannot be turned into a transcript."""


@dataclass
class TranscriptResult:
    video_id: str
    url: str
    title: Optional[str]
    channel: Optional[str]
    duration_sec: Optional[float]
    language: Optional[str]
    transcript_source: str
    transcript: str
    sentences: list
    word_count: int
    has_speech: bool
    transcript_file: Optional[str] = None
    warnings: list = field(default_factory=list)


class TranscriptExtractor:
    """
    Turns a public YouTube link into plain transcript text.

    Deliberately separate from ContentSeparator: this never extracts frames,
    never keeps the audio, and never emits timestamps. The only output is text.

    Resolution order for source="auto":
        1. Creator-uploaded captions - punctuated, no media download needed
        2. Whisper                   - punctuated, needs an audio download
        3. Auto-generated captions   - last resort, unpunctuated
    """

    ALLOWED_HOSTS = {
        "youtube.com",
        "www.youtube.com",
        "m.youtube.com",
        "music.youtube.com",
        "youtu.be",
        "www.youtu.be",
    }

    ID_PATTERNS = (
        re.compile(r"youtube\.com/watch\?(?:.*&)?v=([0-9A-Za-z_-]{11})"),
        re.compile(r"youtu\.be/([0-9A-Za-z_-]{11})"),
        re.compile(r"youtube\.com/(?:shorts|embed|live|v)/([0-9A-Za-z_-]{11})"),
    )

    # Exact codes only, in preference order. A pattern like "en.*" would also match
    # YouTube's auto-translated tracks (en-fr, en-zh-TW, ...), and popular videos carry
    # hundreds of those, which gets the request rate-limited immediately.
    CAPTION_LANGUAGES = ("en", "en-orig", "en-US", "en-GB")

    SOURCE_CAPTIONS_MANUAL = "youtube_captions_manual"
    SOURCE_CAPTIONS_AUTO = "youtube_captions_auto"
    SOURCE_WHISPER = "whisper"

    # Sound annotations, not speech: "[Music]", "[Applause]" from auto-captions and
    # "(YAWNS)", "(EPIC MUSIC)" from manual ones. They stay in the transcript because
    # they carry emotional signal, but they must not count as spoken words.
    ANNOTATION = re.compile(r"\[[^\]]{1,40}\]|\([A-Z][A-Z\s'.,!?-]{1,40}\)")
    CAPTION_CREDIT = re.compile(r"^\s*(?:translator|reviewer|transcriber)\s*:", re.IGNORECASE)
    SPEAKER_MARKER = re.compile(r"^\s*>>+\s*")
    SENTENCE_SPLIT = re.compile(r"(?<=[.!?])\s+")

    def __init__(
        self,
        output_dir: str = "transcripts",
        work_dir: str = "temp_output/_transcript_work",
        whisper_model_name: str = "base",
        max_duration_sec: Optional[int] = None,
    ):
        self.output_dir = Path(output_dir)
        self.output_dir.mkdir(parents=True, exist_ok=True)
        self.work_dir = Path(work_dir)
        self.work_dir.mkdir(parents=True, exist_ok=True)
        self.whisper_model_name = whisper_model_name
        if max_duration_sec is None:
            max_duration_sec = int(os.getenv("YOUTUBE_MAX_DURATION_SEC", "1800"))
        self.max_duration_sec = max_duration_sec
        self._whisper_model = None

    def extract_video_id(self, url: str) -> str:
        normalised = (url or "").strip()
        if not normalised:
            raise TranscriptError("No URL supplied.")
        if not re.match(r"^https?://", normalised, re.IGNORECASE):
            normalised = f"https://{normalised}"

        host = re.sub(r"^https?://", "", normalised, flags=re.IGNORECASE)
        host = host.split("/")[0].split(":")[0].lower()
        if host not in self.ALLOWED_HOSTS:
            raise TranscriptError(f"Unsupported host '{host}'. Only YouTube links are accepted.")

        for pattern in self.ID_PATTERNS:
            match = pattern.search(normalised)
            if match:
                return match.group(1)
        raise TranscriptError(f"Could not find a YouTube video id in: {url}")

    def extract(self, url: str, source: str = "auto", write_file: bool = True) -> TranscriptResult:
        if source not in ("auto", "whisper", "captions"):
            raise TranscriptError(f"Unsupported source '{source}'. Use auto, whisper or captions.")

        video_id = self.extract_video_id(url)
        canonical_url = f"https://www.youtube.com/watch?v={video_id}"
        run_dir = self.work_dir / str(uuid.uuid4())
        run_dir.mkdir(parents=True, exist_ok=True)

        warnings = []
        try:
            info, captions = self._probe(canonical_url, run_dir, want_captions=source != "whisper")
            self._guard_duration(info)
            text, language, resolved_source = self._resolve_text(
                canonical_url, run_dir, captions, source, warnings)
        finally:
            shutil.rmtree(run_dir, ignore_errors=True)

        text = self._clean_text(text)
        sentences = self._split_sentences(text)
        spoken = self.ANNOTATION.sub(" ", text).strip()
        word_count = len(spoken.split())

        if not word_count:
            warnings.append("No speech was found in this video.")
        if resolved_source == self.SOURCE_CAPTIONS_AUTO:
            warnings.append(
                "Auto-generated captions have no punctuation or capitalisation, "
                "which usually lowers text emotion-analysis quality.")

        result = TranscriptResult(
            video_id=video_id,
            url=canonical_url,
            title=info.get("title"),
            channel=info.get("uploader") or info.get("channel"),
            duration_sec=info.get("duration"),
            language=language,
            transcript_source=resolved_source,
            transcript=text,
            sentences=sentences,
            word_count=word_count,
            has_speech=word_count > 0,
            warnings=warnings,
        )

        if write_file and text:
            result.transcript_file = self._write_file(video_id, sentences or [text])

        return result

    def _resolve_text(self, url, run_dir, captions, source, warnings) -> tuple:
        manual_text, manual_language = captions.get("manual", (None, None))
        auto_text, auto_language = captions.get("automatic", (None, None))

        # Creator-uploaded captions are punctuated, so they beat everything else.
        if manual_text:
            return manual_text, manual_language, self.SOURCE_CAPTIONS_MANUAL

        if source == "captions":
            if auto_text:
                return auto_text, auto_language, self.SOURCE_CAPTIONS_AUTO
            raise TranscriptError(
                "This video has no captions. Retry with source=auto or source=whisper "
                "to transcribe the audio instead.")

        try:
            audio_path = self._download_audio(url, run_dir)
            text, language = self._transcribe(audio_path)
            return text, language, self.SOURCE_WHISPER
        except Exception as e:
            if auto_text:
                warnings.append(f"Whisper failed, fell back to auto-captions: {str(e)}")
                return auto_text, auto_language, self.SOURCE_CAPTIONS_AUTO
            raise

    def _guard_duration(self, info: dict):
        if info.get("is_live"):
            raise TranscriptError("Live streams cannot be transcribed. Wait for the VOD.")
        duration = info.get("duration")
        if duration and self.max_duration_sec and duration > self.max_duration_sec:
            raise TranscriptError(
                f"Video is {int(duration)}s long, over the {self.max_duration_sec}s limit. "
                "Raise YOUTUBE_MAX_DURATION_SEC to allow longer videos.")

    def _probe(self, url: str, run_dir: Path, want_captions: bool) -> tuple:
        options = self._base_options(run_dir)
        options["skip_download"] = True

        try:
            with YoutubeDL(options) as ydl:
                info = ydl.extract_info(url, download=False)
                # Fetched inside the context manager so any cookie or proxy settings apply.
                captions = self._fetch_captions(ydl, info) if want_captions else {}
        except DownloadError as e:
            raise TranscriptError(self._explain(str(e))) from e

        return info, captions

    def _download_audio(self, url: str, run_dir: Path) -> str:
        options = self._base_options(run_dir)
        options["format"] = "bestaudio/best"
        options["postprocessors"] = [{
            "key": "FFmpegExtractAudio",
            "preferredcodec": "m4a",
        }]

        try:
            with YoutubeDL(options) as ydl:
                info = ydl.extract_info(url, download=True)
        except DownloadError as e:
            raise TranscriptError(self._explain(str(e))) from e

        for download in info.get("requested_downloads") or []:
            filepath = download.get("filepath")
            if filepath and Path(filepath).exists():
                return filepath

        audio_suffixes = {".m4a", ".mp3", ".wav", ".ogg", ".opus", ".webm"}
        candidates = [p for p in run_dir.iterdir() if p.suffix.lower() in audio_suffixes]
        if not candidates:
            raise TranscriptError("yt-dlp reported success but no audio file was written.")
        return str(max(candidates, key=lambda p: p.stat().st_size))

    def _base_options(self, run_dir: Path) -> dict:
        options = {
            "quiet": True,
            "no_warnings": True,
            "noprogress": True,
            "noplaylist": True,
            "retries": 3,
            "socket_timeout": 30,
            "outtmpl": str(run_dir / "%(id)s.%(ext)s"),
        }

        # Escape hatches for when YouTube blocks the request outright.
        cookie_file = os.getenv("YOUTUBE_COOKIES_FILE")
        if cookie_file:
            options["cookiefile"] = cookie_file

        cookie_browser = os.getenv("YOUTUBE_COOKIES_FROM_BROWSER")
        if cookie_browser:
            options["cookiesfrombrowser"] = (cookie_browser,)

        proxy = os.getenv("YOUTUBE_PROXY")
        if proxy:
            options["proxy"] = proxy

        return options

    def _fetch_captions(self, ydl, info: dict) -> dict:
        """Downloads at most one caption track per kind, rather than every language."""
        found = {}

        for kind, info_key in (("manual", "subtitles"), ("automatic", "automatic_captions")):
            picked = self._pick_track(info.get(info_key) or {})
            if not picked:
                continue
            language, track = picked
            try:
                raw = ydl.urlopen(track["url"]).read().decode("utf-8", errors="replace")
                text = self._parse_json3(raw)
            except Exception:
                continue
            if text:
                found[kind] = (text, language)

        return found

    def _pick_track(self, tracks: dict) -> Optional[tuple]:
        for language in self.CAPTION_LANGUAGES:
            for track in tracks.get(language) or []:
                if track.get("ext") == "json3" and track.get("url"):
                    return language, track
        return None

    def _parse_json3(self, raw: str) -> str:
        data = json.loads(raw)
        lines = []

        for event in data.get("events") or []:
            # Rolling auto-caption events repeat the previous line; skip them.
            if event.get("aAppend"):
                continue
            pieces = event.get("segs") or []
            text = "".join(piece.get("utf8", "") for piece in pieces)
            text = text.replace("\n", " ").strip()
            if not text:
                continue
            if lines and lines[-1] == text:
                continue
            lines.append(text)

        # Subtitled talks often open with "Translator: ... Reviewer: ..." credits,
        # which are caption metadata rather than anything the speaker said.
        while lines and self.CAPTION_CREDIT.match(lines[0]):
            lines.pop(0)

        return " ".join(lines).strip()

    def _load_whisper(self):
        if self._whisper_model is None:
            # Imported lazily so this module still loads without torch installed.
            import whisper
            self._whisper_model = whisper.load_model(self.whisper_model_name)
        return self._whisper_model

    def _transcribe(self, audio_path: str) -> tuple:
        model = self._load_whisper()
        result = model.transcribe(audio_path)
        return result["text"].strip(), result.get("language")

    def _clean_text(self, text: Optional[str]) -> str:
        if not text:
            return ""
        text = self.SPEAKER_MARKER.sub("", text)
        text = text.replace(">>", " ")
        text = re.sub(r"\s+", " ", text)
        return text.strip()

    def _split_sentences(self, text: str) -> list:
        if not text:
            return []
        return [s.strip() for s in self.SENTENCE_SPLIT.split(text) if s.strip()]

    def _write_file(self, video_id: str, lines: list) -> str:
        path = self.output_dir / f"{video_id}.txt"
        path.write_text("\n".join(lines) + "\n", encoding="utf-8")
        return str(path.resolve())

    def _explain(self, message: str) -> str:
        lowered = message.lower()
        if "sign in to confirm" in lowered or "not a bot" in lowered:
            return (
                "YouTube asked this server to prove it is not a bot. Set YOUTUBE_COOKIES_FILE "
                "to an exported cookies.txt, or YOUTUBE_COOKIES_FROM_BROWSER to a browser name, "
                f"then retry. Original error: {message}")
        if "429" in message or "too many requests" in lowered:
            return (
                "YouTube is rate-limiting this machine. Wait a few minutes before retrying, "
                f"or set YOUTUBE_COOKIES_FILE to raise the limit. Original error: {message}")
        if "private video" in lowered or "members-only" in lowered:
            return f"This video is not publicly accessible. Original error: {message}"
        if "unavailable" in lowered or "has been removed" in lowered:
            return f"This video is unavailable. Original error: {message}"
        return f"YouTube request failed: {message}"
