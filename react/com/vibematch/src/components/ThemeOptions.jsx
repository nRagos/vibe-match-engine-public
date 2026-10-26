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

// colour-blindness affects about 1 in 12 men and 1 in 200 women, so it's worth more
// than a single afterthought theme. these 3 cover the common ground: protanopia and
// deuteranopia (red-green - together the vast majority of cases) and tritanopia
// (blue-yellow - rarer, but a genuinely different confusion, not a lesser version of
// the other two). the exact colours are picked and verified in index.css, not just
// eyeballed here - see the big comment above .theme="protanopia" for the maths.
// the multicolour "vibe"/"vibes" word is switched off in all three - see
// .rainbow-word in index.css - since letter-by-letter colour is exactly the kind
// of colour-only signal these themes exist to avoid
const COLOURBLIND_THEMES = [
    { id: "protanopia",   name: "Protanopia",   blurb: "Tuned for red-blindness",                     ready: true, swatch: ["#f6f8fa", "#ffffff", "#0e74af", "#bd490f"] },
    { id: "deuteranopia", name: "Deuteranopia", blurb: "Tuned for green-blindness, the most common",  ready: true, swatch: ["#faf8f5", "#ffffff", "#bd490f", "#0e74af"] },
    { id: "tritanopia",   name: "Tritanopia",   blurb: "Tuned for blue-yellow blindness",              ready: true, swatch: ["#f7f7f7", "#ffffff", "#cc1771", "#0b8264"] },
];

const ALL_THEMES = [...THEMES, ...COLOURBLIND_THEMES];

// one card, reused for both groups below
function ThemeCard({ theme, selected, onPick, inputRef, onKeyDown }) {
    return (
        <button
            type="button"
            role="radio"
            ref={inputRef}
            tabIndex={selected ? 0 : -1}
            aria-checked={selected}
            className={selected ? "theme-card theme-card--selected" : "theme-card"}
            onClick={onPick}
            onKeyDown={onKeyDown}
        >
            <div style={{ display: "flex", alignItems: "center", justifyContent: "space-between", gap: "0.5rem" }}>
                <span style={{ fontFamily: "var(--custom-heading)", fontWeight: 600, fontSize: "15px", color: "var(--text-h)" }}>
                    {theme.name}
                </span>
                {selected && <Check size={16} color="var(--text-h)" />}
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
    );
}

// the theme cards on their own, no popup around them - so the settings drawer can
// show them inline (the UI review said a popup-on-top-of-a-drawer was one layer too many)
export default function ThemeOptions() {
    // read what's already saved so reopening shows the right one ticked
    const theme = useTheme();
    const selected = ALL_THEMES.some(option => option.id === theme) ? theme : "classic";
    const options = useRef([]);

    function pick(theme) {
        applyTheme(theme.id);
    }

    function handleKey(event, index) {
        let next;
        if (["ArrowRight", "ArrowDown"].includes(event.key)) next = (index + 1) % ALL_THEMES.length;
        else if (["ArrowLeft", "ArrowUp"].includes(event.key)) next = (index + ALL_THEMES.length - 1) % ALL_THEMES.length;
        else if (event.key === "Home") next = 0;
        else if (event.key === "End") next = ALL_THEMES.length - 1;
        else return;
        event.preventDefault(); pick(ALL_THEMES[next]); options.current[next]?.focus();
    }

    function renderCard(theme, index) {
        return <ThemeCard key={theme.id} theme={theme} selected={selected === theme.id} onPick={() => pick(theme)}
            inputRef={element => { options.current[index] = element; }} onKeyDown={event => handleKey(event, index)} />;
    }

    return (
        <div role="radiogroup" aria-label="Theme">
            <div className="theme-grid">
                {THEMES.map(renderCard)}
            </div>

            <p className="form-label" style={{ marginTop: "1.25rem", marginBottom: "0.5rem" }}>
                Colour-vision friendly
            </p>
            <div className="theme-grid">
                {COLOURBLIND_THEMES.map((theme, index) => renderCard(theme, index + THEMES.length))}
            </div>
        </div>
    );
}
