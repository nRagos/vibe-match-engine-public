import { expect, it, vi } from "vitest";
import { analyseCandidateSequence } from "../utils/analysisSequence";

it("waits for each streamed Short before starting the next and returns the latest result", async () => {
    let finishFirst;
    const latest = { contentScores: { joy: .5 } };
    const stream = vi.fn().mockImplementationOnce(() => new Promise(resolve => { finishFirst = resolve; }))
        .mockResolvedValueOnce(latest);
    const pending = analyseCandidateSequence([{ id: "old" }, { id: "latest" }], stream);
    expect(stream).toHaveBeenCalledExactlyOnceWith("old", 0, 2);
    finishFirst({});
    await expect(pending).resolves.toBe(latest);
    expect(stream).toHaveBeenNthCalledWith(2, "latest", 1, 2);
});
it("stops on provider failures without starting or automatically retrying another Short", async () => {
    const quota = new Error("Quota exhausted");
    const stream = vi.fn().mockRejectedValue(quota);
    await expect(analyseCandidateSequence([{ id: "old" }, { id: "latest" }], stream)).rejects.toBe(quota);
    expect(stream).toHaveBeenCalledExactlyOnceWith("old", 0, 2);
});
it("streams duplicate candidates only once, preserving the latest item", async () => {
    const stream = vi.fn().mockResolvedValue({});
    await analyseCandidateSequence([{ id: "only" }, { id: "only" }], stream);
    expect(stream).toHaveBeenCalledExactlyOnceWith("only", 0, 1);
});
it("does not start another Short after the analysis view closes", async () => {
    let finish;
    const controller = new AbortController();
    const stream = vi.fn(() => new Promise(resolve => { finish = resolve; }));
    const pending = analyseCandidateSequence([{ id: "old" }, { id: "latest" }], stream, controller.signal);
    controller.abort();
    finish();
    await expect(pending).rejects.toHaveProperty("name", "AbortError");
    expect(stream).toHaveBeenCalledOnce();
});
