import { useState } from "react";
import { describe, it, expect, vi } from "vitest";
import { act, fireEvent, render, screen, waitFor } from "@testing-library/react";
import StepTwo from "../pages/StepTwo";
import CampaignEmotionReview from "../components/CampaignEmotionReview";
import VideoVibeTimeline from "../components/screen elements/VideoVibeTimeline";
import MultimodalAnalysisPanel from "../components/MultimodalAnalysisPanel";
import { EMOTION_KEYS, EMPTY_EMOTIONS, validateSuggestedProfile } from "../components/screen elements/emotionHeatmapConfig";
import { buildTimeline, clickTime, dragTime, timelineReading } from "../utils/videoTimeline";
import { suggestVibeWeights, reviewCampaignEmotions } from "../controllers/campaignController";
import { fetchVideoTimeline } from "../controllers/youtubeController";

vi.mock("../controllers/campaignController", () => ({ suggestVibeWeights: vi.fn(), reviewCampaignEmotions: vi.fn() }));
vi.mock("../controllers/youtubeController", () => ({ fetchVideoTimeline: vi.fn(), analyseWithStream: vi.fn() }));

function CampaignForm() {
    const [form,setForm] = useState({ ...EMPTY_EMOTIONS, description:"A cheerful beach campaign", vibeThreshold:75 });
    return <StepTwo formData={form} setFormData={setForm} onSubmit={vi.fn()} onBack={vi.fn()} />;
}
const profile = { ...EMPTY_EMOTIONS, joy:75, trust:25 };
const deferred = () => { let resolve; const promise = new Promise(r => { resolve=r; });return { promise,resolve }; };

describe("eight independent campaign strengths", () => {
    it("applies a complete suggestion to eight editable controls", async () => {
        suggestVibeWeights.mockResolvedValueOnce({usable:true,emotionalProfile:profile,summary:"Joyful reassurance"});
        render(<CampaignForm />);fireEvent.click(screen.getByRole("button",{name:"SUGGEST WEIGHTS"}));
        await waitFor(()=>expect(screen.getByRole("slider",{name:"Joy"}).getAttribute("aria-valuenow")).toBe("75"));
        expect(EMOTION_KEYS.every(key=>screen.getByRole("slider",{name:new RegExp(`^${key}$`,"i")}))).toBe(true);
        // An img role makes its descendants presentational in a real browser.
        expect(screen.getByRole("slider",{name:"Joy"}).closest("svg").getAttribute("role")).toBe("group");
        fireEvent.keyDown(screen.getByRole("slider",{name:"Anger"}),{key:"End"});
        expect(screen.getByRole("slider",{name:"Anger"}).getAttribute("aria-valuenow")).toBe("100");
        expect(screen.getByRole("slider",{name:"Joy"}).getAttribute("aria-valuenow")).toBe("75");
    });
    it("coalesces duplicate clicks and ignores a late response after manual editing",async()=>{
        const request=deferred();suggestVibeWeights.mockReturnValueOnce(request.promise);const before=suggestVibeWeights.mock.calls.length;
        render(<CampaignForm />);const suggest=screen.getByRole("button",{name:"SUGGEST WEIGHTS"});
        fireEvent.click(suggest);fireEvent.click(suggest);
        fireEvent.keyDown(screen.getByRole("slider",{name:"Trust"}),{key:"End"});
        await act(async()=>request.resolve({usable:true,emotionalProfile:profile}));
        expect(suggestVibeWeights.mock.calls.length-before).toBe(1);
        expect(screen.getByRole("slider",{name:"Trust"}).getAttribute("aria-valuenow")).toBe("100");
        expect(screen.getByRole("slider",{name:"Joy"}).getAttribute("aria-valuenow")).toBe("0");
    });
    it("keeps manual values on quota failure and rejects incomplete profiles",async()=>{
        suggestVibeWeights.mockRejectedValueOnce({response:{data:{detail:"Quota exhausted"}}});
        render(<CampaignForm />);fireEvent.keyDown(screen.getByRole("slider",{name:"Joy"}),{key:"PageUp"});
        fireEvent.click(screen.getByRole("button",{name:"SUGGEST WEIGHTS"}));
        await screen.findByText("Quota exhausted");
        expect(screen.getByRole("slider",{name:"Joy"}).getAttribute("aria-valuenow")).toBe("10");
        expect(()=>validateSuggestedProfile({joy:70})).toThrow();expect(()=>validateSuggestedProfile({...profile,excitement:80})).toThrow();
    });
    it("reviews preserved targets through the eight-field patch contract",async()=>{
        reviewCampaignEmotions.mockResolvedValueOnce({id:"campaign",emotionalProfile:profile,emotionReviewRequired:false});
        const saved=vi.fn();render(<CampaignEmotionReview campaign={{id:"campaign",emotionalProfile:profile}} onSaved={saved}/>);
        fireEvent.click(screen.getByRole("button",{name:"Confirm strengths & continue"}));
        await waitFor(()=>expect(saved).toHaveBeenCalled());
        expect(reviewCampaignEmotions).toHaveBeenLastCalledWith("campaign",profile);
    });
});

