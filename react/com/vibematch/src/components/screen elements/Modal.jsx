import { useEffect, useRef } from "react";

// the popup shell everything borrows - overlay, escape, click-outside. modals just bring content
export default function Modal({ open, onClose, title, subtitle, maxWidth = "744px", children }) {
    const panel = useRef(null);
    useEffect(() => {
        if (!open) return;
        const opener = document.activeElement;
        (panel.current?.querySelector("[data-modal-close]") ?? panel.current)?.focus({ preventScroll: true });
        return () => { if (opener?.isConnected) opener.focus?.({ preventScroll: true }); };
    }, [open]);

    // escape to close, and only while we're open so listeners don't pile up
    useEffect(() => {
        if (!open) return;
        const handleKey = (e) => {
            if (e.key === "Escape") onClose();
            if (e.key !== "Tab") return;
            const controls = [...panel.current.querySelectorAll('button, a[href], input, select, textarea, iframe, [tabindex]')]
                .filter(control => control.tabIndex >= 0 && !control.disabled && control.getClientRects().length > 0);
            const first = controls[0], last = controls.at(-1);
            if (!first) { e.preventDefault(); panel.current.focus(); }
            else if (e.shiftKey && (document.activeElement === first || !panel.current.contains(document.activeElement))) {
                e.preventDefault(); last.focus();
            } else if (!e.shiftKey && (document.activeElement === last || !panel.current.contains(document.activeElement))) {
                e.preventDefault(); first.focus();
            }
        };
        window.addEventListener("keydown", handleKey);
        return () => window.removeEventListener("keydown", handleKey);
    }, [open, onClose]);

    if (!open) return null;

    // aria-labelledby needs something to point at. safe to hardcode - we swap modals, never stack them
    const titleId = "modal-title";

    return (
        <div
            role="dialog"
            aria-modal="true"
            aria-labelledby={titleId}
            onClick={onClose}
            style={{
                position: "fixed",
                inset: 0,
                background: "rgba(0,0,0,0.5)",
                display: "flex",
                alignItems: "center",
                justifyContent: "center",
                padding: "20px",
                zIndex: 1000,
            }}
        >
            {/* stopPropagation so clicking INSIDE the box doesn't count as clicking outside it */}
            <div
                ref={panel}
                tabIndex={-1}
                onClick={(e) => e.stopPropagation()}
                style={{
                    background: "var(--surface-container-low)",
                    borderRadius: "14px",
                    width: "100%",
                    maxWidth,
                    border: "0.5px solid var(--border)",
                    // some of these get tall - let them scroll instead of running off the screen
                    maxHeight: "85vh",
                    overflowY: "auto",
                }}
            >
                {/* header */}
                <div
                    style={{
                        display: "flex",
                        justifyContent: "space-between",
                        alignItems: "flex-start",
                        padding: "22px 26px 20px",
                        borderBottom: "0.5px solid var(--border)",
                    }}
                >
                    <div>
                        <h3
                            id={titleId}
                            style={{
                                fontFamily: "var(--custom-heading)",
                                fontSize: "20px",
                                fontWeight: 500,
                                margin: subtitle ? "0 0 4px" : 0,
                                color: "var(--text-h)",
                                letterSpacing: "-0.01em",
                            }}
                        >
                            {title}
                        </h3>
                        {subtitle && (
                            <p
                                style={{
                                    fontFamily: "var(--custom-explainer)",
                                    fontSize: "14px",
                                    color: "var(--text)",
                                    margin: 0,
                                    lineHeight: 1.5,
                                }}
                            >
                                {subtitle}
                            </p>
                        )}
                    </div>
                    <button
                        data-modal-close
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

                {/* body - whatever the caller handed us */}
                <div style={{ padding: "20px 26px 22px" }}>{children}</div>
            </div>
        </div>
    );
}
