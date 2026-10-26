import { useState } from "react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { act, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import CampaignRationale from "../components/CampaignRationale";
import CampaignEmotionReview from "../components/CampaignEmotionReview";
import EvidenceCoverage, { EvidenceCoverageDetails } from "../components/EvidenceCoverage";
import { CreatorCard } from "../components/screen elements/Card";
import StepTwo from "../pages/StepTwo";
import CreatorProfilePage from "../pages/CreatorProfilePage";

describe("merged text-source provenance", () => {
    it("labels transcript evidence without claiming it came from a generated summary", () => {
        render(<EvidenceCoverageDetails coverage={{ contributingVideoCount: 2, sourceVideoCounts: { imentivText: 2 }, sourceInputKinds: { imentivText: ["TRANSCRIPT"] } }} />);
        expect(screen.getByText(/spoken transcript/)).toBeTruthy();
        expect(screen.queryByText(/This text source depends on the video interpretation/)).toBeNull();
    });
    it("retains both inputs when the saved profile combines transcripts and summaries", () => {
        render(<EvidenceCoverageDetails coverage={{ contributingVideoCount: 2, sourceVideoCounts: { imentivText: 2 }, sourceInputKinds: { imentivText: ["TRANSCRIPT", "GEMINI_SUMMARY"] } }} />);
        expect(screen.getByText(/video transcripts and Gemini-generated summaries/)).toBeTruthy();
    });
});
import { EMPTY_EMOTIONS } from "../components/screen elements/emotionHeatmapConfig";
import { emotionGaps, plainSummary, strengths } from "../utils/matchExplanation";
import { acceptCampaignSuggestion, formatAnalysisTime } from "../utils/explainability";
import { CreatorProfileDTO } from "../dto/CreatorProfileDTO";
import { CreateCampaignDTO } from "../dto/CreateCampaignDTO";
import { CampaignResponseDTO } from "../dto/CampaignResponseDTO";
import { suggestVibeWeights, reviewCampaignEmotions, fetchCreatorsForCampaign } from "../controllers/campaignController";
import { fetchCreatorProfile, fetchCreatorEmotionHeatmap, fetchCreatorContent } from "../controllers/creatorController";
import { coverage, explanation, suggestionResponse } from "./explainabilityFixtures";

vi.mock("../controllers/campaignController", () => ({ suggestVibeWeights: vi.fn(), reviewCampaignEmotions: vi.fn(), fetchCreatorsForCampaign: vi.fn() }));
vi.mock("../controllers/creatorController", () => ({ fetchCreatorProfile: vi.fn(), fetchCreatorEmotionHeatmap: vi.fn(), fetchCreatorContent: vi.fn() }));
vi.mock("../utils/exportCreators", () => ({ exportProfileAsTxt: vi.fn(), exportProfileAsCsv: vi.fn(), exportProfileAsXlsx: vi.fn() }));
afterEach(() => vi.resetAllMocks());

const brief = "A cheerful beach campaign";
const accepted = () => acceptCampaignSuggestion(suggestionResponse(), brief);
const creator = { id: "creator", name: "Test Creator", platforms: [], hasEmotionalProfile: true,
    emotionalProfile: explanation.creatorStrengths, vibeMatchScore: 87.43, matchExplanation: explanation, evidenceCoverage: coverage };

function CampaignForm() {
    const [form, setForm] = useState({ ...EMPTY_EMOTIONS, description: brief, vibeThreshold: 70 });
    return <><StepTwo formData={form} setFormData={setForm} onSubmit={vi.fn()} onBack={vi.fn()} />
        <output data-testid="campaign-form">{JSON.stringify(new CreateCampaignDTO(form))}</output></>;
}

