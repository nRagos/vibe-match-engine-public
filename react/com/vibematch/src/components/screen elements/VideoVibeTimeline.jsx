/**
 * Connects saved interval readings to the player's clock and seek controls.
 * Dragging previews a timestamp while paused; releasing commits a single seek.
 * Analysis refresh is explicit, and only successful timelines enter the local cache.
 *
 * @author Gabriel Chetty
 */
import { useEffect, useMemo, useRef, useState } from "react";
import { EMOTION_COLOURS } from "./emotionHeatmapConfig";
import { analyseWithStream, fetchVideoTimeline } from "../../controllers/youtubeController";
import { buildTimeline, clampTime, clickTime, dragTime, formatVideoTime, timelineReading } from "../../utils/videoTimeline";

const cache = new Map();
function rememberTimeline(key, data) {
    cache.delete(key);
    if (data.status === "READY" && !data.failureDetails && (!data.analysisState || data.analysisState === "ANALYSED")) {
        cache.set(key, data);
        if (cache.size > 20) cache.delete(cache.keys().next().value);
    }
}
const W = 600, H = 96, SCALE = W / 30;
const y = strength => H - 12 - strength * (H - 24);

export default function VideoVibeTimeline({ video, playerRef, time, playing, onSeek }) {
    const cacheKey = `${video.id}:${video.analysedAt ?? "legacy"}`;
    const [loaded, setLoaded] = useState(null);
    const [error, setError] = useState("");
    const [busy, setBusy] = useState(false);
    const [preview, setPreview] = useState(null);
    const gesture = useRef(null), stream = useRef(null), mounted = useRef(false);
    useEffect(() => {
        mounted.current = true;
        const controller = new AbortController();
        if (cache.has(cacheKey)) Promise.resolve().then(() => { if (mounted.current) { setError(""); setLoaded(cache.get(cacheKey)); } });
        else fetchVideoTimeline(video.id, controller.signal).then(data => {
            rememberTimeline(cacheKey, data);
            if (mounted.current) { setError(""); setLoaded(data); }
        }).catch(failure => { if (!controller.signal.aborted) setError(failure.response?.data?.detail || "Could not load this timeline."); });
        return () => { mounted.current = false; controller.abort(); stream.current?.close(); };
    }, [video.id, cacheKey]);
    const bins = useMemo(() => buildTimeline(loaded?.intervals), [loaded]);
    const duration = loaded?.durationSeconds || video.durationSeconds;
    const position = preview ?? clampTime(time, duration);
    const reading = timelineReading(bins, position);
    const visualLabel = loaded?.visualProvider === "imentivVisual" ? "Imentiv facial expressions" : "Gemini video";
    const visualAvailable = bins.some(bin => Object.values(bin.visualScores ?? bin.geminiScores ?? {}).some(value => typeof value === "number" && Number.isFinite(value)));
    const present = [...new Set(bins.filter(bin => bin.reading).map(bin => bin.reading.emotion))];
    const colour = reading ? EMOTION_COLOURS[reading.emotion] : "var(--border)";

    function refresh() {
        if (busy || loaded?.analysisState === "ANALYSING") return;
        setBusy(true); setError("");
        stream.current = analyseWithStream(video.id, {
            onAggregationComplete: async () => {
                try {
                    const data = await fetchVideoTimeline(video.id);
                    rememberTimeline(cacheKey, data); if (mounted.current) {
                        setLoaded(data);
                        window.dispatchEvent(new CustomEvent("vibematch:analysis-updated", { detail: { creatorId: video.creatorId } }));
                    }
                } catch { if (mounted.current) setError("Analysis completed, but the timeline could not be loaded. Reopen this video."); }
                finally { stream.current?.close(); if (mounted.current) setBusy(false); }
            },
            onFailed: async failure => {
                stream.current?.close(); cache.delete(cacheKey);
                if (!mounted.current) return;
                setError(failure.error || failure.message || "Analysis could not complete. Retry later.");
                try { const data = await fetchVideoTimeline(video.id); if (mounted.current) setLoaded(data); }
                catch { /* Keep the original analysis error and any previous graph. */ }
                finally { if (mounted.current) setBusy(false); }
            },
        }, true);
    }
    function seek(target, paused) {
        const player = playerRef.current;
        if (paused && player?.seekToPaused) player.seekToPaused(target);
        else {
            player?.seekTo(target, true);
            if (paused) player?.pauseVideo();
        }
        onSeek(target);
    }
    function finish(event, cancelled = false) {
        const drag = gesture.current;
        if (!drag) return;
        gesture.current = null;
        try { event.currentTarget.releasePointerCapture(event.pointerId); } catch { /* Native cancellation may already release capture. */ }
        const target = cancelled ? drag.time : drag.moved ? dragTime(drag.time, event.clientX - drag.x, drag.width, duration)
            : clickTime(drag.time, event.clientX, drag.left, drag.width, duration);
        setPreview(null);
        if (!cancelled) seek(target, !drag.playing);
        if (drag.playing) playerRef.current?.playVideo();
    }
    function keySeek(event) {
        let target;
        if (event.key === "ArrowLeft") target = position - 1;
        else if (event.key === "ArrowRight") target = position + 1;
        else if (event.key === "Home") target = 0;
        else if (event.key === "End") target = duration;
        else return;
        event.preventDefault(); event.stopPropagation(); target = clampTime(target, duration);
        const wasPlaying = [1, 3].includes(playerRef.current?.getPlayerState());
        seek(target, !wasPlaying);
    }
    return <section className="video-vibe-timeline" aria-label="Video vibe timeline">
        <div className="vibe-timeline-heading">
            <span className="form-label">VIBE TIMELINE</span>
            <span className="vibe-timeline-time">{formatVideoTime(position)} / {formatVideoTime(duration)}</span>
        </div>
        {["READY", "PARTIAL"].includes(loaded?.status) ? <>
            {loaded.status === "PARTIAL" && <p role="status" className="vibe-timeline-caption">Partial timeline · {visualAvailable ? `${visualLabel} and available voice readings` : "Imentiv voice only"}. VibeMatch scores have not been updated.</p>}
            <div className="vibe-timeline-reading"><span className="vibe-timeline-dot" style={{ background: colour }} />
                <strong>{reading?.emotion || "No timed reading"}</strong>
                {reading && <span>{Math.round(reading.intensity * 100)}% - {reading.intensity >= .65 ? "Strong" : reading.intensity >= .3 ? "Moderate" : "Subtle"}</span>}
            </div>
            <div className={`vibe-timeline-scrubber${playing && preview == null ? " is-playing" : ""}`} role="slider" tabIndex={0}
                aria-label="Seek video by dragging the vibe timeline" aria-valuemin={0} aria-valuemax={duration}
                aria-valuenow={Math.round(position)} aria-valuetext={`${formatVideoTime(position)}, ${reading?.emotion || "no timed reading"}`}
                onKeyDown={keySeek}
                onPointerDown={event => {
                    if (event.button !== 0 || !playerRef.current) return;
                    const rect = event.currentTarget.getBoundingClientRect();
                    gesture.current = { x: event.clientX, time: playerRef.current.getCurrentTime(), playing: [1,3].includes(playerRef.current.getPlayerState()), left: rect.left, width: rect.width, moved: false };
                    playerRef.current.pauseVideo(); event.currentTarget.setPointerCapture(event.pointerId);
                }}
                onPointerMove={event => {
                    const drag = gesture.current; if (!drag) return;
                    if (Math.abs(event.clientX - drag.x) > 4) drag.moved = true;
                    if (drag.moved) setPreview(dragTime(drag.time, event.clientX - drag.x, drag.width, duration));
                }}
                onPointerUp={event => finish(event)} onPointerCancel={event => finish(event, true)} onLostPointerCapture={event => finish(event, true)}>
                <svg viewBox={`0 0 ${W} ${H}`} preserveAspectRatio="none" aria-hidden="true">
                    <g className="vibe-timeline-track" style={{ transform: `translateX(${W/2 - position * SCALE}px)` }}>
                        {bins.filter(bin => bin.reading).map(bin => <path key={bin.startSeconds}
                            d={`M ${bin.startSeconds*SCALE} ${y(bin.leftStrength)} L ${(bin.startSeconds+bin.endSeconds)/2*SCALE} ${y(bin.reading.intensity)} L ${bin.endSeconds*SCALE} ${y(bin.rightStrength)}`}
                            fill="none" stroke={EMOTION_COLOURS[bin.reading.emotion]} strokeWidth="3" vectorEffect="non-scaling-stroke" strokeLinecap="round" strokeLinejoin="round" />)}
                    </g>
                    <line x1={W/2} y1="4" x2={W/2} y2={H-4} stroke="var(--text-h)" strokeOpacity=".2" vectorEffect="non-scaling-stroke" />
                </svg>
                {reading && <span aria-hidden="true" className="vibe-timeline-position-dot" style={{ top: `${y(reading.intensity) / H * 100}%`, background: colour }} />}
            </div>
            <div className="vibe-timeline-legend">{present.map(emotion => <span key={emotion}><i style={{ background: EMOTION_COLOURS[emotion] }} />{emotion}</span>)}</div>
            <p className="vibe-timeline-caption">Estimated every 2 seconds · Drag to preview, release to seek.</p>
            <p className="vibe-timeline-caption">{!reading ? "No timed reading here"
                : reading.hasVideoReading && reading.hasAudioReading ? `${visualLabel} + voice estimate` : reading.hasAudioReading ? "Imentiv voice estimate"
                : reading.hasVideoReading ? `${visualLabel} estimate` : "Timed emotion estimate"} · Whole-video text is excluded from timestamps.</p>
            {loaded.status === "PARTIAL" && <button className="btn-secondary" type="button" disabled={busy || loaded.analysisState === "ANALYSING"} onClick={refresh}>{busy ? "Refreshing analysis…" : loaded.analysisState === "ANALYSING" ? "Analysis in progress…" : "Retry full analysis"}</button>}
        </> : <div className="vibe-timeline-empty">
            <p>{loaded?.analysisState === "ANALYSING" ? "Analysis is still running. Reopen this video to check progress."
                : loaded?.analysisState === "INTERRUPTED" ? "The previous analysis was interrupted. Refresh to try again."
                : loaded ? "Refresh this video to generate the blended timeline and update its emotion analysis." : error ? "Timeline unavailable." : "Loading timeline…"}</p>
            {loaded && <button className="btn-secondary" type="button" disabled={busy || loaded.analysisState === "ANALYSING"} onClick={refresh}>{busy ? "Refreshing analysis…" : loaded.analysisState === "ANALYSING" ? "Analysis in progress…" : "Refresh analysis & timeline"}</button>}
        </div>}
        {(error || loaded?.failureDetails) && <p role="alert" className="error-text">{error || loaded.failureDetails}</p>}
    </section>;
}
