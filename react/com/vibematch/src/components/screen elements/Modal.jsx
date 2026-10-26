import { useId, useRef } from "react";
import useDialogFocus from "../../utils/useDialogFocus";

// the popup shell everything borrows - overlay, escape, click-outside. modals just bring content
export default function Modal({ open, onClose, title, subtitle, maxWidth = "744px", closeDisabled = false, children }) {
    const panel = useRef(null);
    const titleId = useId();
    useDialogFocus(panel, open, onClose, closeDisabled);

    if (!open) return null;

    return (
        <div
            role="dialog"
            aria-modal="true"
            aria-labelledby={titleId}
            onClick={() => { if (!closeDisabled) onClose(); }}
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
                        disabled={closeDisabled}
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
