import { useState } from "react";
import { fireEvent, render, screen } from "@testing-library/react";
import { expect, it, vi } from "vitest";
import Modal from "../components/screen elements/Modal";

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
