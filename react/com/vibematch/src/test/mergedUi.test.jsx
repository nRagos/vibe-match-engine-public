import { act, render, screen } from "@testing-library/react";
import { afterEach, expect, it, vi } from "vitest";
import { MemoryRouter } from "react-router-dom";
import LoadingPage from "../pages/LoadingPage";
import NotFoundPage from "../pages/NotFoundPage";
import CreatorProfilePage from "../pages/CreatorProfilePage";
import EmotionHeatmap from "../components/screen elements/EmotionHeatmap";
import { EMOTION_KEYS, EMOTION_COLOURS, EMPTY_EMOTIONS } from "../components/screen elements/emotionHeatmapConfig";
import { emotionGaps } from "../utils/matchExplanation";
import { applyTheme } from "../utils/theme";
import { fetchCreatorProfile, fetchCreatorEmotionHeatmap, fetchCreatorContent } from "../controllers/creatorController";

vi.mock("../controllers/creatorController", () => ({
    fetchCreatorProfile: vi.fn(), fetchCreatorEmotionHeatmap: vi.fn(), fetchCreatorContent: vi.fn(),
}));
vi.mock("../utils/exportCreators", () => ({
    exportProfileAsTxt: vi.fn(), exportProfileAsCsv: vi.fn(), exportProfileAsXlsx: vi.fn(),
}));

afterEach(() => {
    document.documentElement.removeAttribute("style");
    delete document.documentElement.dataset.theme;
    localStorage.removeItem("vibematch-theme");
});

it("keeps the loading and 404 artwork coloured after the eight-emotion merge", () => {
    const loader = render(<LoadingPage />);
    const bars = [...loader.container.querySelectorAll(".vibe-loader span")];
    expect(bars.length).toBeGreaterThan(0);
    expect(bars.every(bar => Object.values(EMOTION_COLOURS).includes(bar.style.getPropertyValue("--bar")))).toBe(true);
    loader.unmount();
    const page = render(<MemoryRouter><NotFoundPage /></MemoryRouter>);
    const petals = [...page.container.querySelectorAll("ellipse")];
    expect(petals).toHaveLength(8);
    expect(petals.every(petal => Object.values(EMOTION_COLOURS).includes(petal.getAttribute("fill")))).toBe(true);
    expect(petals.at(-1).getAttribute("transform")).toBe("rotate(315 80 80)");
});

it("keeps the new heatmap intensity scale responsive to themes and shows only canonical rows", () => {
    const heatmap = { isEmpty: () => false, overall: { joy: 60, excitement: 90 }, segments: [] };
    render(<EmotionHeatmap heatmap={heatmap} />);
    const cell = screen.getByTitle(/^JOY/);
    const originalColour = cell.style.backgroundColor;
    expect(screen.getByRole("img", { name: "colour scale from gray at 0 to red at 100" })).toBeTruthy();
    expect(screen.queryByTitle(/^EXCITEMENT/)).toBeNull();
    expect(EMOTION_KEYS.every(key => screen.getByTitle(new RegExp(`^${key.toUpperCase()}`)))).toBe(true);
    act(() => {
        document.documentElement.style.setProperty("--heatmap-cold", "#000000");
        document.documentElement.style.setProperty("--heatmap-hot", "#ffffff");
        applyTheme("merge-test");
    });
    expect(cell.style.backgroundColor).not.toBe(originalColour);
});

it("keeps missing and obsolete dimensions out of the new score explanations", () => {
    const gaps = emotionGaps({ joy: 80, trust: 60, fear: 0, excitement: 90 },
        { joy: 70, trust: null, fear: 0, excitement: 90 });
    expect(gaps).toEqual([
        { key: "joy", target: 80, measured: 70, gap: -10 },
        { key: "fear", target: 0, measured: 0, gap: 0 },
    ]);
});

it("keeps refreshed-history notices and the compact export toolbar on creator profiles", async () => {
    const creator = { id: "merge-creator", name: "Merge Creator", platforms: [], emotionalProfile: EMPTY_EMOTIONS,
        emotionRefreshRequired: true, awaitingRefreshCount: 3, previousEmotionalProfile: { joy: 35 } };
    fetchCreatorProfile.mockResolvedValue(creator);
    fetchCreatorEmotionHeatmap.mockResolvedValue(null);
    fetchCreatorContent.mockResolvedValue([]);
    render(<MemoryRouter initialEntries={[{ pathname: "/creatorprofile", state: { creator } }]}>
        <CreatorProfilePage />
    </MemoryRouter>);
    expect(await screen.findByText(/Refresh a video below to build the current eight-emotion profile/)).toBeTruthy();
    expect(screen.getByText(/3 videos await refresh/)).toBeTruthy();
    expect(screen.getByText(/Previous profile/)).toBeTruthy();
    for (const label of ["XLSX", "CSV", "TXT"]) expect(screen.getByRole("button", { name: label })).toBeTruthy();
});
