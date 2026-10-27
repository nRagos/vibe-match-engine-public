import { afterEach, beforeEach, expect, it, vi } from "vitest";
import { act, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import AnalyseCreatorPage from "../pages/AnalyseCreatorPage";
import { analyseWithStream, fetchCreators, syncYoutubeChannel } from "../controllers/youtubeController";

vi.mock("../controllers/youtubeController", () => ({
    analyseWithStream: vi.fn(), fetchCreators: vi.fn(), syncYoutubeChannel: vi.fn(),
    apiErrorMessage: (error, fallback) => error?.message || fallback,
}));

let streams;
const scores = { joy: .5, trust: .5, fear: .1, surprise: .1, sadness: .1, disgust: .1, anger: .1, anticipation: .5 };
const result = count => ({ contentScores: scores, creatorEmotionalProfile: scores, analysedContentCount: count });
beforeEach(() => {
    vi.clearAllMocks();
    streams = [];
    fetchCreators.mockResolvedValue([{ id: "creator", name: "Fixture Creator", youtubeHandle: "@fixture" }]);
    syncYoutubeChannel.mockResolvedValue({ shortCandidates: [
        { id: "old", title: "Older Short", watchUrl: "https://www.youtube.com/watch?v=old" },
        { id: "latest", title: "Latest Short", watchUrl: "https://www.youtube.com/watch?v=latest" },
    ] });
    analyseWithStream.mockImplementation((id, callbacks) => {
        const stream = { id, callbacks, close: vi.fn() };
        streams.push(stream);
        return stream;
    });
});
afterEach(() => { vi.clearAllMocks(); });
async function start() {
    render(<MemoryRouter><AnalyseCreatorPage /></MemoryRouter>);
    await screen.findByRole("option", { name: /Fixture Creator/ });
    fireEvent.change(screen.getByRole("combobox", { name: "CREATOR", exact: true }), { target: { value: "creator" } });
    fireEvent.click(screen.getByRole("button", { name: /ANALYSE CREATOR/ }));
    await waitFor(() => expect(streams).toHaveLength(1));
}

it("streams older Shorts visibly, recovers them, then displays the latest saved creator profile", async () => {
    await start();
    expect(streams[0].id).toBe("old");
    expect(screen.getByRole("heading", { name: "Older Short" })).toBeTruthy();
    expect(screen.getByRole("button", { name: "ANALYSING SHORT 1 OF 2..." }).disabled).toBe(true);
    act(() => streams[0].callbacks.onReconnecting());
    expect(screen.getByText(/Connection interrupted. Checking the saved analysis/)).toBeTruthy();
    await act(async () => streams[0].callbacks.onAggregationComplete(result(1)));
    expect(streams).toHaveLength(2);
    expect(streams[1].id).toBe("latest");
    expect(screen.queryByText(/Connection interrupted/)).toBeNull();
    expect(screen.queryByRole("heading", { name: "Latest content analysis" })).toBeNull();
    expect(screen.getByRole("button", { name: "ANALYSING SHORT 2 OF 2..." })).toBeTruthy();
    await act(async () => streams[1].callbacks.onAggregationComplete(result(2)));
    expect(screen.getByRole("heading", { name: "Latest Short" })).toBeTruthy();
    expect(screen.getByRole("heading", { name: "2 analysed content items" })).toBeTruthy();
    expect(screen.getByRole("heading", { name: "Latest content analysis" })).toBeTruthy();
    expect(syncYoutubeChannel).toHaveBeenCalledOnce();
});
it("retries saved candidates without spending another YouTube channel scan", async () => {
    await start();
    await act(async () => streams[0].callbacks.onFailed({ error: "Provider temporarily unavailable" }));
    expect(screen.getByText("Provider temporarily unavailable")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: /RETRY SHORT ANALYSES/i }));
    await waitFor(() => expect(streams).toHaveLength(2));
    expect(streams[1].id).toBe("old");
    expect(syncYoutubeChannel).toHaveBeenCalledOnce();
});
