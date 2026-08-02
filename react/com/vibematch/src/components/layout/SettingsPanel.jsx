import { useEffect, useState } from "react";
import { Palette } from "lucide-react";
import ThemePickerModal from "../ThemePickerModal";

// the panel that slides in from the right when you tap the gear. only has one button
// in it for now (themes), but it's the drawer everything settings-shaped goes in later
export default function SettingsPanel({ open, onClose }) {
    const [themesOpen, setThemesOpen] = useState(false);

    // escape closes the drawer, same deal as Modal. skipped while the theme picker is
    // up so one escape doesn't close both of them at once
    useEffect(() => {
        if (!open || themesOpen) return;
        const handleKey = (e) => {
            if (e.key === "Escape") onClose();
        };
        window.addEventListener("keydown", handleKey);
        return () => window.removeEventListener("keydown", handleKey);
    }, [open, themesOpen, onClose]);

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

                <button
                    className="btn-secondary"
                    type="button"
                    onClick={() => setThemesOpen(true)}
                    style={{ display: "flex", alignItems: "center", justifyContent: "center", gap: "0.5rem", width: "100%" }}
                >
                    <Palette size={16} /> THEMES
                </button>

                <p style={{ fontFamily: "var(--custom-badge)", fontSize: "11px", color: "var(--text)", lineHeight: 1.5 }}>
                    more settings coming — this is just the shell for now
                </p>
            </aside>

            <ThemePickerModal open={themesOpen} onClose={() => setThemesOpen(false)} />
        </>
    );
}
