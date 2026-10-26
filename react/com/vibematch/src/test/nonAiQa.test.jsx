import { useState } from "react";
import { act, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import HomePage from "../pages/HomePage";
import NewCampaignPage from "../pages/NewCampaignPage";
import ViewCampaignsPage from "../pages/ViewCampaignsPage";
import ViewCreatorsPage from "../pages/ViewCreatorsPage";
import CreatorProfilePage from "../pages/CreatorProfilePage";
import Login from "../pages/LoginForm";
import TopNav from "../components/layout/TopNav";
import TextBox from "../components/screen elements/TextBox";
import Slider from "../components/screen elements/Slider";
import ExportButton from "../components/ExportButton";
import { CampaignCard, CreatorCard } from "../components/screen elements/Card";
import { ExitButton } from "../components/screen elements/Exit";
import { EMPTY_EMOTIONS } from "../components/screen elements/emotionHeatmapConfig";
import { earliestDeadlineISO, validateCampaignName, validateBrand, validateDeadlineDate, validateKeywords } from "../utils/validators";
import { submitCampaign, fetchCampaigns, deleteCampaign, fetchCreatorsForCampaign, suggestVibeWeights } from "../controllers/campaignController";
import { fetchCreatorsPage, deleteCreator, fetchCreatorProfile, fetchCreatorEmotionHeatmap, fetchCreatorContent } from "../controllers/creatorController";
import { fetchDashboardStats } from "../controllers/statsController";
import { exportProfileAsTxt } from "../utils/exportCreators";

vi.mock("../controllers/campaignController", () => ({ submitCampaign: vi.fn(), fetchCampaigns: vi.fn(), deleteCampaign: vi.fn(), fetchCreatorsForCampaign: vi.fn(),
    filterCreatorsForCampaign: vi.fn(), runMatchingForCampaign: vi.fn(), suggestVibeWeights: vi.fn(), reviewCampaignEmotions: vi.fn() }));
vi.mock("../controllers/creatorController", () => ({ fetchCreatorsPage: vi.fn(), deleteCreator: vi.fn(), fetchCreatorProfile: vi.fn(), fetchCreatorEmotionHeatmap: vi.fn(), fetchCreatorContent: vi.fn() }));
vi.mock("../controllers/statsController", () => ({ fetchDashboardStats: vi.fn() }));
vi.mock("../utils/exportCreators", () => ({ exportProfileAsTxt: vi.fn(), exportProfileAsCsv: vi.fn(), exportProfileAsXlsx: vi.fn() }));

const campaign = { id: "qa-campaign", campaignName: "QA Summer", brand: "QA Brand", status: "APPROVED", emotionalProfile: { ...EMPTY_EMOTIONS, joy: 80 },
    vibeThreshold: 70, platforms: ["YouTube"], creatorCount: 0, emotionReviewRequired: false, keywords: [] };
const creator = { id: "qa-creator", name: "QA Creator", platforms: [], hasEmotionalProfile: true, emotionalProfile: { ...EMPTY_EMOTIONS, joy: 70 }, vibeMatchScore: 87.5 };
const deferred = () => { let resolve, reject; const promise = new Promise((yes, no) => { resolve = yes; reject = no; }); return { promise, resolve, reject }; };

beforeEach(() => {
    vi.resetAllMocks();
    vi.spyOn(window, "scrollTo").mockImplementation(() => {});
    fetchCampaigns.mockResolvedValue({ campaigns: [campaign], totalPages: 1, totalElements: 1 });
    fetchCreatorsPage.mockResolvedValue({ creators: [creator], totalPages: 1, totalElements: 1 });
    fetchDashboardStats.mockResolvedValue({ activeCampaigns: 0, creatorsTracked: 0, averageMatchScore: null });
    fetchCreatorProfile.mockResolvedValue({ ...creator, vibeMatchScore: 0 }); fetchCreatorEmotionHeatmap.mockResolvedValue(null); fetchCreatorContent.mockResolvedValue([]);
});
afterEach(() => {
    expect(suggestVibeWeights).not.toHaveBeenCalled();
    document.documentElement.removeAttribute("data-theme"); localStorage.clear();
    vi.restoreAllMocks();
});

function RangeHarness() {
    const [value, setValue] = useState([10000, 100000]);
    return <Slider label="Subscribers" value={value} min={0} max={1000000} step={1000} onValueChange={setValue} editable />;
}

describe("manual inputs and validation", () => {
    it("associates labels and validation messages with the correct fields", () => {
        render(<><TextBox label="Campaign name" name="name" value="" onChange={vi.fn()} error="A name is required" />
            <TextBox label="Description" name="description" multiline value="" onChange={vi.fn()} /></>);
        const name = screen.getByRole("textbox", { name: "Campaign name" });
        expect(name.id).toBeTruthy(); expect(name.getAttribute("aria-invalid")).toBe("true");
        expect(document.getElementById(name.getAttribute("aria-describedby")).textContent).toBe("A name is required");
        expect(screen.getByRole("textbox", { name: "Description" })).toBeTruthy();
    });

    it.each(["not-a-date", "2027-02-29", "2028-02-30", "2028-13-01", "2028-00-10", "2028-01-00"])("rejects invalid calendar date %s", value => {
        expect(validateDeadlineDate(value)).toBe("Enter a valid deadline date.");
    });
    it("accepts the earliest allowed local date and a valid leap date", () => {
        expect(validateDeadlineDate(earliestDeadlineISO())).toBeNull(); expect(validateDeadlineDate("2028-02-29")).toBeNull();
        expect(validateKeywords("travel, travel, summer,")).toBeNull(); expect(validateKeywords("travel,,summer")).toBeTruthy();
    });
    it("keeps name validation within database limits", () => {
        for (const validate of [validateCampaignName, validateBrand]) {
            expect(validate("x".repeat(255))).toBeNull(); expect(validate("x".repeat(256))).toBeTruthy();
        }
    });

    it.each(["-50", "12.5", "letters"])("does not reinterpret invalid subscriber input %s", text => {
        render(<RangeHarness />); const input = screen.getByRole("textbox", { name: "Subscribers minimum value" });
        input.focus(); fireEvent.change(input, { target: { value: text } }); input.blur();
        expect(screen.getByRole("slider", { name: "Subscribers minimum" }).getAttribute("aria-valuenow")).toBe("10000");
    });
    it("commits subscriber counts on Enter, supports separators, and reverts on Escape", () => {
        const globalKey = vi.fn(); window.addEventListener("keydown", globalKey);
        try {
            render(<RangeHarness />); const input = screen.getByRole("textbox", { name: "Subscribers minimum value" });
            input.focus(); fireEvent.change(input, { target: { value: "125,000" } }); fireEvent.keyDown(input, { key: "Enter" });
            expect(screen.getByRole("slider", { name: "Subscribers minimum" }).getAttribute("aria-valuenow")).toBe("125000");
            expect(screen.getByRole("slider", { name: "Subscribers maximum" }).getAttribute("aria-valuenow")).toBe("125000");
            input.focus(); fireEvent.change(input, { target: { value: "999999" } }); fireEvent.keyDown(input, { key: "Escape" });
            expect(screen.getByRole("slider", { name: "Subscribers minimum" }).getAttribute("aria-valuenow")).toBe("125000");
            expect(globalKey).not.toHaveBeenCalled();
        } finally { window.removeEventListener("keydown", globalKey); }
    });

    it("creates a campaign manually, retains values after failure, and retries without AI", async () => {
        submitCampaign.mockRejectedValueOnce({ response: { data: { error: "The campaign could not be saved" } } }).mockResolvedValueOnce(campaign);
        render(<MemoryRouter><Routes><Route path="/" element={<NewCampaignPage />} /><Route path="/creatorshortlist" element={<p>Saved shortlist</p>} /></Routes></MemoryRouter>);
        fireEvent.change(screen.getByRole("textbox", { name: "Campaign Name" }), { target: { value: "QA Summer" } });
        fireEvent.change(screen.getByRole("textbox", { name: "Brand" }), { target: { value: "QA Brand" } });
        fireEvent.change(screen.getByLabelText("Deadline Date"), { target: { value: earliestDeadlineISO() } });
        fireEvent.click(screen.getByRole("button", { name: /NEXT: DIAL/ }));
        fireEvent.keyDown(screen.getByRole("slider", { name: "Joy" }), { key: "End" });
        fireEvent.click(screen.getByRole("button", { name: /CREATE & FIND/ }));
        expect(await screen.findByText("The campaign could not be saved")).toBeTruthy();
        expect(screen.getByRole("slider", { name: "Joy" }).getAttribute("aria-valuenow")).toBe("100");
        fireEvent.click(screen.getByRole("button", { name: /CREATE & FIND/ }));
        expect(await screen.findByText("Saved shortlist")).toBeTruthy();
        expect(submitCampaign).toHaveBeenCalledTimes(2);
    });
});

describe.each([
    { label: "campaigns", Page: ViewCampaignsPage, fetchPage: fetchCampaigns, values: { campaigns: [campaign], totalPages: 2, totalElements: 16 }, empty: { campaigns: [], totalPages: 0, totalElements: 0 }, title: "QA Summer", remove: deleteCampaign },
    { label: "creators", Page: ViewCreatorsPage, fetchPage: fetchCreatorsPage, values: { creators: [creator], totalPages: 2, totalElements: 16 }, empty: { creators: [], totalPages: 0, totalElements: 0 }, title: "QA Creator", remove: deleteCreator },
])("$label browsing", ({ label, Page, fetchPage, values, empty, title, remove }) => {
    it("recovers from an initial failure through an explicit retry", async () => {
        fetchPage.mockRejectedValueOnce(new Error("Offline")).mockResolvedValueOnce(values);
        render(<MemoryRouter><Page /></MemoryRouter>);
        expect(await screen.findByRole("alert")).toBeTruthy(); fireEvent.click(screen.getByRole("button", { name: "Try again" }));
        expect(await screen.findByText(title)).toBeTruthy();
    });
    it("does not label previous-page results as a newly failed page", async () => {
        fetchPage.mockResolvedValueOnce(values).mockRejectedValueOnce(new Error("Offline"));
        render(<MemoryRouter><Page /></MemoryRouter>); await screen.findByText(title);
        fireEvent.click(screen.getByLabelText("next page")); await screen.findByRole("alert");
        expect(screen.queryByText(title)).toBeNull();
    });
    it("returns to page one when the dataset becomes empty", async () => {
        fetchPage.mockResolvedValueOnce(values).mockResolvedValueOnce(empty).mockResolvedValueOnce(empty);
        render(<MemoryRouter><Page /></MemoryRouter>); await screen.findByText(title);
        fireEvent.click(screen.getByLabelText("next page"));
        await waitFor(() => expect(fetchPage.mock.lastCall).toEqual([0, 15, ""]));
        expect(await screen.findByText(new RegExp(`No ${label} yet`))).toBeTruthy();
    });
    it("supports search without losing the input when no results match", async () => {
        render(<MemoryRouter><Page /></MemoryRouter>); await screen.findByText(title);
        fetchPage.mockResolvedValueOnce(empty);
        fireEvent.change(screen.getByRole("searchbox"), { target: { value: "missing record" } });
        expect(await screen.findByText(/Nothing matching/)).toBeTruthy();
        expect(screen.getByRole("searchbox").value).toBe("missing record");
    });
    it("requires explicit deletion and supports cancellation using fixture data", async () => {
        render(<MemoryRouter><Page /></MemoryRouter>); await screen.findByText(title);
        fireEvent.click(screen.getByRole("button", { name: new RegExp(`Delete ${label === "campaigns" ? "campaign" : "creator"}`) }));
        fireEvent.click(within(screen.getByRole("dialog")).getByRole("button", { name: "Cancel" }));
        expect(remove).not.toHaveBeenCalled(); expect(screen.getByText(title)).toBeTruthy();
    });
    it("refreshes the list after a confirmed fixture deletion", async () => {
        remove.mockResolvedValueOnce(undefined);
        render(<MemoryRouter><Page /></MemoryRouter>); await screen.findByText(title);
        fetchPage.mockResolvedValue(empty);
        fireEvent.click(screen.getByRole("button", { name: `Delete ${label === "campaigns" ? "campaign" : "creator"}` }));
        fireEvent.click(within(screen.getByRole("dialog")).getByRole("button", { name: "Delete" }));
        expect(await screen.findByText(new RegExp(`No ${label} yet`))).toBeTruthy();
        expect(remove).toHaveBeenCalledOnce(); expect(screen.queryByRole("dialog")).toBeNull();
    });
    it("keeps a fixture visible when its deletion fails and permits another attempt", async () => {
        remove.mockRejectedValueOnce(new Error("Offline")).mockResolvedValueOnce(undefined);
        render(<MemoryRouter><Page /></MemoryRouter>); await screen.findByText(title);
        const open = () => fireEvent.click(screen.getByRole("button", { name: `Delete ${label === "campaigns" ? "campaign" : "creator"}` }));
        open(); fireEvent.click(within(screen.getByRole("dialog")).getByRole("button", { name: "Delete" }));
        expect(await screen.findByRole("alert")).toBeTruthy(); expect(screen.getByText(title)).toBeTruthy();
        fetchPage.mockResolvedValue(empty);
        open(); fireEvent.click(within(screen.getByRole("dialog")).getByRole("button", { name: "Delete" }));
        expect(await screen.findByText(new RegExp(`No ${label} yet`))).toBeTruthy(); expect(remove).toHaveBeenCalledTimes(2);
    });
});

describe("navigation, settings, dashboard, and exports", () => {
    it("provides keyboard-focusable card navigation without bubbling twice", () => {
        const openCampaign = vi.fn(), openCreator = vi.fn();
        render(<><CampaignCard {...campaign} onClick={openCampaign} /><CreatorCard creator={{ ...creator, platforms: [{ name: "YouTube", followers: 12000 }, { name: "Instagram", followers: null }] }} showScore={false} onClick={openCreator} /></>);
        fireEvent.click(screen.getByRole("button", { name: "Open campaign QA Summer" }));
        fireEvent.click(screen.getByRole("button", { name: "View creator QA Creator" }));
        expect(openCampaign).toHaveBeenCalledOnce(); expect(openCreator).toHaveBeenCalledOnce();
        // Audience counts follow the user's locale, including spaces as grouping separators.
        expect(screen.getByText(new RegExp(`${(12000).toLocaleString().replace(/\s/g, '\\s')} subscribers`))).toBeTruthy();
        expect(screen.getByText(/Audience unavailable/)).toBeTruthy();
    });
    it("falls back to home when a directly opened page has no in-app back history", () => {
        render(<MemoryRouter initialEntries={["/detail"]}><Routes><Route path="/detail" element={<ExitButton />} /><Route path="/" element={<p>Home fallback</p>} /></Routes></MemoryRouter>);
        fireEvent.click(screen.getByRole("button", { name: "Go back" })); expect(screen.getByText("Home fallback")).toBeTruthy();
    });
    it("contains settings focus, supports keyboard themes, and restores focus and scrolling", () => {
        const layout = vi.spyOn(HTMLElement.prototype, "getClientRects").mockReturnValue([{ width: 100, height: 30 }]);
        try {
            render(<MemoryRouter><TopNav /></MemoryRouter>);
            const opener = screen.getByRole("button", { name: "Settings" }); opener.focus(); fireEvent.click(opener);
            const dialog = screen.getByRole("dialog", { name: "Settings" });
            expect(document.body.style.overflow).toBe("hidden");
            fireEvent.click(within(dialog).getByRole("button", { name: "THEMES" }));
            const classic = screen.getByRole("radio", { name: /Classic/ }); classic.focus(); fireEvent.keyDown(classic, { key: "ArrowRight" });
            expect(screen.getByRole("radio", { name: /Dark Mode/ }).getAttribute("aria-checked")).toBe("true");
            expect(document.documentElement.dataset.theme).toBe("dark"); expect(localStorage.getItem("vibematch-theme")).toBe("dark");
            fireEvent.keyDown(screen.getByRole("radio", { name: /Dark Mode/ }), { key: "Escape" });
            expect(screen.queryByRole("dialog")).toBeNull(); expect(document.activeElement).toBe(opener); expect(document.body.style.overflow).not.toBe("hidden");
            fireEvent.click(opener);
            fireEvent.keyDown(screen.getByRole("radio", { name: /Dark Mode/ }), { key: "End" });
            expect(screen.getByRole("radio", { name: /Tritanopia/ }).getAttribute("aria-checked")).toBe("true");
            expect(screen.getAllByRole("radio")).toHaveLength(7);
            fireEvent.keyDown(screen.getByRole("radio", { name: /Tritanopia/ }), { key: "Escape" });
            fireEvent.click(opener);
            expect(screen.getByRole("radio", { name: /Tritanopia/ }).getAttribute("tabindex")).toBe("0");
            fireEvent.keyDown(screen.getByRole("radio", { name: /Tritanopia/ }), { key: "ArrowRight" });
            expect(screen.getByRole("radio", { name: /Classic/ }).getAttribute("aria-checked")).toBe("true");
            fireEvent.keyDown(screen.getByRole("radio", { name: /Classic/ }), { key: "Escape" });
        } finally { layout.mockRestore(); }
    });
    it("shows actual dashboard zeroes and an unavailable average without invented data", async () => {
        render(<MemoryRouter><HomePage /></MemoryRouter>);
        await waitFor(() => expect(within(screen.getByLabelText("Dashboard statistics")).getAllByText("0")).toHaveLength(2));
        expect(within(screen.getByLabelText("Dashboard statistics")).getByText("—")).toBeTruthy();
    });
    it("recovers unavailable dashboard statistics without leaving permanent placeholder values", async () => {
        fetchDashboardStats.mockRejectedValueOnce(new Error("Offline")).mockResolvedValueOnce({ activeCampaigns: 3, creatorsTracked: 12, averageMatchScore: 0 });
        render(<MemoryRouter><HomePage /></MemoryRouter>);
        await screen.findByRole("alert"); fireEvent.click(screen.getByRole("button", { name: "Try again" }));
        await waitFor(() => expect(within(screen.getByLabelText("Dashboard statistics")).getByText("12")).toBeTruthy());
        expect(screen.queryByRole("alert")).toBeNull();
    });
    it("distinguishes failed content reads from an empty analysed-content history and retries", async () => {
        fetchCreatorContent.mockRejectedValueOnce(new Error("Offline")).mockResolvedValueOnce([]);
        render(<MemoryRouter initialEntries={[{ pathname: "/creatorprofile", state: { creator } }]}><CreatorProfilePage /></MemoryRouter>);
        expect(await screen.findByText("Could not load analysed content.")).toBeTruthy();
        expect(screen.queryByText(/Nothing analysed/)).toBeNull();
        fireEvent.click(screen.getByRole("button", { name: "Try again" }));
        await waitFor(() => expect(screen.queryByText("Could not load analysed content.")).toBeNull());
        expect(fetchCreatorContent).toHaveBeenCalledTimes(2);
    });
    it("handles unavailable follower counts without inventing an aggregate audience", async () => {
        fetchCreatorProfile.mockResolvedValue({ ...creator, platforms: [{ name: "YouTube", handle: "@qa", followers: null }, { name: "Instagram", handle: "@qa", followers: 100 }] });
        render(<MemoryRouter initialEntries={[{ pathname: "/creatorprofile", state: { creator } }]}><CreatorProfilePage /></MemoryRouter>);
        expect(await screen.findByText(/Followers unavailable/)).toBeTruthy();
        expect(screen.getByText("PLATFORMS")).toBeTruthy(); expect(screen.getByText(/100 followers/)).toBeTruthy();
    });
    it("exports the verified score instead of the browse-response default", async () => {
        fetchCreatorsForCampaign.mockResolvedValue([{ ...creator, emotionalAlignmentScore: 87.5 }]);
        render(<MemoryRouter initialEntries={[{ pathname: "/creatorprofile", state: { creator, campaign } }]}><CreatorProfilePage /></MemoryRouter>);
        await screen.findByText("87.50%"); fireEvent.click(screen.getByRole("button", { name: "TXT" }));
        await waitFor(() => expect(exportProfileAsTxt).toHaveBeenCalled());
        expect(exportProfileAsTxt.mock.lastCall[0].vibeMatchScore).toBe(87.5); expect(exportProfileAsTxt.mock.lastCall[2]).toBe("QA Summer");
    });
    it("makes export failures recoverable and prevents duplicate downloads", async () => {
        const request = deferred(), download = vi.fn().mockReturnValueOnce(request.promise).mockResolvedValueOnce(undefined);
        render(<ExportButton onExport={download}>CSV</ExportButton>); fireEvent.click(screen.getByRole("button", { name: "CSV" }));
        expect(screen.getByRole("button", { name: "Preparing CSV…" }).disabled).toBe(true);
        await act(async () => request.reject(new Error("Export failed")));
        expect(screen.getByRole("alert").textContent).toContain("try again"); fireEvent.click(screen.getByRole("button", { name: "CSV" }));
        await waitFor(() => expect(download).toHaveBeenCalledTimes(2));
    });
    it("labels the login preview honestly without claiming authentication", async () => {
        render(<Login />); expect(screen.getByRole("heading", { name: "Login preview" })).toBeTruthy();
        fireEvent.change(screen.getByLabelText("Name"), { target: { value: "QA User" } }); fireEvent.change(screen.getByLabelText("Password"), { target: { value: "test-value" } });
        fireEvent.click(screen.getByRole("button", { name: "Validate form" }));
        expect(await screen.findByRole("status")).toHaveProperty("textContent", "The form is valid. Sign-in is not connected.");
    });
});
