import { useCallback, useRef, useState } from "react";
import ControlledYoutubePlayer from "./ControlledYoutubePlayer";
import YoutubeCommentPreparation from "./YoutubeCommentPreparation";
import VideoVibeTimeline from "./VideoVibeTimeline";

export default function ShortVideoViewer({ video }) {
    const player = useRef(null);
    const [time, setTime] = useState(0);
    const [playing, setPlaying] = useState(false);
    const [error, setError] = useState("");
    const ready = useCallback(instance => { player.current = instance; }, []);
    return <>
        <ControlledYoutubePlayer videoId={video.youtubeVideoId} title={video.title || "Video"}
            onReady={ready} onClock={setTime} onPlayback={setPlaying} onError={setError} />
        {error && <p role="alert" className="error-text">{error}</p>}
        {/* a proper button, not a text link - this is the main thing to do if the
            player doesn't work, deserves more than a small line of text */}
        <a href={video.watchUrl} target="_blank" rel="noopener noreferrer" className="btn-secondary" style={{ display: "inline-block", marginTop: "0.65rem" }}>
            Watch on YouTube ↗
        </a>
        <YoutubeCommentPreparation candidateId={video.id} />
        <VideoVibeTimeline video={video} playerRef={player} time={time} playing={playing} onSeek={setTime} />
    </>;
}
