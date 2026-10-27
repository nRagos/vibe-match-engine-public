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

it("lets a cued seek settle before restoring pause and leaves paused seeks alone",async()=>{
    vi.useFakeTimers();let events,playback=5,time=0;
    const player={getCurrentTime:()=>time,getPlayerState:()=>playback,getIframe:()=>document.createElement("iframe"),destroy:vi.fn(),
        seekTo:vi.fn(seconds=>{time=seconds;}),pauseVideo:vi.fn(()=>{playback=2;}),playVideo:vi.fn()};
    window.YT={Player:class { constructor(_target,options) { events=options.events;return player; } }};
    const ready=vi.fn(),clock=vi.fn();
    const view=render(<ControlledYoutubePlayer videoId="cued-fixture" title="Cued video" onReady={ready} onClock={clock} onPlayback={vi.fn()} onError={vi.fn()}/>);
    await act(async()=>{});act(()=>events.onReady());
    const controls=ready.mock.calls[0][0];
    act(()=>controls.seekToPaused(12));
    expect(player.pauseVideo).not.toHaveBeenCalled();
    act(()=>{playback=1;events.onStateChange({data:1});});
    expect(player.pauseVideo).toHaveBeenCalledOnce();expect(clock).toHaveBeenLastCalledWith(12);
    act(()=>controls.seekToPaused(18));
    expect(player.seekTo).toHaveBeenLastCalledWith(18,true);
    expect(player.pauseVideo).toHaveBeenCalledOnce();
    view.unmount();expect(vi.getTimerCount()).toBe(0);
});
