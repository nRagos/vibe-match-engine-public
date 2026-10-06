import { useState } from "react";
import { Check } from "lucide-react";
import Modal from "./screen elements/Modal";
import { getTheme, applyTheme } from "../utils/theme";

// swatches are hardcoded hex, not var() - a card has to show off a theme you're
// NOT currently wearing, so it can't read the live custom properties
const THEMES = [
    { id: "classic", name: "Classic",   blurb: "The one you're looking at",        ready: true, swatch: ["#f8f9ff", "#ffffff", "#000000", "#00668a"] },
    { id: "dark",    name: "Dark Mode", blurb: "Same but darker",                  ready: true, swatch: ["#0d1117", "#161b22", "#e6edf3", "#58a6ff"] },
    { id: "cyber",   name: "Cyber",     blurb: "2077",                             ready: true, swatch: ["#0a0e14", "#10151f", "#fcee0a", "#00e5ff"] },
    { id: "vibey",   name: "Vibey",     blurb: "Making VibeMatch even vibey-er",   ready: true, swatch: ["#fdf4ff", "#ffffff", "#7c3aed", "#db2777"] },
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
            subtitle="Changes the whole app, right away"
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
                        <div style={{ display: "flex", gap: "0.3rem", marginTop: "0.6rem" }}>
                            {theme.swatch.map((hex, i) => (
                                <span
                                    key={i}
                                    style={{
                                        width: "16px",
                                        height: "16px",
                                        borderRadius: "5px",
                                        background: hex,
                                        border: "1px solid rgba(0, 0, 0, 0.15)",
                                    }}
                                />
                            ))}
                        </div>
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
