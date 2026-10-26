import { useState } from "react";
import { fireEvent, render, screen } from "@testing-library/react";
import { expect, it, vi } from "vitest";
import Modal from "../components/screen elements/Modal";
import GuidedTour from "../components/screen elements/GuidedTour";
import { MemoryRouter } from "react-router-dom";

function DialogExample() {
    const [open, setOpen] = useState(false);
    const [name, setName] = useState("");
    return <>
        <button onClick={() => setOpen(true)}>Open video</button>
        <Modal open={open} title="Video" onClose={() => setOpen(false)}>
            <input aria-label="Name" value={name} onChange={event => setName(event.target.value)} />
            <button>Last action</button>
        </Modal>
    </>;
}

it("contains keyboard focus, preserves it during edits, and restores the opener on close", () => {
    // jsdom has no layout; these controls are visible in the rendered dialog.
    const layout = vi.spyOn(HTMLElement.prototype, "getClientRects").mockReturnValue([{ width: 100, height: 30 }]);
    try {
        render(<DialogExample />);
        const opener = screen.getByRole("button", { name: "Open video" });
        opener.focus(); fireEvent.click(opener);
        const close = screen.getByRole("button", { name: "Close" });
        const last = screen.getByRole("button", { name: "Last action" });
        expect(document.activeElement).toBe(close);
        fireEvent.keyDown(close, { key: "Tab", shiftKey: true });
        expect(document.activeElement).toBe(last);
        fireEvent.keyDown(last, { key: "Tab" });
        expect(document.activeElement).toBe(close);
        const input = screen.getByRole("textbox", { name: "Name" });
        input.focus(); fireEvent.change(input, { target: { value: "Updated" } });
        expect(document.activeElement).toBe(input);
        fireEvent.keyDown(input, { key: "Escape" });
        expect(screen.queryByRole("dialog")).toBeNull();
        expect(document.activeElement).toBe(opener);
    } finally { layout.mockRestore(); }
});

it("includes native rationale disclosures in the focus trap", () => {
    const layout = vi.spyOn(HTMLElement.prototype, "getClientRects").mockReturnValue([{ width: 100, height: 30 }]);
    try {
        render(<Modal open title="Edit campaign emotions" onClose={vi.fn()}>
            <button type="button">First action</button>
            <details><summary>Reasons for all eight emotions</summary><p>Saved rationale</p></details>
        </Modal>);
        const close = screen.getByRole("button", { name: "Close" });
        const summary = screen.getByText("Reasons for all eight emotions");
        close.focus(); fireEvent.keyDown(close, { key: "Tab", shiftKey: true });
        expect(document.activeElement).toBe(summary);
        fireEvent.keyDown(summary, { key: "Tab" });
        expect(document.activeElement).toBe(close);
    } finally { layout.mockRestore(); }
});

it("excludes controls disabled by a fieldset while a save is in progress", () => {
    const layout = vi.spyOn(HTMLElement.prototype, "getClientRects").mockReturnValue([{ width: 100, height: 30 }]);
    try {
        render(<Modal open closeDisabled title="Saving campaign emotions" onClose={vi.fn()}>
            <fieldset disabled><input aria-label="Joy strength" /><button type="button">Suggest</button></fieldset>
            <details><summary>Rationale</summary><p>Saved reasons</p></details>
        </Modal>);
        const summary = screen.getByText("Rationale"); summary.focus();
        expect(fireEvent.keyDown(summary, { key: "Tab", shiftKey: true })).toBe(false);
        expect(document.activeElement).toBe(summary);
        expect(fireEvent.keyDown(summary, { key: "Tab" })).toBe(false);
        expect(document.activeElement).toBe(summary);
    } finally { layout.mockRestore(); }
});

function TourExample() {
    const [open, setOpen] = useState(false);
    return <MemoryRouter><button onClick={() => setOpen(true)}>Open tour</button>
        {open && <GuidedTour onClose={() => setOpen(false)} />}</MemoryRouter>;
}

it("keeps tour focus inside the spotlight and preserves it between steps", () => {
    const layout = vi.spyOn(HTMLElement.prototype, "getClientRects").mockReturnValue([{ width: 100, height: 30 }]);
    const animation = vi.spyOn(window, "requestAnimationFrame").mockReturnValue(1);
    const cancel = vi.spyOn(window, "cancelAnimationFrame").mockImplementation(() => {});
    try {
        render(<TourExample />);
        const opener = screen.getByRole("button", { name: "Open tour" });
        opener.focus(); fireEvent.click(opener);
        fireEvent.click(screen.getByRole("button", { name: "Show me around" }));
        const skip = screen.getByRole("button", { name: "Skip", exact: true });
        const next = screen.getByRole("button", { name: "Next" });
        expect(document.activeElement).toBe(skip);
        fireEvent.keyDown(skip, { key: "Tab", shiftKey: true });
        expect(document.activeElement).toBe(next);
        fireEvent.keyDown(next, { key: "Tab" });
        expect(document.activeElement).toBe(skip);
        next.focus(); fireEvent.click(next);
        expect(screen.getByRole("dialog", { name: "Guided tour, step 2 of 10" })).toBeTruthy();
        expect(document.activeElement).toBe(next);
        fireEvent.keyDown(next, { key: "Escape" });
        expect(screen.queryByRole("dialog")).toBeNull();
        expect(document.activeElement).toBe(opener);
    } finally { layout.mockRestore(); animation.mockRestore(); cancel.mockRestore(); }
});
