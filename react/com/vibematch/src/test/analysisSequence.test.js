import { expect, it, vi } from "vitest";
import { analyseCandidateSequence } from "../utils/analysisSequence";

it("streams the latest video only after the older batch completes",async()=>{
    let finish;
    const batch=vi.fn(()=>new Promise(resolve=>{finish=resolve;}));const latest=vi.fn().mockResolvedValue({contentScores:{joy:.5}});
    const pending=analyseCandidateSequence([{id:"old"},{id:"latest"}],batch,latest);
    expect(batch).toHaveBeenCalledExactlyOnceWith(["old"]);expect(latest).not.toHaveBeenCalled();
    finish();await pending;expect(latest).toHaveBeenCalledExactlyOnceWith("latest");
});
it("stops on quota failures without automatically starting or retrying another video",async()=>{
    const quota=new Error("Quota exhausted");const batch=vi.fn().mockRejectedValue(quota);const latest=vi.fn();
    await expect(analyseCandidateSequence([{id:"old"},{id:"latest"}],batch,latest)).rejects.toBe(quota);
    expect(latest).not.toHaveBeenCalled();expect(batch).toHaveBeenCalledOnce();
});
it("never submits the latest video to both endpoints",async()=>{
    const batch=vi.fn(),latest=vi.fn().mockResolvedValue({});
    await analyseCandidateSequence([{id:"only"},{id:"only"}],batch,latest);
    expect(batch).not.toHaveBeenCalled();expect(latest).toHaveBeenCalledExactlyOnceWith("only");
});

it("does not start the latest video after the analysis view closes",async()=>{
    let finish;const controller=new AbortController();
    const batch=()=>new Promise(resolve=>{finish=resolve;});const latest=vi.fn();
    const pending=analyseCandidateSequence([{id:"old"},{id:"latest"}],batch,latest,controller.signal);
    controller.abort();finish();await expect(pending).rejects.toHaveProperty("name","AbortError");
    expect(latest).not.toHaveBeenCalled();
});