describe("faithful score explanations", () => {
    it("preserves decimals and ranks the two largest directional gaps", () => {
        const gaps = emotionGaps({ ...EMPTY_EMOTIONS, joy: 80, trust: 70 }, { ...EMPTY_EMOTIONS, joy: 76.25, trust: 20, anger: 30 });
        expect(gaps.find(row => row.key === "joy").gap).toBe(-3.75);
        const summary = plainSummary(gaps);
        expect(summary).toContain("trust is 50 points below");
        expect(summary).toContain("anger is 30 points above");
        expect(summary.indexOf("trust is")).toBeLessThan(summary.indexOf("anger is"));
    });
    it("prioritises prominent targets and retains matching low targets", () => {
        const gaps = emotionGaps(explanation.campaignStrengths, explanation.creatorStrengths);
        expect(strengths(gaps).map(row => row.key)).toEqual(["joy", "trust"]);
        const low = emotionGaps(EMPTY_EMOTIONS, { ...EMPTY_EMOTIONS, joy: 80 });
        expect(plainSummary(low)).toContain("the low trust target");
    });
    it("describes a close match across exactly eight dimensions, including the ten-point boundary", () => {
        expect(plainSummary(emotionGaps(EMPTY_EMOTIONS, { ...EMPTY_EMOTIONS, joy: 10 }))).toContain("all eight emotions");
        expect(plainSummary([])).toContain("not recorded");
        expect(plainSummary(emotionGaps({ joy: 80 }, { joy: 80 }))).not.toContain("all eight");
    });
    it("shows evidence and all eight labelled comparisons without navigating the card", () => {
        const navigate = vi.fn();
        render(<CreatorCard creator={creator} threshold={70} onClick={navigate} />);
        expect(screen.getByText("Emotional alignment")).toBeTruthy();
        expect(screen.getByText(/12 videos · Last analysed/)).toBeTruthy();
        const disclosure = screen.getByText("Why this score?");
        fireEvent.click(disclosure);
        expect(disclosure.closest("details").open).toBe(true);
        expect(navigate).not.toHaveBeenCalled();
        expect(screen.getByRole("table")).toBeTruthy();
        expect(screen.getAllByRole("row")).toHaveLength(9);
        expect(screen.getByText("Creator 76.3%")).toBeTruthy();
        expect(screen.getByText("Voice analysis available for 9 of 12 videos.")).toBeTruthy();
        expect(screen.getByText(/depends on the video interpretation/)).toBeTruthy();
        expect(screen.getByText(/A measured strength of zero/)).toBeTruthy();
        fireEvent.click(screen.getByText("Test Creator"));
        expect(navigate).toHaveBeenCalledOnce();
    });
    it("uses actual score precision to qualify and explains absent historical metadata", () => {
        render(<CreatorCard creator={{ ...creator, vibeMatchScore: 69.9, matchExplanation: null }} threshold={70} />);
        expect(screen.getByText("match").closest("span").className).toContain("score-badge--meh");
        expect(screen.getByText(/A detailed explanation was not recorded/)).toBeTruthy();
        expect(screen.queryByText("Why this score?")).toBeNull();
    });
    it("handles unavailable evidence and invalid dates without implying zero videos", () => {
        render(<EvidenceCoverage coverage={null} />);
        expect(screen.getByText(/coverage was not recorded/)).toBeTruthy();
        expect(formatAnalysisTime("invalid")).toBe("time not recorded");
        expect(formatAnalysisTime(coverage.lastAnalysedAt)).toMatch(/2026/);
    });
});

describe("saved campaign rationale", () => {
    it("shows original reasons, manual changes, inference, and an earlier brief", () => {
        render(<CampaignRationale suggestion={accepted()} currentStrengths={{ ...EMPTY_EMOTIONS, joy: 90 }} brief="A new brief" />);
        expect(screen.getByRole("heading", { name: "Why these emotion strengths?" })).toBeTruthy();
        expect(screen.getAllByText(/Adjusted by you · now 90%/)).toHaveLength(2);
        expect(screen.getByText(/This suggestion is based on an earlier brief/)).toBeTruthy();
        fireEvent.click(screen.getByText("Reasons for all eight emotions"));
        expect(screen.getByText("Reasons for all eight emotions").closest("details").open).toBe(true);
        expect(screen.getAllByText(/follows the campaign context/)).toHaveLength(11);
    });
    it("distinguishes manual campaigns from older campaigns", () => {
        const view = render(<CampaignRationale suggestion={null} />);
        expect(screen.getByText(/No suggestion rationale was recorded/)).toBeTruthy();
        view.rerender(<CampaignRationale suggestion={{ origin: "MANUAL" }} />);
        expect(screen.getByText("Emotion strengths set manually.")).toBeTruthy();
    });
    it("preserves the accepted suggestion when strengths are edited and serialised", async () => {
        suggestVibeWeights.mockResolvedValueOnce(suggestionResponse());
        render(<CampaignForm />);
        fireEvent.click(screen.getByRole("button", { name: "SUGGEST WEIGHTS" }));
        await screen.findByRole("heading", { name: "Why these emotion strengths?" });
        fireEvent.keyDown(screen.getByRole("slider", { name: "Joy" }), { key: "End" });
        const payload = JSON.parse(screen.getByTestId("campaign-form").textContent);
        expect(payload.emotionalProfile.joy).toBe(100);
        expect(payload.campaignSuggestion.emotionalProfile.joy).toBe(75);
        expect(new CampaignResponseDTO({ campaignSuggestion: payload.campaignSuggestion }).campaignSuggestion).toEqual(payload.campaignSuggestion);
    });
    it.each(["failure", "rejected", "incomplete"])("keeps the accepted strengths and rationale after a %s response", async kind => {
        suggestVibeWeights.mockResolvedValueOnce(suggestionResponse());
        render(<CampaignForm />);
        fireEvent.click(screen.getByRole("button", { name: "SUGGEST WEIGHTS" }));
        await screen.findByRole("heading", { name: "Why these emotion strengths?" });
        if (kind === "failure") suggestVibeWeights.mockRejectedValueOnce(new Error("Provider unavailable"));
        else suggestVibeWeights.mockResolvedValueOnce(kind === "rejected" ? { usable: false, rejectionReason: "Describe a mood" } : { ...suggestionResponse(), rationales: {} });
        fireEvent.click(screen.getByRole("button", { name: "SUGGEST WEIGHTS" }));
        await waitFor(() => expect(screen.getByRole("button", { name: "SUGGEST WEIGHTS" }).disabled).toBe(false));
        expect(screen.getByRole("slider", { name: "Joy" }).getAttribute("aria-valuenow")).toBe("75");
        expect(JSON.parse(screen.getByTestId("campaign-form").textContent).campaignSuggestion.summary).toBe("Joyful reassurance");
    });
    it("retains rationale when the brief changes and saves it through campaign review", async () => {
        suggestVibeWeights.mockResolvedValueOnce(suggestionResponse());
        const view = render(<CampaignForm />);
        fireEvent.click(screen.getByRole("button", { name: "SUGGEST WEIGHTS" }));
        await screen.findByRole("heading", { name: "Why these emotion strengths?" });
        fireEvent.change(screen.getByRole("textbox"), { target: { value: "A different tone" } });
        expect(screen.getByText(/This suggestion is based on an earlier brief/)).toBeTruthy();
        const payload = JSON.parse(screen.getByTestId("campaign-form").textContent);
        expect(payload.campaignSuggestion.currentBrief).toBe("A different tone");
        expect(payload.campaignSuggestion.brief).toBe(brief);
        view.unmount();
        const saved = vi.fn();
        reviewCampaignEmotions.mockResolvedValueOnce({ id: "campaign" });
        render(<CampaignEmotionReview campaign={{ id: "campaign", status: "APPROVED", emotionalProfile: EMPTY_EMOTIONS, campaignSuggestion: accepted() }} onSaved={saved} />);
        fireEvent.keyDown(screen.getByRole("slider", { name: "Joy" }), { key: "End" });
        fireEvent.click(screen.getByRole("button", { name: "Confirm strengths & continue" }));
        await waitFor(() => expect(saved).toHaveBeenCalledOnce());
        expect(reviewCampaignEmotions.mock.lastCall[1].joy).toBe(100);
        expect(reviewCampaignEmotions.mock.lastCall[2]).toBeNull(); // Existing rationale is preserved on the server.
    });
});

