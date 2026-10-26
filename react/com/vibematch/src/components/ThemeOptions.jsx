import { useRef } from "react";
import { Check } from "lucide-react";
import { useTheme, applyTheme } from "../utils/theme";

// swatches are hardcoded hex, not var() - a card has to show off a theme you're
// NOT currently wearing, so it can't read the live custom properties
const THEMES = [
    { id: "classic", name: "Classic",   blurb: "Light and clear",                  ready: true, swatch: ["#f8f9ff", "#ffffff", "#000000", "#00668a"] },
    { id: "dark",    name: "Dark Mode", blurb: "Same but darker",                  ready: true, swatch: ["#0d1117", "#161b22", "#e6edf3", "#58a6ff"] },
    { id: "cyber",   name: "Cyber",     blurb: "2077",                             ready: true, swatch: ["#0a0e14", "#10151f", "#fcee0a", "#00e5ff"] },
    { id: "vibey",   name: "Vibey",     blurb: "Making VibeMatch even vibey-er",   ready: true, swatch: ["#fdf4ff", "#ffffff", "#7c3aed", "#db2777"] },
];

// the theme cards on their own, no popup around them - so the settings drawer can
// show them inline (the UI review said a popup-on-top-of-a-drawer was one layer too many)
export default function ThemeOptions() {
    // read what's already saved so reopening shows the right one ticked
    const theme = useTheme();
    const selected = THEMES.some(option => option.id === theme) ? theme : "classic";
    const options = useRef([]);

    function pick(theme) {
        applyTheme(theme.id);
    }

    function handleKey(event, index) {
        let next;
        if (["ArrowRight", "ArrowDown"].includes(event.key)) next = (index + 1) % THEMES.length;
        else if (["ArrowLeft", "ArrowUp"].includes(event.key)) next = (index + THEMES.length - 1) % THEMES.length;
        else if (event.key === "Home") next = 0;
        else if (event.key === "End") next = THEMES.length - 1;
        else return;
        event.preventDefault(); pick(THEMES[next]); options.current[next]?.focus();
    }

    return (
        <div className="theme-grid" role="radiogroup" aria-label="Theme">
            {THEMES.map((theme, index) => (
                <button
                    key={theme.id}
                    type="button"
                    role="radio"
                    ref={element => { options.current[index] = element; }}
                    tabIndex={selected === theme.id ? 0 : -1}
                    aria-checked={selected === theme.id}
                    className={selected === theme.id ? "theme-card theme-card--selected" : "theme-card"}
                    onClick={() => pick(theme)}
                    onKeyDown={event => handleKey(event, index)}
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
                </button>
            ))}
        </div>
    );
}
