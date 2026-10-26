import { useRef, useState } from "react";

export default function ExportButton({ children, onExport }) {
    const active = useRef(false);
    const [busy, setBusy] = useState(false);
    const [error, setError] = useState("");
    async function download() {
        if (active.current) return;
        active.current = true; setBusy(true); setError("");
        try { await onExport(); }
        catch { setError("The export could not be prepared. Please try again."); }
        finally { active.current = false; setBusy(false); }
    }
    return <span className="export-control">
        <button type="button" className="btn-secondary btn--compact" onClick={download} disabled={busy}>{busy ? `Preparing ${children}…` : children}</button>
        {error && <span role="alert" className="error-text">{error}</span>}
    </span>;
}
