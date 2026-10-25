import { describe, expect, it, vi } from "vitest";

vi.mock("../config", () => ({ API_BASE: "http://localhost:8080/api/v1" }));
import { apiErrorMessage } from "../controllers/youtubeController";

describe("creator API failures", () => {
    it("explains how to recover when the local backend cannot be reached", () => {
        const message = apiErrorMessage({ code: "ERR_NETWORK", message: "Network Error" }, "Analysis failed.");
        expect(message).toContain("http://localhost:8080");
        expect(message).toContain("Start the backend");
        expect(message).not.toBe("Network Error");
    });
    it("preserves actionable backend errors", () => {
        expect(apiErrorMessage({ response: { data: { detail: "YouTube quota exhausted" } } }, "Analysis failed."))
            .toBe("YouTube quota exhausted");
    });
    it("keeps the contextual fallback for other failures", () => {
        expect(apiErrorMessage({ response: { status: 500 } }, "Could not sync this channel."))
            .toBe("Could not sync this channel.");
    });
});
