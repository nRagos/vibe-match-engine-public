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
import { analyseWithStream, fetchVideoTimeline } from "../controllers/youtubeController";
import { suggestionResponse } from "./explainabilityFixtures";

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
        suggestVibeWeights.mockResolvedValueOnce(suggestionResponse(profile));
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
    it("shows provider unavailability, keeps manual strengths, and waits for an explicit retry",async()=>{
        const detail="Gemini suggestions are temporarily unavailable (HTTP 503). Try again later. Your strengths have been kept.";
        suggestVibeWeights.mockRejectedValueOnce({response:{status:503,data:{code:"PROVIDER_UNAVAILABLE",detail}}});
        const before=suggestVibeWeights.mock.calls.length;
        render(<CampaignForm />);
        fireEvent.keyDown(screen.getByRole("slider",{name:"Trust"}),{key:"End"});
        fireEvent.click(screen.getByRole("button",{name:"SUGGEST WEIGHTS"}));
        await screen.findByText(detail);
        expect(screen.getByRole("slider",{name:"Trust"}).getAttribute("aria-valuenow")).toBe("100");
        expect(screen.getByRole("slider",{name:"Joy"}).getAttribute("aria-valuenow")).toBe("0");
        expect(screen.getByRole("button",{name:"SUGGEST WEIGHTS"}).disabled).toBe(false);
        expect(suggestVibeWeights.mock.calls.length-before).toBe(1);
    });
    it("reviews preserved targets through the eight-field patch contract",async()=>{
        reviewCampaignEmotions.mockResolvedValueOnce({id:"campaign",emotionalProfile:profile,emotionReviewRequired:false});
        const saved=vi.fn();render(<CampaignEmotionReview campaign={{id:"campaign",status:"APPROVED",emotionalProfile:profile,emotionReviewRequired:true}} onSaved={saved}/>);
        fireEvent.click(screen.getByRole("button",{name:"Confirm strengths & continue"}));
        await waitFor(()=>expect(saved).toHaveBeenCalled());
        expect(reviewCampaignEmotions).toHaveBeenLastCalledWith("campaign",profile,null);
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
    it("shows the saved provider failure without caching it or starting another analysis",async()=>{
        const before=fetchVideoTimeline.mock.calls.length, jobs=analyseWithStream.mock.calls.length;
        fetchVideoTimeline.mockResolvedValueOnce({status:"NOT_GENERATED",durationSeconds:60,intervals:[],analysisState:"FAILED",failureDetails:"Gemini temporarily unavailable (HTTP 503). Try again later."});
        const props={video:{id:"failed-timeline",durationSeconds:60},playerRef:{current:null},time:0,playing:false,onSeek:vi.fn()};
        const first=render(<VideoVibeTimeline {...props}/>);
        expect((await screen.findByRole("alert")).textContent).toContain("503");
        expect(analyseWithStream.mock.calls.length).toBe(jobs);
        first.unmount();
        fetchVideoTimeline.mockResolvedValueOnce({status:"READY",durationSeconds:60,intervals,analysisState:"ANALYSED"});
        render(<VideoVibeTimeline {...props}/>);
        await screen.findByRole("slider");
        expect(fetchVideoTimeline.mock.calls.length-before).toBe(2);
        expect(screen.queryByRole("alert")).toBeNull();
    });
    it.each(["NOT_GENERATED","PARTIAL"])("does not resubmit a %s video while its analysis is running",async(status)=>{
        fetchVideoTimeline.mockResolvedValueOnce({status,durationSeconds:60,intervals,analysisState:"ANALYSING"});
        const jobs=analyseWithStream.mock.calls.length;
        render(<VideoVibeTimeline video={{id:`running-timeline-${status}`,durationSeconds:60}} playerRef={{current:null}} time={0} playing={false} onSeek={vi.fn()}/>);
        const button=await screen.findByRole("button",{name:"Analysis in progress…"});
        expect(button.disabled).toBe(true);fireEvent.click(button);
        expect(analyseWithStream.mock.calls.length).toBe(jobs);
    });
    it("labels an available voice-only timeline and retains the video failure",async()=>{
        fetchVideoTimeline.mockResolvedValueOnce({status:"PARTIAL",durationSeconds:60,
            intervals:intervals.map(interval=>({...interval,audioScores:interval.scores})),analysisState:"FAILED",failureDetails:"Gemini unavailable (HTTP 503)."});
        render(<VideoVibeTimeline video={{id:"partial-voice-timeline",durationSeconds:60}} playerRef={{current:null}} time={0} playing={false} onSeek={vi.fn()}/>);
        await screen.findByRole("slider");
        expect(screen.getByRole("status").textContent).toContain("Imentiv voice only");
        expect(screen.getByRole("alert").textContent).toContain("503");
        expect(screen.getByRole("button",{name:"Retry full analysis"}).disabled).toBe(false);
    });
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
    it.each([-1,2,5])("keeps a non-playing video paused after pointer and keyboard seeks (state %s)",async initialState=>{
        fetchVideoTimeline.mockResolvedValueOnce({status:"READY",durationSeconds:60,intervals});
        let playback=initialState;
        const player={getCurrentTime:()=>20,getPlayerState:()=>playback,
            pauseVideo:vi.fn(()=>{if(playback===1) playback=2;}),playVideo:vi.fn(),
            seekTo:vi.fn(()=>{playback=1;})};
        render(<VideoVibeTimeline video={{id:`paused-seek-${initialState}`,durationSeconds:60}} playerRef={{current:player}} time={20} playing={false} onSeek={vi.fn()}/>);
        const scrubber=await screen.findByRole("slider");
        scrubber.getBoundingClientRect=()=>({left:0,width:300});scrubber.setPointerCapture=vi.fn();scrubber.releasePointerCapture=vi.fn();
        fireEvent.pointerDown(scrubber,{button:0,pointerId:1,clientX:150});
        fireEvent.pointerUp(scrubber,{pointerId:1,clientX:150});
        expect(playback).toBe(2);expect(player.playVideo).not.toHaveBeenCalled();
        playback=initialState;
        fireEvent.keyDown(scrubber,{key:"ArrowRight"});
        expect(playback).toBe(2);expect(player.seekTo).toHaveBeenLastCalledWith(21,true);
        expect(player.playVideo).not.toHaveBeenCalled();
    });
});