it("keeps missing voice dimensions distinct when switching provider views",()=>{
    const blend=Object.fromEntries(EMOTION_KEYS.map(key=>[key,.55]));
    render(<MultimodalAnalysisPanel stage="aggregated" geminiScores={blend}
        imentivScores={{...blend,trust:null,anticipation:null,anger:0}} textScores={blend} aggregatedScores={blend}/>);
    expect(screen.getByLabelText("Blended, trust: 55%")).toBeTruthy();
    fireEvent.click(screen.getByRole("button",{name:"Unblended"}));
    expect(screen.getByLabelText("Imentiv voice, trust: Not measured")).toBeTruthy();
    expect(screen.getByLabelText("Imentiv voice, anticipation: Not measured")).toBeTruthy();
    expect(screen.getByLabelText("Imentiv voice, anger: 0%")).toBeTruthy();
    fireEvent.click(screen.getByRole("button",{name:"Blended"}));
    expect(screen.getByLabelText("Blended, trust: 55%")).toBeTruthy();
});

describe("video timeline",()=>{
    const intervals=[{startSeconds:0,endSeconds:2,scores:{joy:.8},audioCoverage:.5},{startSeconds:2,endSeconds:4,scores:{joy:null}},{startSeconds:4,endSeconds:6,scores:{anger:.6}}];
    it("keeps unmeasured gaps and resolves final boundaries",()=>{
        const bins=buildTimeline(intervals);expect(timelineReading(bins,2)).toBeNull();expect(timelineReading(bins,3.9)).toBeNull();
        expect(timelineReading(bins,6).emotion).toBe("anger");expect(timelineReading(bins,6.1)).toBeNull();
    });
    it("clamps click and drag seeking within the video",()=>{
        expect(dragTime(20,-100,300,60)).toBe(30);expect(dragTime(2,200,300,60)).toBe(0);
        expect(clickTime(20,300,0,300,60)).toBe(35);expect(clickTime(59,300,0,300,60)).toBe(60);
    });
    it("pauses for drag preview and seeks once on release, restoring playback",async()=>{
        fetchVideoTimeline.mockResolvedValueOnce({status:"READY",durationSeconds:60,intervals});
        const player={getCurrentTime:()=>20,getPlayerState:()=>1,pauseVideo:vi.fn(),playVideo:vi.fn(),seekTo:vi.fn()};const seek=vi.fn();
        render(<VideoVibeTimeline video={{id:"drag-test",durationSeconds:60}} playerRef={{current:player}} time={20} playing onSeek={seek}/>);
        const scrubber=await screen.findByRole("slider");
        scrubber.getBoundingClientRect=()=>({left:0,width:300});scrubber.setPointerCapture=vi.fn();scrubber.releasePointerCapture=vi.fn();
        fireEvent.pointerDown(scrubber,{button:0,pointerId:1,clientX:150});
        fireEvent.pointerMove(scrubber,{pointerId:1,clientX:50});
        expect(player.seekTo).not.toHaveBeenCalled();
        fireEvent.pointerUp(scrubber,{pointerId:1,clientX:50});
        expect(player.pauseVideo).toHaveBeenCalledOnce();expect(player.seekTo).toHaveBeenCalledExactlyOnceWith(30,true);expect(player.playVideo).toHaveBeenCalledOnce();
        fireEvent.keyDown(scrubber,{key:"Home"});expect(seek).toHaveBeenLastCalledWith(0);
    });
    it("does not seek on pointer cancellation",async()=>{
        fetchVideoTimeline.mockResolvedValueOnce({status:"READY",durationSeconds:60,intervals});
        const player={getCurrentTime:()=>20,getPlayerState:()=>1,pauseVideo:vi.fn(),playVideo:vi.fn(),seekTo:vi.fn()};
        render(<VideoVibeTimeline video={{id:"cancel-test",durationSeconds:60}} playerRef={{current:player}} time={20} playing onSeek={vi.fn()}/>);
        const scrubber=await screen.findByRole("slider");scrubber.getBoundingClientRect=()=>({left:0,width:300});scrubber.setPointerCapture=vi.fn();scrubber.releasePointerCapture=vi.fn();
        fireEvent.pointerDown(scrubber,{button:0,pointerId:1,clientX:150});fireEvent.pointerCancel(scrubber,{pointerId:1});
        expect(player.seekTo).not.toHaveBeenCalled();expect(player.playVideo).toHaveBeenCalledOnce();
    });
});
