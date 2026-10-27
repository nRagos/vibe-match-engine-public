/**
 * Owns the YouTube iframe lifecycle and exposes player controls to the timeline.
 * Playback time comes from the player. Hidden tabs suspend clock polling,
 * and unmounting destroys the player and releases its timer.
 *
 * @author Gabriel Chetty
 */
import { useEffect, useRef } from "react";

let apiPromise;
function loadYoutubeApi() {
    if (window.YT?.Player) return Promise.resolve(window.YT);
    if (!apiPromise) apiPromise = new Promise((resolve, reject) => {
        const previous = window.onYouTubeIframeAPIReady;
        const timer = setTimeout(() => { apiPromise = null; reject(new Error("YouTube player controls did not load.")); }, 15000);
        window.onYouTubeIframeAPIReady = () => { clearTimeout(timer); previous?.(); resolve(window.YT); };
        let script = document.querySelector("script[data-vibe-youtube]");
        if (!script) {
            script = document.createElement("script"); script.src = "https://www.youtube.com/iframe_api";
            script.dataset.vibeYoutube = "true"; document.head.appendChild(script);
        }
        script.addEventListener("error", () => { clearTimeout(timer); apiPromise = null; reject(new Error("YouTube controls are unavailable.")); }, { once: true });
    });
    return apiPromise;
}

export default function ControlledYoutubePlayer({ videoId, title, onReady, onClock, onPlayback, onError }) {
    const host = useRef(null);
    useEffect(() => {
        let cancelled = false, player, timer, pauseIntentTimer, pauseAfterSeek = false;
        const clearPauseIntent = () => { pauseAfterSeek = false; clearTimeout(pauseIntentTimer); };
        const controls = {
            getCurrentTime: () => player.getCurrentTime(), getPlayerState: () => player.getPlayerState(),
            seekTo: (seconds, ahead) => { clearPauseIntent(); player.seekTo(seconds, ahead); },
            seekToPaused: seconds => {
                clearPauseIntent();
                // Gabriel: let a cued seek load its frame before pausing; an immediate pause can cancel it.
                if (player.getPlayerState() !== 2) {
                    pauseAfterSeek = true; pauseIntentTimer = setTimeout(clearPauseIntent, 5000);
                }
                player.seekTo(seconds, true);
            },
            pauseVideo: () => player.pauseVideo(),
            playVideo: () => { clearPauseIntent(); player.playVideo(); },
        };
        const read = () => {
            if (cancelled || !player?.getCurrentTime) return;
            const playing = player.getPlayerState() === 1;
            onClock(player.getCurrentTime()); onPlayback(playing);
        };
        const schedule = () => {
            clearInterval(timer);
            if (!cancelled && !document.hidden && player?.getPlayerState) {
                read(); timer = setInterval(read, player.getPlayerState() === 1 ? 250 : 1000);
            }
        };
        document.addEventListener("visibilitychange", schedule);
        loadYoutubeApi().then(YT => {
            if (cancelled) return;
            const target = document.createElement("div"); host.current.appendChild(target);
            player = new YT.Player(target, {
                host: "https://www.youtube-nocookie.com", videoId, width: "100%", height: "100%",
                playerVars: { origin: window.location.origin, playsinline: 1, rel: 0 },
                events: {
                    onReady: () => { if (cancelled) return; player.getIframe().title = title; onReady(controls); schedule(); },
                    onStateChange: event => {
                        if (cancelled) return;
                        if (pauseAfterSeek && [1, 2].includes(event.data)) {
                            clearPauseIntent();
                            if (event.data === 1) player.pauseVideo();
                        }
                        schedule();
                    },
                    onError: () => onError("This video cannot be played here. Use Watch on YouTube."),
                },
            });
        }).catch(error => { if (!cancelled) onError(error.message); });
        return () => {
            cancelled = true; clearInterval(timer); clearPauseIntent(); document.removeEventListener("visibilitychange", schedule);
            onReady(null); player?.destroy();
        };
    }, [videoId, title, onReady, onClock, onPlayback, onError]);
    return <div className="controlled-youtube-player" ref={host} />;
}
