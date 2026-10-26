import { useState } from "react";
import { act, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { MemoryRouter, useLocation } from "react-router-dom";
import CampaignEmotionEditor from "../components/CampaignEmotionEditor";
import CampaignEmotionReview from "../components/CampaignEmotionReview";
import { CampaignCard } from "../components/screen elements/Card";
import ViewCampaignsPage from "../pages/ViewCampaignsPage";
import CreatorShortlistPage from "../pages/CreatorShortlistPage";
import { EMPTY_EMOTIONS, EMOTION_KEYS } from "../components/screen elements/emotionHeatmapConfig";
import { acceptCampaignSuggestion } from "../utils/explainability";
import { suggestionResponse, explanation } from "./explainabilityFixtures";
import { fetchCampaigns, fetchCreatorsForCampaign, filterCreatorsForCampaign, runMatchingForCampaign, reviewCampaignEmotions, suggestVibeWeights } from "../controllers/campaignController";

vi.mock("../controllers/campaignController", () => ({ fetchCampaigns: vi.fn(), deleteCampaign: vi.fn(), fetchCreatorsForCampaign: vi.fn(),
    filterCreatorsForCampaign: vi.fn(), runMatchingForCampaign: vi.fn(), reviewCampaignEmotions: vi.fn(), suggestVibeWeights: vi.fn() }));
vi.mock("../utils/exportCreators", () => ({ exportAsTxt: vi.fn(), exportAsCsv: vi.fn(), exportAsXlsx: vi.fn(), exportAsPdf: vi.fn() }));

const original = { ...EMPTY_EMOTIONS, joy: 75.25, trust: 40, anticipation: 10 };
const campaign = { id: "editable", campaignName: "Summer", description: "A cheerful beach campaign", brand: "Brand", launchDate: "2026-11-01",
    status: "REVIEWING", emotionalProfile: original, emotionReviewRequired: false, vibeThreshold: 70, creatorCount: 10, platforms: ["YouTube"], keywords: ["summer"],
    campaignSuggestion: acceptCampaignSuggestion(suggestionResponse(), "A cheerful beach campaign") };
const updated = { ...campaign, emotionalProfile: { ...original, joy: 80.125 }, status: "APPROVED", creatorCount: 0 };
const creators = Array.from({ length: 10 }, (_, index) => ({ id: `creator-${index}`, name: `Creator ${index + 1}`, platforms: [],
    vibeMatchScore: 87, hasEmotionalProfile: true, emotionalProfile: explanation.creatorStrengths, matchExplanation: explanation }));
const deferred = () => { let resolve, reject; const promise = new Promise((yes, no) => { resolve = yes; reject = no; }); return { promise, resolve, reject }; };

beforeEach(() => {
    vi.resetAllMocks();
    fetchCampaigns.mockResolvedValue({ campaigns: [campaign], totalPages: 1, totalElements: 1 });
    fetchCreatorsForCampaign.mockResolvedValue(creators);
    filterCreatorsForCampaign.mockResolvedValue({ matchCount: 10, activeDimensions: ["CONTENT_CATEGORY", "FOLLOWER_RANGE"] });
    runMatchingForCampaign.mockResolvedValue(creators);
    reviewCampaignEmotions.mockResolvedValue(updated);
});

function EditorHarness({ onSaved = vi.fn() }) {
    const [open, setOpen] = useState(false);
    return <><button onClick={() => setOpen(true)}>Edit campaign</button>
        {open && <CampaignEmotionEditor campaign={campaign} onSaved={onSaved} onClose={() => setOpen(false)} />}</>;
}
function LocationState() {
    const location = useLocation();
    return <pre data-testid="location-state">{JSON.stringify({ pathname: location.pathname, state: location.state })}</pre>;
}
function renderShortlist(value = campaign) {
    render(<MemoryRouter initialEntries={[{ pathname: "/creatorshortlist", state: { campaign: value } }]}><CreatorShortlistPage /><LocationState /></MemoryRouter>);
}
async function openEditor() {
    const opener = screen.getByRole("button", { name: "Edit campaign" });
    opener.focus(); fireEvent.click(opener);
    return screen.findByRole("dialog");
}

describe("shared campaign emotion editor", () => {
    it("loads decimals, synchronises wheel and numeric inputs, and saves only on request", async () => {
        const saved = vi.fn(); render(<EditorHarness onSaved={saved} />); await openEditor();
        expect(screen.getByRole("spinbutton", { name: "Joy strength" }).value).toBe("75.25");
        expect(screen.getByRole("slider", { name: "Joy" }).getAttribute("aria-valuenow")).toBe("75.25");
        expect(screen.getByRole("button", { name: "Save changes" }).disabled).toBe(true);
        fireEvent.change(screen.getByRole("spinbutton", { name: "Joy strength" }), { target: { value: "80.125" } });
        expect(screen.getByRole("slider", { name: "Joy" }).getAttribute("aria-valuenow")).toBe("80.125");
        fireEvent.keyDown(screen.getByRole("slider", { name: "Trust" }), { key: "ArrowUp" });
        expect(screen.getByRole("spinbutton", { name: "Trust strength" }).value).toBe("41");
        expect(reviewCampaignEmotions).not.toHaveBeenCalled();
        fireEvent.click(screen.getByRole("button", { name: "Save changes" }));
        await waitFor(() => expect(saved).toHaveBeenCalledWith(updated, { emotionsChanged: true }));
        expect(reviewCampaignEmotions).toHaveBeenCalledWith(campaign.id, { ...original, joy: 80.125, trust: 41 }, null);
        expect(screen.queryByRole("dialog")).toBeNull();
    });

    it("keeps matches unchanged when edits are reverted before saving", async () => {
        render(<EditorHarness />); await openEditor();
        const input = screen.getByRole("spinbutton", { name: "Joy strength" });
        fireEvent.change(input, { target: { value: "80" } });
        fireEvent.change(input, { target: { value: "75.25" } });
        expect(screen.getByRole("button", { name: "Save changes" }).disabled).toBe(true);
        fireEvent.click(screen.getByRole("button", { name: "Cancel" }));
        expect(screen.queryByRole("dialog")).toBeNull(); expect(reviewCampaignEmotions).not.toHaveBeenCalled();
    });

    it("guards dirty cancellation and starts from saved values when reopened", async () => {
        render(<EditorHarness />); await openEditor();
        fireEvent.change(screen.getByRole("spinbutton", { name: "Joy strength" }), { target: { value: "90" } });
        fireEvent.click(screen.getByRole("button", { name: "Cancel" }));
        expect(screen.getByText("Discard your unsaved emotion changes?")).toBeTruthy();
        expect(document.activeElement).toBe(screen.getByRole("button", { name: "Keep editing" }));
        fireEvent.click(screen.getByRole("button", { name: "Keep editing" }));
        expect(screen.getByRole("spinbutton", { name: "Joy strength" }).value).toBe("90");
        fireEvent.keyDown(screen.getByRole("dialog"), { key: "Escape" });
        fireEvent.click(screen.getByRole("button", { name: "Discard changes" }));
        expect(screen.queryByRole("dialog")).toBeNull();
        expect(document.activeElement).toBe(screen.getByRole("button", { name: "Edit campaign" }));
        await openEditor();
        expect(screen.getByRole("spinbutton", { name: "Joy strength" }).value).toBe("75.25");
        expect(reviewCampaignEmotions).not.toHaveBeenCalled();
    });

    it.each(["", "-1", "100.01"])("rejects invalid numeric input %j", async value => {
        render(<EditorHarness />); await openEditor();
        fireEvent.change(screen.getByRole("spinbutton", { name: "Joy strength" }), { target: { value } });
        expect(screen.getByRole("button", { name: "Save changes" }).disabled).toBe(true);
        expect(screen.getByRole("alert").textContent).toContain("Set every emotion");
        expect(reviewCampaignEmotions).not.toHaveBeenCalled();
    });

    it("rejects all zeroes and accepts independent strengths at both boundaries", async () => {
        render(<EditorHarness />); await openEditor();
        for (const key of EMOTION_KEYS) fireEvent.change(screen.getByRole("spinbutton", { name: new RegExp(`^${key} strength$`, "i") }), { target: { value: "0" } });
        expect(screen.getByRole("button", { name: "Save changes" }).disabled).toBe(true);
        fireEvent.change(screen.getByRole("spinbutton", { name: "Joy strength" }), { target: { value: "100" } });
        fireEvent.change(screen.getByRole("spinbutton", { name: "Trust strength" }), { target: { value: "100" } });
        expect(screen.getByRole("button", { name: "Save changes" }).disabled).toBe(false);
        expect(screen.getByRole("slider", { name: "Fear" }).getAttribute("aria-valuenow")).toBe("0");
    });

    it("blocks duplicate saves and dismissal while saving", async () => {
        const request = deferred(); reviewCampaignEmotions.mockReturnValueOnce(request.promise);
        render(<EditorHarness />); await openEditor();
        fireEvent.change(screen.getByRole("spinbutton", { name: "Joy strength" }), { target: { value: "80.125" } });
        fireEvent.click(screen.getByRole("button", { name: "Save changes" }));
        fireEvent.submit(screen.getByRole("button", { name: "Saving…" }).closest("form"));
        expect(reviewCampaignEmotions).toHaveBeenCalledOnce();
        expect(screen.getByRole("button", { name: "Close" }).disabled).toBe(true);
        expect(screen.getByRole("button", { name: "Cancel" }).disabled).toBe(true);
        fireEvent.keyDown(screen.getByRole("dialog"), { key: "Escape" }); fireEvent.click(screen.getByRole("dialog"));
        expect(screen.getByRole("dialog")).toBeTruthy();
        await act(async () => request.resolve(updated));
        expect(screen.queryByRole("dialog")).toBeNull();
    });

    it("keeps the draft and dialog available after save failure", async () => {
        reviewCampaignEmotions.mockRejectedValueOnce({ response: { status: 409, data: { error: "Campaign is read-only" } } });
        render(<EditorHarness />); await openEditor();
        fireEvent.change(screen.getByRole("spinbutton", { name: "Joy strength" }), { target: { value: "88.5" } });
        fireEvent.click(screen.getByRole("button", { name: "Save changes" }));
        expect(await screen.findByText("Campaign is read-only")).toBeTruthy();
        expect(screen.getByRole("spinbutton", { name: "Joy strength" }).value).toBe("88.5");
        expect(screen.getByRole("button", { name: "Close" }).disabled).toBe(false);
    });

    it("previews a replacement suggestion and saves it with manual adjustments", async () => {
        suggestVibeWeights.mockResolvedValueOnce(suggestionResponse({ ...original, joy: 90 }));
        render(<EditorHarness />); await openEditor();
        fireEvent.click(screen.getByRole("button", { name: "Suggest from campaign brief" }));
        await waitFor(() => expect(screen.getByRole("spinbutton", { name: "Joy strength" }).value).toBe("90"));
        expect(reviewCampaignEmotions).not.toHaveBeenCalled();
        fireEvent.change(screen.getByRole("spinbutton", { name: "Joy strength" }), { target: { value: "95" } });
        expect(screen.getAllByText(/Adjusted by you · now 95%/).length).toBeGreaterThan(0);
        fireEvent.click(screen.getByRole("button", { name: "Save changes" }));
        await waitFor(() => expect(reviewCampaignEmotions).toHaveBeenCalledOnce());
        expect(reviewCampaignEmotions.mock.lastCall[1].joy).toBe(95);
        expect(reviewCampaignEmotions.mock.lastCall[2].emotionalProfile.joy).toBe(90);
    });

    it("recognises suggestion-only saves without requesting matching", async () => {
        const saved = vi.fn(); suggestVibeWeights.mockResolvedValueOnce(suggestionResponse(original));
        reviewCampaignEmotions.mockResolvedValueOnce(campaign);
        render(<EditorHarness onSaved={saved} />); await openEditor();
        fireEvent.click(screen.getByRole("button", { name: "Suggest from campaign brief" }));
        await waitFor(() => expect(screen.getByRole("button", { name: "Save changes" }).disabled).toBe(false));
        fireEvent.click(screen.getByRole("button", { name: "Save changes" }));
        await waitFor(() => expect(saved).toHaveBeenCalledWith(campaign, { emotionsChanged: false }));
        expect(runMatchingForCampaign).not.toHaveBeenCalled();
    });

    it("ignores suggestions arriving after cancellation and reopening", async () => {
        const request = deferred(); suggestVibeWeights.mockReturnValueOnce(request.promise);
        render(<EditorHarness />); await openEditor();
        fireEvent.click(screen.getByRole("button", { name: "Suggest from campaign brief" }));
        fireEvent.click(screen.getByRole("button", { name: "Cancel" }));
        expect(screen.queryByRole("dialog")).toBeNull();
        await openEditor(); await act(async () => request.resolve(suggestionResponse({ ...original, joy: 99 })));
        expect(screen.getByRole("spinbutton", { name: "Joy strength" }).value).toBe("75.25");
        expect(reviewCampaignEmotions).not.toHaveBeenCalled();
    });

    it.each(["failure", "rejection", "incomplete"])("preserves manual changes and the original rationale after suggestion %s", async kind => {
        if (kind === "failure") suggestVibeWeights.mockRejectedValueOnce(new Error("Provider unavailable"));
        else suggestVibeWeights.mockResolvedValueOnce(kind === "rejection" ? { usable: false, rejectionReason: "Describe a mood" } : { ...suggestionResponse(), rationales: {} });
        render(<EditorHarness />); await openEditor();
        fireEvent.change(screen.getByRole("spinbutton", { name: "Joy strength" }), { target: { value: "86" } });
        fireEvent.click(screen.getByRole("button", { name: "Suggest from campaign brief" }));
        await screen.findByRole("alert");
        expect(screen.getByRole("spinbutton", { name: "Joy strength" }).value).toBe("86");
        expect(screen.getByText("Joyful reassurance")).toBeTruthy();
    });

    it("allows unchanged required legacy reviews", async () => {
        const saved = vi.fn();
        render(<CampaignEmotionReview campaign={{ ...campaign, status: "APPROVED", emotionReviewRequired: true }} onSaved={saved} />);
        fireEvent.click(screen.getByRole("button", { name: "Confirm strengths & continue" }));
        await waitFor(() => expect(saved).toHaveBeenCalledWith(updated, { emotionsChanged: true }));
    });
});

describe("campaign entry points and result freshness", () => {
    it("opens editing from a card without navigating and keeps the campaign list search and page", async () => {
        fetchCampaigns.mockResolvedValue({ campaigns: [campaign], totalPages: 3, totalElements: 31 });
        render(<MemoryRouter initialEntries={["/viewcampaigns"]}><ViewCampaignsPage /><LocationState /></MemoryRouter>);
        fireEvent.change(await screen.findByRole("searchbox"), { target: { value: "summer" } });
        await waitFor(() => expect(fetchCampaigns.mock.lastCall).toEqual([0, 15, "summer"]));
        await waitFor(() => expect(screen.getByLabelText("next page").disabled).toBe(false));
        fireEvent.click(screen.getByLabelText("next page"));
        await screen.findByText("PAGE 2 OF 3");
        fireEvent.click(await screen.findByRole("button", { name: "Edit emotions" }));
        expect(JSON.parse(screen.getByTestId("location-state").textContent).pathname).toBe("/viewcampaigns");
        fireEvent.change(screen.getByRole("spinbutton", { name: "Joy strength" }), { target: { value: "80.125" } });
        fetchCampaigns.mockResolvedValue({ campaigns: [updated], totalPages: 3, totalElements: 31 });
        fireEvent.click(screen.getByRole("button", { name: "Save changes" }));
        expect(await screen.findByText(/Campaign emotions saved/)).toBeTruthy();
        expect(screen.queryByRole("dialog")).toBeNull();
        expect(runMatchingForCampaign).not.toHaveBeenCalled();
        await waitFor(() => expect(fetchCampaigns.mock.lastCall).toEqual([1, 15, "summer"]));
        fireEvent.click(screen.getByRole("button", { name: "Open shortlist" }));
        const location = JSON.parse(screen.getByTestId("location-state").textContent);
        expect(location.state.campaign.emotionalProfile.joy).toBe(80.125); expect(location.state.emotionsUpdated).toBe(true);
    });

    it("clears old cards, exports, and pagination while preserving selected filters", async () => {
        renderShortlist(); await screen.findByText("Creator 1");
        fireEvent.click(screen.getByRole("button", { name: "FOLLOWER RANGE" }));
        await waitFor(() => expect(filterCreatorsForCampaign).toHaveBeenCalledWith(campaign.id, ["CONTENT_CATEGORY"]));
        fireEvent.click(screen.getByRole("button", { name: "Edit emotions" }));
        fireEvent.change(screen.getByRole("spinbutton", { name: "Joy strength" }), { target: { value: "80.125" } });
        fireEvent.click(screen.getByRole("button", { name: "Save changes" }));
        expect(await screen.findByText("Campaign emotions updated. Run matching to refresh your shortlist.")).toBeTruthy();
        expect(screen.queryByText("Creator 1")).toBeNull(); expect(screen.queryByRole("button", { name: "PDF report" })).toBeNull();
        expect(screen.queryByLabelText("next page")).toBeNull(); expect(runMatchingForCampaign).not.toHaveBeenCalled();
        await waitFor(() => expect(JSON.parse(screen.getByTestId("location-state").textContent).state.campaign.emotionalProfile.joy).toBe(80.125));
        fireEvent.click(screen.getByRole("button", { name: /RUN MATCHING/ }));
        await waitFor(() => expect(runMatchingForCampaign).toHaveBeenCalledOnce());
        expect(filterCreatorsForCampaign.mock.lastCall).toEqual([campaign.id, ["CONTENT_CATEGORY"]]);
        expect(await screen.findByText("Creator 1")).toBeTruthy();
        expect(screen.queryByText("Campaign emotions updated. Run matching to refresh your shortlist.")).toBeNull();
    });

    it.each(["success", "failure"])("ignores an old stored-score %s response arriving after an emotion save", async outcome => {
        renderShortlist(); await screen.findByText("Creator 1");
        const request = deferred(); fetchCreatorsForCampaign.mockReturnValueOnce(request.promise);
        fireEvent.click(screen.getByRole("button", { name: /SHOW CREATORS/ }));
        fireEvent.click(screen.getByRole("button", { name: "Edit emotions" }));
        fireEvent.change(screen.getByRole("spinbutton", { name: "Joy strength" }), { target: { value: "80.125" } });
        fireEvent.click(screen.getByRole("button", { name: "Save changes" }));
        await screen.findByText("Campaign emotions updated. Run matching to refresh your shortlist.");
        await act(async () => outcome === "success" ? request.resolve(creators) : request.reject(new Error("Old request failed")));
        expect(screen.queryByText("Creator 1")).toBeNull();
        expect(screen.queryByText("Could not load this campaign's creators.")).toBeNull();
    });

    it("preserves the displayed shortlist on a suggestion-only save", async () => {
        suggestVibeWeights.mockResolvedValueOnce(suggestionResponse(original)); reviewCampaignEmotions.mockResolvedValueOnce(campaign);
        renderShortlist(); await screen.findByText("Creator 1");
        fireEvent.click(screen.getByRole("button", { name: "Edit emotions" }));
        fireEvent.click(screen.getByRole("button", { name: "Suggest from campaign brief" }));
        await waitFor(() => expect(screen.getByRole("button", { name: "Save changes" }).disabled).toBe(false));
        fireEvent.click(screen.getByRole("button", { name: "Save changes" }));
        await waitFor(() => expect(screen.queryByRole("dialog")).toBeNull());
        expect(screen.getByText("Creator 1")).toBeTruthy(); expect(screen.getByRole("button", { name: "PDF report" })).toBeTruthy();
        expect(screen.queryByText("Campaign emotions updated. Run matching to refresh your shortlist.")).toBeNull();
    });

    it.each(["success", "failure"])("ignores an old filter %s after saving new emotions", async outcome => {
        renderShortlist(); await screen.findByText("Creator 1");
        const request = deferred(); filterCreatorsForCampaign.mockReturnValueOnce(request.promise);
        fireEvent.click(screen.getByRole("button", { name: "FOLLOWER RANGE" }));
        fireEvent.click(screen.getByRole("button", { name: "Edit emotions" }));
        fireEvent.change(screen.getByRole("spinbutton", { name: "Joy strength" }), { target: { value: "80.125" } });
        fireEvent.click(screen.getByRole("button", { name: "Save changes" }));
        await screen.findByText("Campaign emotions updated. Run matching to refresh your shortlist.");
        await act(async () => outcome === "success" ? request.resolve({ matchCount: 999 }) : request.reject(new Error("Old filter failed")));
        expect(screen.queryByText("999")).toBeNull();
        expect(screen.queryByText("Could not filter creators for this campaign.")).toBeNull();
        expect(screen.getByRole("button", { name: /RUN MATCHING/ }).disabled).toBe(false);
    });

    it.each(["PENDING_APPROVAL", "MATCHING", "FINALISED", "ARCHIVED"])("keeps %s campaign cards read-only", status => {
        render(<CampaignCard {...campaign} status={status} onEditEmotions={vi.fn()} />);
        expect(screen.queryByRole("button", { name: "Edit emotions" })).toBeNull();
        expect(screen.getByText(/read-only/)).toBeTruthy();
    });

    it("keeps the shortlist editor disabled while a matching request runs", async () => {
        const request = deferred(); runMatchingForCampaign.mockReturnValueOnce(request.promise);
        renderShortlist(); await screen.findByText("Creator 1");
        fireEvent.click(screen.getByRole("button", { name: /RE-RUN MATCHING/ }));
        await waitFor(() => expect(runMatchingForCampaign).toHaveBeenCalledOnce());
        expect(screen.getByRole("button", { name: "Edit emotions" }).disabled).toBe(true);
        expect(screen.getByRole("button", { name: "FOLLOWER RANGE" }).disabled).toBe(true);
        await act(async () => request.resolve(creators));
        expect(screen.getByRole("button", { name: "Edit emotions" }).disabled).toBe(false);
    });
});
