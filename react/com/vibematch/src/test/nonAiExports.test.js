import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { Buffer } from "node:buffer";
import ExcelJS from "exceljs";
import { exportAsCsv, exportAsTxt, exportAsXlsx, exportAsPdf, exportProfileAsCsv, exportProfileAsTxt, exportProfileAsXlsx } from "../utils/exportCreators";
import { EMPTY_EMOTIONS } from "../components/screen elements/emotionHeatmapConfig";

vi.mock("@capacitor/core", () => ({ Capacitor: { isNativePlatform: () => false } }));
const originalCreate = Object.getOwnPropertyDescriptor(URL, "createObjectURL");
const originalRevoke = Object.getOwnPropertyDescriptor(URL, "revokeObjectURL");
let blobs, filenames;
const creator = { name: 'Jane "JJ", Doe', platforms: [{ name: "YouTube", handle: '@jane"doe', followers: 1000 }],
    emotionalProfile: { joy: 75, fear: 0 }, vibeMatchScore: 87.5, emotionalAlignmentScore: 87.5 };

beforeEach(() => {
    blobs = []; filenames = [];
    Object.defineProperty(URL, "createObjectURL", { configurable: true, value: vi.fn(blob => { blobs.push(blob); return `blob:qa-${blobs.length}`; }) });
    Object.defineProperty(URL, "revokeObjectURL", { configurable: true, value: vi.fn() });
    vi.spyOn(HTMLAnchorElement.prototype, "click").mockImplementation(function () { filenames.push(this.download); });
});
afterEach(() => {
    vi.restoreAllMocks();
    if (originalCreate) Object.defineProperty(URL, "createObjectURL", originalCreate); else delete URL.createObjectURL;
    if (originalRevoke) Object.defineProperty(URL, "revokeObjectURL", originalRevoke); else delete URL.revokeObjectURL;
});
function readBlob(blob, array = false) {
    return new Promise((resolve, reject) => {
        const reader = new FileReader(); reader.onerror = reject; reader.onload = () => resolve(reader.result);
        if (array) reader.readAsArrayBuffer(blob); else reader.readAsText(blob);
    });
}

