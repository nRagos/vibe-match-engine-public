import { afterEach, expect, it, vi } from "vitest";
import { act, render } from "@testing-library/react";
import ControlledYoutubePlayer from "../components/screen elements/ControlledYoutubePlayer";

afterEach(() => { vi.useRealTimers(); delete window.YT; Object.defineProperty(document,"hidden",{configurable:true,value:false}); });

it("stops playback polling when hidden and destroys the player on close",async()=>{
    vi.useFakeTimers();let events;
    const player={getCurrentTime:vi.fn(()=>10),getPlayerState:()=>1,getIframe:()=>document.createElement("iframe"),destroy:vi.fn()};
    window.YT={Player:class { constructor(_target,options) { events=options.events;return player; } }};
    const view=render(<ControlledYoutubePlayer videoId="fixture" title="Fixture video" onReady={vi.fn()} onClock={vi.fn()} onPlayback={vi.fn()} onError={vi.fn()}/>);
    await act(async()=>{});act(()=>events.onReady());
    act(()=>vi.advanceTimersByTime(1000));expect(player.getCurrentTime.mock.calls.length).toBe(5);
    Object.defineProperty(document,"hidden",{configurable:true,value:true});act(()=>document.dispatchEvent(new Event("visibilitychange")));
    act(()=>vi.advanceTimersByTime(2000));expect(player.getCurrentTime.mock.calls.length).toBe(5);
    view.unmount();expect(player.destroy).toHaveBeenCalledOnce();expect(vi.getTimerCount()).toBe(0);
});