describe("keyboard disclosure", () => {
    it("lets the rationale disclosure handle Enter without creating the campaign", () => {
        const submit = vi.fn();
        render(<StepTwo formData={{ ...EMPTY_EMOTIONS, joy: 80, campaignSuggestion: accepted(), vibeThreshold: 70 }} setFormData={vi.fn()} onSubmit={submit} onBack={vi.fn()} />);
        fireEvent.keyDown(screen.getByText("Reasons for all eight emotions"), { key: "Enter" });
        expect(submit).not.toHaveBeenCalled();
    });
});

describe("fresh campaign score context", () => {
    function renderProfile(matches, profile = creator) {
        fetchCreatorProfile.mockResolvedValue(profile);
        fetchCreatorEmotionHeatmap.mockResolvedValue(null);
        fetchCreatorContent.mockResolvedValue([]);
        fetchCreatorsForCampaign.mockResolvedValue(matches);
        render(<MemoryRouter initialEntries={[{ pathname: "/creatorprofile", state: { creator, campaign: { id: "campaign", campaignName: "Beach", vibeThreshold: 70 } } }]}>
            <CreatorProfilePage />
        </MemoryRouter>);
    }
    it("uses verified score inputs and keeps its evidence separate from the current profile", async () => {
        renderProfile([creator], { ...creator, emotionalProfile: { ...EMPTY_EMOTIONS, joy: 99 }, evidenceCoverage: { ...coverage, contributingVideoCount: 13 } });
        await screen.findByLabelText("Vibe match explanation");
        const score = screen.getByLabelText("Vibe match explanation");
        expect(within(score).getByText(/12 videos · Last analysed/)).toBeTruthy();
        expect(within(score).getByText("Creator 76.3%")).toBeTruthy();
        expect(within(screen.getByLabelText("Current profile evidence coverage")).getByText(/13 videos · Last analysed/)).toBeTruthy();
        expect(new CreatorProfileDTO(creator).matchExplanation).toEqual(explanation);
    });
    it("hides invalidated results and rechecks after analysis updates", async () => {
        renderProfile([creator]);
        await screen.findByLabelText("Vibe match explanation");
        fetchCreatorsForCampaign.mockResolvedValueOnce([]);
        await act(async () => window.dispatchEvent(new CustomEvent("vibematch:analysis-updated", { detail: { creatorId: creator.id } })));
        expect(await screen.findByText(/Rerun campaign matching/)).toBeTruthy();
        expect(screen.queryByLabelText("Vibe match explanation")).toBeNull();
    });
    it("recognises profiles updated outside the current browser session", async () => {
        renderProfile([creator], { ...creator, profileUpdatedAt: "2026-10-26T00:00:00Z" });
        expect(await screen.findByText(/Rerun campaign matching/)).toBeTruthy();
        expect(screen.queryByLabelText("Vibe match explanation")).toBeNull();
    });
});
