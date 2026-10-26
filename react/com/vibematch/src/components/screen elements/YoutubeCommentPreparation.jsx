/**
 * Shows comment preparation status while a Short is open.
 * Collection starts only on request; polling stops on terminal status or unmount.
 * Prepared audience comments remain separate from the creator emotion profile.
 *
 * @author Gabriel Chetty
 */
import { useEffect, useState } from "react";
import {
    apiErrorMessage,
    fetchYoutubeCommentPreparation,
    prepareYoutubeComments,
} from "../../controllers/youtubeController";

const active = status => status === "QUEUED" || status === "FETCHING";

// Mounted only while the Short modal is open. Collection continues on the server.
export default function YoutubeCommentPreparation({ candidateId }) {
    const [preparation, setPreparation] = useState(null);
    const [loading, setLoading] = useState(true);
    const [submitting, setSubmitting] = useState(false);
    const [error, setError] = useState("");
    const [refresh, setRefresh] = useState(0);

    useEffect(() => {
        let cancelled = false;
        let timer;
        const controller = new AbortController();
        async function load() {
            try {
                const next = await fetchYoutubeCommentPreparation(candidateId, controller.signal);
                if (cancelled) return;
                setPreparation(next);
                setError("");
                setLoading(false);
                if (active(next.status)) timer = setTimeout(load, 2000);
            } catch (failure) {
                if (cancelled) return;
                setError(apiErrorMessage(failure, "Could not check comment preparation. Reopen this Short to retry."));
                setLoading(false);
            }
        }
        load();
        return () => {
            cancelled = true;
            controller.abort();
            clearTimeout(timer);
        };
    }, [candidateId, refresh]);

    async function prepare() {
        setSubmitting(true);
        setError("");
        try {
            const next = await prepareYoutubeComments(candidateId);
            setPreparation(next);
            setRefresh(value => value + 1);
        } catch (failure) {
            setError(apiErrorMessage(failure, "Could not prepare comments. Please try again."));
        } finally {
            setSubmitting(false);
        }
    }

    const busy = submitting || active(preparation?.status);
    const dataset = preparation?.dataset;
    const ready = !busy && preparation?.status === "READY" && dataset;
    const failed = preparation?.status === "FAILED";

    return (
        <div style={{ marginTop: "1rem" }}>
            <button type="button" className="btn-secondary" disabled={loading || busy} onClick={prepare}>
                {busy ? "Preparing comments…" : "Analyse comments"}
            </button>
            <div role="status" aria-live="polite" style={{ fontSize: "13px", marginTop: "0.5rem" }}>
                {busy && <p>Preparing comments…</p>}
                {ready && (
                    <>
                        <p>{dataset.commentCount > 0 ? "Ready for analysis" : dataset.sampled ? "No comments prepared" : "No comments found"}</p>
                        <p>
                            {dataset.commentCount} top-level comments
                            {dataset.sampled ? " · Recent sample" : ""}
                            {" · "}{new Date(dataset.collectedAt).toLocaleString()}
                        </p>
                        <p>Emotion analysis is not available yet.</p>
                    </>
                )}
                {failed && <p>{preparation.failureDetails || "Comment preparation failed. Please retry."}</p>}
                {failed && dataset && <p>The previously prepared dataset is still available.</p>}
                {preparation?.status === "EXPIRED" && <p>Prepared comments have expired. Collect a fresh sample to continue.</p>}
                {error && <p role="alert">{error}</p>}
            </div>
        </div>
    );
}