describe("non-AI download generation", () => {
    it.each(["text", "csv", "xlsx", "pdf"])("exports saved fallback provenance in %s without substituting newer evidence", async kind => {
        const coverage = { contributingVideoCount: 2, lastAnalysedAt: "2026-10-27T08:00:00Z",
            sourceVideoCounts: { imentivVisual: 2, imentivAudio: 2, imentivText: 2 }, sourceInputKinds: { imentivText: ["IMENTIV_TRANSCRIPT"] } };
        const saved = { ...creator, matchExplanation: { evidenceCoverage: coverage }, evidenceCoverage: { ...coverage, contributingVideoCount: 99 } };
        if (kind === "pdf") await exportAsPdf([saved], { campaignName: "QA", vibeThreshold: 70 });
        else await (kind === "text" ? exportProfileAsTxt : kind === "csv" ? exportProfileAsCsv : exportProfileAsXlsx)(saved, null, "QA");
        if (kind === "xlsx") {
            const workbook = new ExcelJS.Workbook(); await workbook.xlsx.load(Buffer.from(await readBlob(blobs[0], true)));
            const sheet = workbook.getWorksheet("Profile");
            const rows = sheet.getSheetValues().flat().filter(value => typeof value === "string").join(" ");
            expect(rows).toContain("Visual - Imentiv"); expect(rows).toContain("spoken transcript produced by Imentiv");
            expect(rows).toContain("2 of 2 videos"); expect(rows).not.toContain("99");
        } else {
            const output = await readBlob(blobs[0]);
            expect(output).toContain("Visual - Imentiv"); expect(output).toContain("2 of 2 videos");
            expect(output).not.toContain("99 of 99");
        }
    });
    const audience = { vibes: { joy: 80, trust: 60 }, rawEmotions: { amusement: 45 }, commentCount: 120, shortsAnalysed: 3 };
    it.each(["text", "csv", "xlsx"])("preserves the audience insight separately in a %s dossier", async kind => {
        const fn = kind === "text" ? exportProfileAsTxt : kind === "csv" ? exportProfileAsCsv : exportProfileAsXlsx;
        await fn({ ...creator, audienceProfile: audience }, null, "QA");
        if (kind === "xlsx") {
            const workbook = new ExcelJS.Workbook(); await workbook.xlsx.load(Buffer.from(await readBlob(blobs[0], true)));
            const sheet = workbook.getWorksheet("Audience");
            expect(sheet).toBeTruthy();
            const values = sheet.getColumn(2).values.join(" ");
            expect(values).toContain("120 comments on 3 Shorts"); expect(values).toContain("not part of the match score");
        } else {
            const text = await readBlob(blobs[0]);
            expect(text).toContain("120 comments on 3 Shorts"); expect(text).toContain("amusement");
            expect(text).toContain("not part of the match score"); expect(text).toContain("87.50%");
        }
    });
    it("includes audience provenance in the detailed PDF without changing the score", async () => {
        await exportAsPdf([{ ...creator, audienceProfile: audience }], { campaignName: "QA", vibeThreshold: 70 });
        const pdf = await readBlob(blobs[0]);
        expect(pdf).toContain("AUDIENCE EMOTION FROM COMMENTS"); expect(pdf).toContain("120 comments on 3 Shorts");
    });
    it("escapes CSV quotes and commas while preserving unknown and zero readings", async () => {
        await exportAsCsv([creator], 'Summer: "launch" / 2026');
        const csv = await readBlob(blobs[0]);
        expect(csv).toContain('"Jane ""JJ"", Doe"'); expect(csv).toContain('@jane""doe');
        expect(csv).toContain('"Not measured"'); expect(csv).toContain('"0.00%"');
        expect(csv).toContain('"87.50%"'); expect(filenames[0]).toBe("summer-launch-2026-creators.csv");
    });
    it("retains multiline names as a single quoted CSV field", async () => {
        await exportAsCsv([{ ...creator, name: 'Jane\nDoe' }], "QA");
        expect(await readBlob(blobs[0])).toContain('"Jane\nDoe"');
    });
    it("creates a text shortlist without undefined fields or invalid filename characters", async () => {
        await exportAsTxt([{ ...creator, platforms: undefined }], "QA/Shortlist");
        const text = await readBlob(blobs[0]);
        expect(text).toContain("CREATOR SHORTLIST"); expect(text).toContain("87.50%"); expect(text).not.toContain("undefined");
        expect(filenames[0]).toBe("qa-shortlist-creators.txt");
    });
    it("creates a real XLSX workbook with canonical columns and honest missing values", async () => {
        await exportAsXlsx([creator], "QA");
        const workbook = new ExcelJS.Workbook(); await workbook.xlsx.load(Buffer.from(await readBlob(blobs[0], true)));
        const sheet = workbook.getWorksheet("Creators");
        expect(sheet.getCell("A2").value).toBe(creator.name);
        expect(sheet.getCell("G1").value).toBe("joy"); expect(sheet.getCell("G2").value).toBe("75.00%");
        expect(sheet.getCell("H2").value).toBe("Not measured"); expect(sheet.getCell("I2").value).toBe("0.00%");
    });
    it.each(["text", "csv", "xlsx"])("omits campaign scores from a browse-only %s profile", async kind => {
        const fn = kind === "text" ? exportProfileAsTxt : kind === "csv" ? exportProfileAsCsv : exportProfileAsXlsx;
        await fn({ ...creator, vibeMatchScore: 0 }, null, null);
        if (kind === "xlsx") {
            const workbook = new ExcelJS.Workbook(); await workbook.xlsx.load(Buffer.from(await readBlob(blobs[0], true)));
            expect(workbook.getWorksheet("Profile").getColumn(1).values).not.toContain("Vibe Match Score");
        } else expect(await readBlob(blobs[0])).not.toContain("Vibe Match Score");
    });
    it("keeps the verified score and CSV escaping in a campaign-specific profile", async () => {
        await exportProfileAsCsv(creator, null, 'The "summer", campaign');
        const text = await readBlob(blobs[0]);
        expect(text).toContain('"87.50%"'); expect(text).toContain('"The ""summer"", campaign"'); expect(text).toContain('"Jane ""JJ"", Doe"');
    });
    it("does not turn missing post-history readings into zeroes", async () => {
        const heatmap = { isEmpty: () => false, segments: [{ emotions: { joy: null, fear: 0 } }], overall: { joy: 75, fear: 0 } };
        await exportProfileAsXlsx(creator, heatmap, "QA");
        const workbook = new ExcelJS.Workbook(); await workbook.xlsx.load(Buffer.from(await readBlob(blobs[0], true)));
        expect(workbook.getWorksheet("Post History").getCell("B2").value).toBe("Not measured");
        expect(workbook.getWorksheet("Post History").getCell("C2").value).toBe("0.00%");
    });
    it("generates a real PDF from stored fixture data without any model calls", async () => {
        await exportAsPdf([{ ...creator, name: "QA Creator", platforms: [...creator.platforms, { name: "Instagram", handle: "@qa", followers: 2000 }], emotionalProfile: { ...EMPTY_EMOTIONS, joy: 75 } }], { campaignName: "QA", emotionalProfile: { ...EMPTY_EMOTIONS, joy: 80 }, vibeThreshold: 70 });
        const pdf = await readBlob(blobs[0]);
        expect(pdf.startsWith("%PDF-")).toBe(true); expect(filenames[0]).toBe("qa-shortlist.pdf");
        expect(pdf).toContain("subscribers"); expect(pdf).toContain("followers"); expect(pdf).not.toContain("Total reach:");
        expect(pdf).not.toContain("Reach: 3,000");
    });
});
