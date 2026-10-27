import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { act, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import AnalyseCreatorPage from "../pages/AnalyseCreatorPage";
import MultimodalAnalysisPanel from "../components/MultimodalAnalysisPanel";
import EvidenceCoverage, { EvidenceCoverageDetails } from "../components/EvidenceCoverage";
import VideoVibeTimeline from "../components/screen elements/VideoVibeTimeline";
import { analyseWithStream, fetchCreators, fetchVideoTimeline, syncYoutubeChannel } from "../controllers/youtubeController";
import { buildTimeline, timelineReading } from "../utils/videoTimeline";
import { EMOTION_KEYS } from "../components/screen elements/emotionHeatmapConfig";

vi.mock("../controllers/youtubeController", () => ({
    analyseWithStream: vi.fn(), analyseYoutubeCandidates: vi.fn(), apiErrorMessage: (error, fallback) => error?.message || fallback,
    fetchCreators: vi.fn(), fetchVideoTimeline: vi.fn(), syncYoutubeChannel: vi.fn(),
}));

const complete = Object.fromEntries(EMOTION_KEYS.map(key => [key, .5]));
const facial = { ...complete, trust: null, anticipation: null, anger: 0 };
const fallbackResult = {
    contentScores: { ...facial }, creatorEmotionalProfile: complete, analysedContentCount: 2,
    providerScores: { gemini: {}, imentivVisual: facial, imentivAudio: facial, imentivText: {} },
    sourceStatuses: { gemini: "UNAVAILABLE", imentivVisual: "READY", imentivAudio: "READY", imentivText: "NO_SPEECH" },
    effectiveWeights: { joy: { imentivVisual: .6, imentivAudio: .4 } },
};
const coverage = { contributingVideoCount: 2, sourceVideoCounts: { gemini: 0, imentivVisual: 2, imentivAudio: 2, imentivText: 2 },
    sourceInputKinds: { imentivText: ["IMENTIV_TRANSCRIPT"] }, lastAnalysedAt: "2026-10-27T08:00:00Z" };

beforeEach(() => { vi.clearAllMocks(); });
afterEach(() => { vi.unstubAllGlobals(); });

describe("Imentiv fallback source presentation", () => {
    it("uses the Imentiv visual slot without a second Gemini card or invented dimensions", () => {
        render(<MultimodalAnalysisPanel stage="aggregated" fallbackStarted imentivVisualScores={facial}
            imentivScores={facial} textSkipped sourceStatuses={fallbackResult.sourceStatuses} aggregatedScores={facial}
            signalWeights={fallbackResult.effectiveWeights} />);
        expect(screen.getByRole("status").textContent).toBe("Gemini unavailable — using Imentiv analysis");
        expect(screen.queryByText("Gemini video")).toBeNull();
        expect(screen.getByText("Spoken transcript")).toBeTruthy();
        fireEvent.click(screen.getByRole("button", { name: "Unblended" }));
        expect(screen.getByLabelText("Imentiv facial expressions, trust: Not measured")).toBeTruthy();
        expect(screen.getByLabelText("Imentiv facial expressions, anger: 0%")).toBeTruthy();
        expect(screen.getByText("No speech detected")).toBeTruthy();
    });

    it("keeps healthy Gemini's three cards and waits before showing Imentiv as processing", () => {
        render(<MultimodalAnalysisPanel stage="processing" />);
        expect(screen.getByText("Gemini video")).toBeTruthy();
        expect(screen.queryByText("Imentiv facial expressions")).toBeNull();
        expect(screen.getAllByText("Waiting for video analysis")).toHaveLength(2);
    });

    it("labels actual facial and transcript evidence without a Gemini-summary claim", () => {
        render(<><EvidenceCoverage coverage={coverage} /><EvidenceCoverageDetails coverage={coverage} /></>);
        expect(screen.getByText("Visual — Imentiv")).toBeTruthy();
        expect(screen.getByText(/Facial expressions in the analysed video/)).toBeTruthy();
        expect(screen.getByText(/spoken transcript produced by Imentiv/)).toBeTruthy();
        expect(screen.queryByText(/This text source depends on the video interpretation/)).toBeNull();
        expect(screen.getByText(/Sources:/).parentElement.textContent).toBe("Sources: Visual · Voice · Text");
    });
});

describe("fallback stream contracts", () => {
    it("dispatches all additive fallback events while retaining existing voice/text callbacks", async () => {
        class FixtureEventSource {
            constructor(url) { this.url = url; this.listeners = new Map(); }
            addEventListener(name, callback) { this.listeners.set(name, callback); }
            close = vi.fn();
            emit(name, data) { this.listeners.get(name)?.({ data: JSON.stringify(data) }); }
        }
        vi.stubGlobal("EventSource", FixtureEventSource);
        const controller = await vi.importActual("../controllers/youtubeController");
        const callbacks = { onImentivFallbackStarted: vi.fn(), onImentivVisualComplete: vi.fn(), onImentivVisualSkipped: vi.fn(), onImentivComplete: vi.fn(), onTextSkipped: vi.fn() };
        const stream = controller.analyseWithStream("fallback-fixture", callbacks);
        stream.emit("imentiv-fallback-started", { reason: "Gemini unavailable — using Imentiv analysis" });
        stream.emit("imentiv-visual-complete", { scores: facial });
        stream.emit("imentiv-visual-skipped", { reason: "NO_FACES" });
        stream.emit("imentiv-complete", { scores: facial });
        stream.emit("text-skipped", { reason: "NO_SPEECH" });
        expect(callbacks.onImentivFallbackStarted).toHaveBeenCalledOnce();
        expect(callbacks.onImentivVisualComplete).toHaveBeenCalledWith({ scores: facial });
        expect(callbacks.onImentivVisualSkipped).toHaveBeenCalledWith({ reason: "NO_FACES" });
        expect(callbacks.onImentivComplete).toHaveBeenCalledWith({ scores: facial });
        expect(callbacks.onTextSkipped).toHaveBeenCalledWith({ reason: "NO_SPEECH" });
        stream.close();
    });

    it("reconciles a cached fallback snapshot and keeps missing content measurements honest", async () => {
        let progress;
        fetchCreators.mockResolvedValue([{ id: "creator", name: "Fixture Creator", youtubeHandle: "@fixture" }]);
        syncYoutubeChannel.mockResolvedValue({ shortCandidates: [{ id: "candidate", title: "Fixture Short", watchUrl: "https://www.youtube.com/watch?v=fixture" }] });
        analyseWithStream.mockImplementation((id, callbacks) => { progress = callbacks; return { close: vi.fn() }; });
        render(<MemoryRouter><AnalyseCreatorPage /></MemoryRouter>);
        await screen.findByRole("option", { name: /Fixture Creator/ });
        fireEvent.change(screen.getByRole("combobox", { name: "CREATOR", exact: true }), { target: { value: "creator" } });
        fireEvent.click(screen.getByRole("button", { name: "ANALYSE CREATOR →" }));
        await waitFor(() => expect(progress).toBeTruthy());
        await act(async () => { progress.onAggregationComplete(fallbackResult); });
        expect(screen.getByText("Imentiv facial expressions")).toBeTruthy();
        expect(screen.queryByText("Gemini video")).toBeNull();
        expect(screen.getByText("SAVED CREATOR PROFILE")).toBeTruthy();
        expect(screen.getByText(/Matching continues to use the last complete creator profile/)).toBeTruthy();
        expect(within(screen.getByRole("heading", { name: "Latest content analysis" }).closest("article")).getAllByText("Not measured")).toHaveLength(2);
    });

    it("shows live fallback stages and ignores events after the creator view changes", async () => {
        let progress;
        fetchCreators.mockResolvedValue([{ id: "creator", name: "Fixture Creator", youtubeHandle: "@fixture" }]);
        syncYoutubeChannel.mockResolvedValue({ shortCandidates: [{ id: "candidate", title: "Fixture Short", watchUrl: "https://www.youtube.com/watch?v=fixture" }] });
        analyseWithStream.mockImplementation((id, callbacks) => { progress = callbacks; return { close: vi.fn() }; });
        render(<MemoryRouter><AnalyseCreatorPage /></MemoryRouter>);
        await screen.findByRole("option", { name: /Fixture Creator/ });
        fireEvent.change(screen.getByRole("combobox", { name: "CREATOR", exact: true }), { target: { value: "creator" } });
        fireEvent.click(screen.getByRole("button", { name: "ANALYSE CREATOR →" }));
        await waitFor(() => expect(progress).toBeTruthy());
        act(() => { progress.onGeminiSkipped({ reason: "Unavailable" }); progress.onImentivFallbackStarted({}); progress.onImentivVisualComplete({ scores: facial }); });
        expect(screen.getByRole("status").textContent).toContain("Gemini unavailable — using Imentiv analysis");
        expect(screen.getByText("Imentiv facial expressions")).toBeTruthy();
        expect(screen.queryByText("Gemini video")).toBeNull();
        fireEvent.click(screen.getByRole("button", { name: "NEW CREATOR", exact: true }));
        await act(async () => { progress.onAggregationComplete(fallbackResult); progress.onFailed({ error: "Late provider failure" }); });
        expect(screen.queryByText("Imentiv facial expressions")).toBeNull();
        expect(screen.queryByText("Latest content analysis")).toBeNull();
        expect(screen.queryByText("Late provider failure")).toBeNull();
    });
});

describe("provider-neutral timelines", () => {
    it("recognises a measured visual zero and retains legacy Gemini readings", () => {
        const current = buildTimeline([{ startSeconds: 0, endSeconds: 2, scores: { joy: .3 }, visualScores: { joy: 0 }, audioScores: { joy: .5 }, visualCoverage: .5, audioCoverage: 1 }]);
        expect(timelineReading(current, 0)).toMatchObject({ hasVideoReading: true, hasAudioReading: true, visualCoverage: .5 });
        const legacy = buildTimeline([{ startSeconds: 0, endSeconds: 2, scores: { joy: .3 }, geminiScores: { joy: .3 } }]);
        expect(timelineReading(legacy, 0).hasVideoReading).toBe(true);
    });
    it("labels the facial provider rather than claiming Gemini analysed fallback intervals", async () => {
        fetchVideoTimeline.mockResolvedValue({ status: "READY", analysisState: "ANALYSED", durationSeconds: 2, visualProvider: "imentivVisual",
            intervals: [{ startSeconds: 0, endSeconds: 2, scores: { joy: .3 }, visualScores: { joy: .2 }, audioScores: { joy: .5 }, visualCoverage: 1, audioCoverage: 1 }] });
        render(<VideoVibeTimeline video={{ id: "imentiv-visual-timeline", durationSeconds: 2 }} playerRef={{ current: null }} time={0} playing={false} onSeek={vi.fn()} />);
        await screen.findByRole("slider");
        expect(screen.getByText(/Imentiv facial expressions \+ voice estimate/)).toBeTruthy();
        expect(screen.queryByText(/Gemini video/)).toBeNull();
    });
});
