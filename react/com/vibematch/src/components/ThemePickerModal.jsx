import { useState } from "react";
import { Check } from "lucide-react";
import Modal from "./screen elements/Modal";
import { getTheme, applyTheme } from "../utils/theme";

// no CSS behind these yet - write a [data-theme="cyber"] block in index.css and it just starts working
const THEMES = [
    { id: "classic", name: "Classic",   blurb: "The one you're looking at",        ready: true },
    { id: "dark",    name: "Dark Mode", blurb: "Same but darker",                  ready: false },
    { id: "cyber",   name: "Cyber",     blurb: "2077",                             ready: false },
    { id: "vibey",   name: "Vibey",     blurb: "Making VibeMatch even vibey-er",   ready: false },
];

export default function ThemePickerModal({ open, onClose }) {
    // read what's already saved so reopening the picker shows the right one ticked
    const [selected, setSelected] = useState(getTheme);

    function pick(theme) {
        applyTheme(theme.id);
        setSelected(theme.id);
    }

    // the note under the grid - only shows up when they picked something we havent built
    const pending = THEMES.find(t => t.id === selected && !t.ready);

    return (
        <Modal
            open={open}
            onClose={onClose}
            title="Pick a look"
            subtitle="Themes aren't hooked up yet"
            maxWidth="560px"
        >
            <div className="theme-grid">
                {THEMES.map(theme => (
                    <button
                        key={theme.id}
                        type="button"
                        className={selected === theme.id ? "theme-card theme-card--selected" : "theme-card"}
                        onClick={() => pick(theme)}
                        aria-pressed={selected === theme.id}
                    >
                        <div style={{ display: "flex", alignItems: "center", justifyContent: "space-between", gap: "0.5rem" }}>
                            <span style={{ fontFamily: "var(--custom-heading)", fontWeight: 600, fontSize: "15px", color: "var(--text-h)" }}>
                                {theme.name}
                            </span>
                            {selected === theme.id && <Check size={16} color="var(--text-h)" />}
                        </div>
                        <p style={{ fontFamily: "var(--custom-badge)", fontSize: "12px", color: "var(--text)", margin: "0.4rem 0 0", lineHeight: 1.5 }}>
                            {theme.blurb}
                        </p>
                        {/* honest badge beats a disabled button - pick it, we just warn you */}
                        {!theme.ready && (
                            <span className="pill" style={{ fontSize: "9px", marginTop: "0.6rem", display: "inline-block" }}>
                                COMING SOON
                            </span>
                        )}
                    </button>
                ))}
            </div>

            {pending && (
                <p style={{ fontFamily: "var(--custom-badge)", fontSize: "12px", color: "var(--text)", marginTop: "1rem", lineHeight: 1.5 }}>
                    "{pending.name}" is saved — it'll kick in once the theme is built.
                </p>
            )}
        </Modal>
    );
}
