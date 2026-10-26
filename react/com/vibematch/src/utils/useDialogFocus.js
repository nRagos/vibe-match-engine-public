/**
 * Keeps keyboard focus within an open dialog and restores the opening control.
 * Disclosure summaries participate in the focus order, and inherited disabled
 * controls are skipped while a save is in progress.
 *
 * @author Gabriel Chetty
 */
import { useEffect } from "react";

/** Shared focus, scrolling, and Escape behaviour for modal panels and the settings drawer. */
export default function useDialogFocus(panel, open, onClose, closeDisabled = false) {
    useEffect(() => {
        if (!open) return;
        const opener = document.activeElement;
        const overflow = document.body.style.overflow;
        document.body.style.overflow = "hidden";
        (panel.current?.querySelector("[data-modal-close]:not(:disabled)") ?? panel.current)?.focus({ preventScroll: true });
        return () => {
            document.body.style.overflow = overflow;
            if (opener?.isConnected) opener.focus?.({ preventScroll: true });
        };
    }, [open, panel]);

    useEffect(() => {
        if (!open) return;
        function handleKey(event) {
            if (event.key === "Escape" && !closeDisabled) onClose();
            if (event.key !== "Tab" || !panel.current) return;
            const controls = [...panel.current.querySelectorAll('button, a[href], input, select, textarea, iframe, summary, [tabindex]')]
                .filter(control => control.tabIndex >= 0 && !control.matches(":disabled") && control.getClientRects().length > 0);
            const first = controls[0], last = controls.at(-1);
            if (!first) { event.preventDefault(); panel.current.focus(); }
            else if (event.shiftKey && (document.activeElement === first || !panel.current.contains(document.activeElement))) {
                event.preventDefault(); last.focus();
            } else if (!event.shiftKey && (document.activeElement === last || !panel.current.contains(document.activeElement))) {
                event.preventDefault(); first.focus();
            }
        }
        window.addEventListener("keydown", handleKey);
        return () => window.removeEventListener("keydown", handleKey);
    }, [open, panel, onClose, closeDisabled]);
}
