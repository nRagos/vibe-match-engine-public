import { useState } from "react";
import { createPortal } from "react-dom";
import { Info } from "lucide-react";
import HowScoreIsCalculatedModal from "../HowScoreIsCalculatedModal";

// little (i) that sits next to any match score and opens the "how is this scored" popup.
// the panel kept asking, so now the score explains itself wherever it shows up
export default function ScoreInfoButton({ size = 14 }) {
    const [open, setOpen] = useState(false);

    return (
        // this wrapper eats every click - the button AND the popup live inside clickable
        // cards, and react bubbles clicks through portals too, so without it closing the
        // popup would also open the creator's profile. sneaky
        <span onClick={(e) => e.stopPropagation()} style={{ display: "inline-flex" }}>
            <button
                type="button"
                className="icon-btn"
                aria-label="How is this score calculated?"
                title="How is this scored?"
                onClick={() => setOpen(true)}
                style={{ padding: "2px" }}
            >
                <Info size={size} />
            </button>
            {/* portalled out to <body> - cards lift with transform on hover, and a transform
                turns position:fixed into "fixed to the card", squishing the popup inside it */}
            {createPortal(
                <HowScoreIsCalculatedModal open={open} onClose={() => setOpen(false)} />,
                document.body,
            )}
        </span>
    );
}
