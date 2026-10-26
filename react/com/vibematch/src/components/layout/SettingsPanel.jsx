import { useEffect, useState } from "react";
import { ChevronDown, Palette, Compass } from "lucide-react";
import ThemeOptions from "../ThemeOptions";
// the separate theme popup is benched - themes live right inside the drawer now
// import ThemePickerModal from "../ThemePickerModal";

// just themes + the guided tour in here for now and maybe I'll put some other
// settings in here later
export default function SettingsPanel({ open, onClose, onStartTour }) {
    // themes start folded away, click the row to open them up (UI review idea)
    const [themesOpen, setThemesOpen] = useState(false);

    // esc closes the drawer
    useEffect(() => {
        if (!open) return;
        const handleKey = (e) => {
            if (e.key === "Escape") onClose();
        };
        window.addEventListener("keydown", handleKey);
        return () => window.removeEventListener("keydown", handleKey);
    }, [open, onClose]);

    if (!open) return null;

    return (
        <>
            {/* the dim bit behind the drawer - clicking it backs out */}
            <div className="settings-overlay" onClick={onClose} />

            <aside className="settings-drawer" role="dialog" aria-modal="true" aria-label="Settings">
                <div className="settings-drawer-header">
                    <h2 style={{ margin: 0 }}>Settings</h2>
                    <button
                        onClick={onClose}
                        aria-label="Close"
                        style={{
                            background: "transparent",
                            border: "none",
                            padding: "4px",
                            cursor: "pointer",
                            color: "var(--text)",
                            fontSize: "22px",
                            lineHeight: 1,
                        }}
                    >
                        ×
                    </button>
                </div>

                {/* collapsible section - the row is the toggle, the chevron flips when open */}
                <button
                    className="settings-section-toggle"
                    type="button"
                    aria-expanded={themesOpen}
                    aria-controls="settings-themes"
                    onClick={() => setThemesOpen(o => !o)}
                >
                    <span style={{ display: "flex", alignItems: "center", gap: "0.5rem" }}>
                        <Palette size={16} /> THEMES
                    </span>
                    <ChevronDown size={16} className={themesOpen ? "chevron chevron--open" : "chevron"} />
                </button>

                {themesOpen && (
                    <div id="settings-themes">
                        <ThemeOptions />
                    </div>
                )}

                {/* not a fold-out like themes - this one just hands off straight to the tour */}
                <button
                    className="settings-section-toggle"
                    type="button"
                    onClick={onStartTour}
                >
                    <span style={{ display: "flex", alignItems: "center", gap: "0.5rem" }}>
                        <Compass size={16} /> GUIDED TOUR
                    </span>
                </button>

                <p style={{ fontFamily: "var(--custom-badge)", fontSize: "11px", color: "var(--text)", lineHeight: 1.5 }}>
                    more settings coming — this is just the shell for now
                </p>
            </aside>
        </>
    );
}
