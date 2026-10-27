import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import axios from "axios";
import { analyseWithStream } from "../controllers/youtubeController";

vi.mock("axios", () => ({ default: { get: vi.fn() } }));
vi.mock("../config", () => ({ API_BASE: "http://localhost:8080/api/v1" }));

let streams;
const flush = async () => { await Promise.resolve(); await Promise.resolve(); };
beforeEach(() => {
    vi.useFakeTimers();
    vi.clearAllMocks();
    streams = [];
    vi.stubGlobal("EventSource", class {
        constructor(url) { this.url = url; this.listeners = new Map(); streams.push(this); }
        addEventListener(name, handler) { this.listeners.set(name, handler); }
        close = vi.fn();
        emit(name, data) { this.listeners.get(name)?.({ data: JSON.stringify(data) }); }
    });
});
afterEach(() => {
    streams.forEach(stream => stream.close());
    vi.useRealTimers();
    vi.unstubAllGlobals();
});
const callbacks = () => ({ onStarted: vi.fn(), onReconnecting: vi.fn(), onAggregationComplete: vi.fn(), onFailed: vi.fn() });
const response = data => ({ data });

describe("analysis stream recovery", () => {
    it("recovers a completed result after a dropped stream without opening another provider request", async () => {
        const result = { contentScores: { joy: .8 }, creatorEmotionalProfile: { joy: .7 } };
        axios.get.mockResolvedValueOnce(response({ analysisState: "ANALYSING" }))
            .mockResolvedValueOnce(response({ analysisState: "ANALYSED", result }));
        const events = callbacks();
        const stream = analyseWithStream("short", events);
        stream.onerror(); stream.onerror();
        await flush();
        expect(events.onReconnecting).toHaveBeenCalledOnce();
        expect(events.onFailed).not.toHaveBeenCalled();
        await vi.advanceTimersByTimeAsync(3_000);
        expect(events.onAggregationComplete).toHaveBeenCalledExactlyOnceWith(result);
        expect(streams).toHaveLength(1);
        expect(axios.get).toHaveBeenCalledTimes(2);
        expect(axios.get.mock.calls[0][0]).toBe("http://localhost:8080/api/v1/youtube/short-candidates/short/analysis");
        await vi.advanceTimersByTimeAsync(600_000);
        expect(events.onFailed).not.toHaveBeenCalled();
    });
    it("keeps polling across temporary network errors and reports a saved provider failure", async () => {
        axios.get.mockRejectedValueOnce(new Error("Network Error"))
            .mockResolvedValueOnce(response({ analysisState: "FAILED", failureDetails: "Provider quota exhausted" }));
        const events = callbacks();
        const stream = analyseWithStream("short", events);
        stream.onerror();
        await vi.advanceTimersByTimeAsync(3_000);
        expect(events.onFailed).toHaveBeenCalledExactlyOnceWith({ message: "Provider quota exhausted" });
        expect(streams).toHaveLength(1);
    });
    it("cancels polling and ignores an in-flight result when the view closes", async () => {
        let finish;
        axios.get.mockImplementation(() => new Promise(resolve => { finish = resolve; }));
        const events = callbacks();
        const stream = analyseWithStream("short", events);
        stream.onerror();
        const signal = axios.get.mock.calls[0][1].signal;
        stream.close();
        finish(response({ analysisState: "ANALYSED", result: {} }));
        await vi.advanceTimersByTimeAsync(600_000);
        expect(signal.aborted).toBe(true);
        expect(events.onAggregationComplete).not.toHaveBeenCalled();
        expect(events.onFailed).not.toHaveBeenCalled();
        expect(axios.get).toHaveBeenCalledOnce();
    });
    it("closes a healthy stream on completion and ignores late browser errors", async () => {
        const events = callbacks();
        const stream = analyseWithStream("short", events);
        stream.emit("aggregation-complete", { contentScores: {} });
        stream.onerror();
        stream.emit("analysis-failed", { error: "late error" });
        await vi.advanceTimersByTimeAsync(600_000);
        expect(events.onAggregationComplete).toHaveBeenCalledOnce();
        expect(events.onFailed).not.toHaveBeenCalled();
        expect(axios.get).not.toHaveBeenCalled();
    });
    it("does not treat a previous snapshot as the result of a refreshed analysis", async () => {
        const requestedAt = "2026-10-27T10:00:00Z";
        axios.get.mockResolvedValueOnce(response({ analysisState: "ANALYSED", result: { analysedAt: "2026-10-26T10:00:00Z" } }))
            .mockResolvedValueOnce(response({ analysisState: "ANALYSED", result: { analysedAt: "2026-10-27T10:01:00Z" } }));
        const events = callbacks();
        const stream = analyseWithStream("short", events, true);
        stream.emit("analysis-started", { requestedAt });
        stream.onerror();
        await flush();
        expect(events.onAggregationComplete).not.toHaveBeenCalled();
        await vi.advanceTimersByTimeAsync(3_000);
        expect(events.onAggregationComplete).toHaveBeenCalledExactlyOnceWith({ analysedAt: "2026-10-27T10:01:00Z" });
        expect(streams).toHaveLength(1);
    });
    it("stops waiting when the server marks a worker interrupted", async () => {
        axios.get.mockResolvedValue(response({ analysisState: "INTERRUPTED" }));
        const events = callbacks();
        analyseWithStream("short", events).onerror();
        await flush();
        expect(events.onFailed.mock.calls[0][0].message).toContain("resume the saved provider job");
        expect(streams).toHaveLength(1);
    });
    it("bounds recovery even if the status request never returns", async () => {
        axios.get.mockImplementation(() => new Promise(() => {}));
        const events = callbacks();
        analyseWithStream("short", events).onerror();
        await vi.advanceTimersByTimeAsync(600_000);
        expect(events.onFailed).toHaveBeenCalledOnce();
        expect(axios.get.mock.calls[0][1].signal.aborted).toBe(true);
    });
});
