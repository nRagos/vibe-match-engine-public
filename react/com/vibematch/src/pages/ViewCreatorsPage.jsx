import { ExitButton } from "../components/screen elements/Exit";
import { CreatorCard } from "../components/screen elements/Card";
import Modal from "../components/screen elements/Modal";
import RainbowWord from "../components/screen elements/RainbowWord";
import { useNavigate } from "react-router-dom";
import { useEffect, useState } from "react";
import { ChevronLeft, ChevronRight } from "lucide-react";
import { fetchCreatorsPage, deleteCreator } from "../controllers/creatorController";
import LoadingPage from "./LoadingPage";

// what the "per page" picker offers. all multiples of 3 so the 3-across grid
// fills evenly instead of leaving a ragged last row
const PAGE_SIZES = [15, 30, 60];
const DEFAULT_PAGE_SIZE = 15;

export default function ViewCreatorsPage() {
    const navigate = useNavigate();
    const [creators, setCreators] = useState([]);
    const [page, setPage] = useState(0);
    const [pageSize, setPageSize] = useState(DEFAULT_PAGE_SIZE);
    const [totalPages, setTotalPages] = useState(0);
    const [totalElements, setTotalElements] = useState(0);
    // which page+size the creators in state actually belong to. null = nothing loaded yet
    const [loadedKey, setLoadedKey] = useState(null);
    const [error, setError] = useState("");
    // bumping this forces a refetch of the SAME page+size after a delete - folded into
    // requestKey below so it goes through the one effect instead of a second code path
    const [reloadToken, setReloadToken] = useState(0);
    // the creator waiting on a confirm click, or null when the modal's closed
    const [confirmTarget, setConfirmTarget] = useState(null);
    // id of whichever creator's delete request is actually in flight right now
    const [deletingId, setDeletingId] = useState(null);
    // what's actually in the search box, updates on every keystroke
    const [searchInput, setSearchInput] = useState("");
    // the debounced version - this is what the fetch effect keys off, so we're not
    // firing a request per character typed
    const [query, setQuery] = useState("");

    // debounce searchInput into query, same 250ms interval AnalyseCreatorPage already uses
    useEffect(() => {
        const timer = window.setTimeout(() => {
            setQuery(searchInput);
            // page 3 of "everything" isn't page 3 of "everyone called nike" - start over
            setPage(0);
        }, 250);
        return () => window.clearTimeout(timer);
    }, [searchInput]);

    // derived, not state - "the data on screen isn't the page you asked for" IS the
    // loading condition, and deriving it keeps setState out of the effect body
    const requestKey = `${page}:${pageSize}:${reloadToken}:${query}`;
    const fetching = loadedKey !== requestKey;

    useEffect(() => {
        let cancelled = false;

        fetchCreatorsPage(page, pageSize, query)
            .then((result) => {
                if (cancelled) return;
                // asked past the end (someone got deleted?) - walk back and refetch
                if (page > Math.max(0, result.totalPages - 1)) {
                    setPage(Math.max(0, result.totalPages - 1));
                    return;
                }
                setCreators(result.creators);
                setTotalPages(result.totalPages);
                setTotalElements(result.totalElements);
                setError("");
                setLoadedKey(requestKey);
            })
            .catch(() => {
                if (cancelled) return;
                setError("Could not load creators.");
                setCreators([]); setTotalPages(0); setTotalElements(0);
                // mark it loaded anyway, otherwise the spinner never goes away
                setLoadedKey(requestKey);
            });

        return () => { cancelled = true; };
    }, [page, pageSize, query, requestKey]);

    function changePageSize(next) {
        setPageSize(next);
        // page 3 of 10-per-page isn't page 3 of 100-per-page, so start over
        setPage(0);
    }

    function openDeleteConfirm(creator) {
        setConfirmTarget(creator);
    }

    async function confirmDelete() {
        const target = confirmTarget;
        if (!target) return;
        setConfirmTarget(null);
        setDeletingId(target.id);
        try {
            await deleteCreator(target.id);
            setError("");
            // same page+size, fresh data
            setReloadToken(t => t + 1);
        } catch {
            setError("Could not delete that creator.");
        } finally {
            setDeletingId(null);
        }
    }

    if (loadedKey === null) return <LoadingPage />;

    // read the range off the page we've actually GOT, not the one we've asked for.
    // mixing the two makes the count flash a wrong range while a page is in flight
    const [loadedPage, loadedSize] = loadedKey.split(":").map(Number);
    const firstOnPage = loadedPage * loadedSize + 1;
    const lastOnPage = Math.min(firstOnPage + creators.length - 1, totalElements);

    return (
        <div style={{ position: "relative" }}>
            {/* nudged up a smidge so the x stops headbutting the top-right card */}
            <ExitButton style={{ top: "-0.3rem" }} />
            <h1 className="page-heading">View <RainbowWord word="Creators" rainbow /></h1>
            {error && <div className="request-error" role="alert"><p className="error-text">{error}</p>
                <button type="button" className="btn-secondary btn--compact" onClick={() => setReloadToken(value => value + 1)} disabled={fetching}>Try again</button>
            </div>}

            {/* own row, outside the totalElements gate below - a zero-result search
                must never hide the box that got it there */}
            <div className="campaign-search-row">
                <input
                    className="form-input"
                    type="search"
                    value={searchInput}
                    onChange={(e) => setSearchInput(e.target.value)}
                    placeholder="Search by creator name"
                    aria-label="Search creators by name"
                />
            </div>

            {totalElements > 0 && (
                <div className="campaign-toolbar">
                    <span className="campaign-count">
                        SHOWING {firstOnPage}–{lastOnPage} OF {totalElements}
                    </span>
                    <label className="campaign-page-size">
                        PER PAGE
                        <select
                            className="form-input"
                            value={pageSize}
                            onChange={(e) => changePageSize(Number(e.target.value))}
                        >
                            {PAGE_SIZES.map((n) => <option key={n} value={n}>{n}</option>)}
                        </select>
                    </label>
                </div>
            )}

            {/* dimmed rather than swapped for a spinner - the grid keeps its height so
                the pager underneath doesn't jump around while a page loads */}
            <div className="campaign-grid" aria-busy={fetching} inert={fetching} style={{ opacity: fetching ? 0.5 : 1 }}>
                {creators.map((creator) => (
                    <CreatorCard
                        key={creator.id}
                        creator={creator}
                        showScore={false}
                        // no campaign in state - that's what tells the profile page
                        // there's nothing to match against, so it hides the score
                        onClick={() => navigate('/creatorprofile', { state: { creator } })}
                        onDelete={() => openDeleteConfirm(creator)}
                        deleting={deletingId === creator.id}
                    />
                ))}
            </div>

            {!fetching && creators.length === 0 && !error && (
                <p className="vibe-tally-empty">
                    {query
                        ? `Nothing matching "${query}". Try a different name.`
                        : "No creators yet — analyse one and they'll show up here."}
                </p>
            )}

            {/* only bother with pager controls when there's more than one page */}
            {totalPages > 1 && (
                <div className="pager" style={{ justifyContent: "center", marginTop: "1.5rem" }}>
                    <button className="icon-btn" type="button" onClick={() => setPage(p => Math.max(0, p - 1))} disabled={page === 0 || fetching} aria-label="previous page">
                        <ChevronLeft size={16} />
                    </button>
                    <span>PAGE {loadedPage + 1} OF {totalPages}</span>
                    <button className="icon-btn" type="button" onClick={() => setPage(p => Math.min(totalPages - 1, p + 1))} disabled={page >= totalPages - 1 || fetching} aria-label="next page">
                        <ChevronRight size={16} />
                    </button>
                </div>
            )}

            <Modal
                open={confirmTarget !== null}
                onClose={() => setConfirmTarget(null)}
                title="Delete this creator?"
                subtitle={confirmTarget
                    ? `"${confirmTarget.name}" and their analysed content history, emotional profile, and shortlist scores across every campaign are gone for good — this can't be undone.`
                    : ""}
                maxWidth="480px"
            >
                <div style={{ display: "flex", justifyContent: "flex-end", gap: "0.75rem" }}>
                    <button className="btn-secondary" type="button" onClick={() => setConfirmTarget(null)}>
                        Cancel
                    </button>
                    {/* destructive, so it swaps the usual primary colour for error red - text still
                        borrows --on-primary, since that's already the themed "dark or light" pick
                        and plain white fails contrast on a couple of themes' error red */}
                    <button className="btn-primary" type="button" style={{ backgroundColor: "var(--error)", color: "var(--on-primary)" }} onClick={confirmDelete}>
                        Delete
                    </button>
                </div>
            </Modal>
        </div>
    );
}
