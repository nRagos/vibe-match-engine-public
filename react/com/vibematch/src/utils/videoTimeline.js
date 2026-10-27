/**
 * Builds display readings from saved intervals without filling missing measurements.
 * Times are seconds and strengths remain unit intensities until rendered.
 * Neighbour interpolation affects the display, not stored analysis or match scores.
 *
 * @author Gabriel Chetty
 */
import { EMOTION_KEYS } from "../components/screen elements/emotionHeatmapConfig";

export const clampTime = (time, duration) => Math.max(0, Math.min(duration, Number.isFinite(time) ? time : 0));
export const formatVideoTime = seconds => `${Math.floor(seconds / 60)}:${String(Math.floor(seconds % 60)).padStart(2, "0")}`;
// Missing readings have no winner. A measured zero is still a valid observation.
export function strongest(scores) {
    const measured = EMOTION_KEYS.filter(key => typeof scores?.[key] === "number" && Number.isFinite(scores[key]));
    if (!measured.length) return null;
    const emotion = measured.reduce((best, key) => scores[key] > scores[best] ? key : best);
    return { emotion, intensity: Math.max(0, Math.min(1, scores[emotion])) };
}
export function buildTimeline(intervals = []) {
    return intervals.map((interval, index) => {
        const current = strongest(interval.scores);
        if (!current) return { ...interval, reading: null };
        const previous = intervals[index - 1], next = intervals[index + 1];
        const left = previous && Math.abs(previous.endSeconds - interval.startSeconds) < .001 ? strongest(previous.scores) : null;
        const right = next && Math.abs(next.startSeconds - interval.endSeconds) < .001 ? strongest(next.scores) : null;
        return { ...interval, reading: current, leftStrength: left ? (left.intensity + current.intensity) / 2 : current.intensity,
            rightStrength: right ? (right.intensity + current.intensity) / 2 : current.intensity };
    });
}
// Bins exclude their right edge except at the video's final endpoint.
export function timelineReading(intervals, time) {
    const bin = intervals.find((interval, i) => time >= interval.startSeconds && (time < interval.endSeconds || (i === intervals.length - 1 && time === interval.endSeconds)));
    if (!bin?.reading) return null;
    const progress = (time - bin.startSeconds) / (bin.endSeconds - bin.startSeconds);
    const intensity = progress < .5 ? bin.leftStrength + (bin.reading.intensity - bin.leftStrength) * progress * 2
        : bin.reading.intensity + (bin.rightStrength - bin.reading.intensity) * (progress - .5) * 2;
    const measured = scores => EMOTION_KEYS.some(key => typeof scores?.[key] === "number" && Number.isFinite(scores[key]));
    return { ...bin.reading, intensity, audioCoverage: bin.audioCoverage, visualCoverage: bin.visualCoverage,
        hasVideoReading: measured(bin.visualScores ?? bin.geminiScores), hasAudioReading: measured(bin.audioScores) };
}
/** Dragging the waveform left moves forward. A click selects its visible timestamp. */
export function dragTime(startTime, deltaPixels, width, duration) {
    return clampTime(startTime - deltaPixels * 30 / width, duration);
}
export function clickTime(time, clientX, left, width, duration) {
    return clampTime(time + ((clientX - left) / width - .5) * 30, duration);
}
