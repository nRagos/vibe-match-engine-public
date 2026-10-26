import { ExitButton } from "../components/screen elements/Exit";
import { CampaignCard } from "../components/screen elements/Card";
import Modal from "../components/screen elements/Modal";
import RainbowWord from "../components/screen elements/RainbowWord";
import { useNavigate } from "react-router-dom";
import { useEffect, useRef, useState } from "react";
import CampaignEmotionEditor from "../components/CampaignEmotionEditor";
import { ChevronLeft, ChevronRight } from "lucide-react";
import { fetchCampaigns, deleteCampaign } from "../controllers/campaignController";
import LoadingPage from "./LoadingPage";

// what the "per page" picker offers. 15 first because that's the default
const PAGE_SIZES = [15, 30, 60];
const DEFAULT_PAGE_SIZE = 15;

export default function ViewCampaignsPage() {
    const navigate = useNavigate();
    const [campaigns, setCampaigns] = useState([]);
    const [editingCampaign, setEditingCampaign] = useState(null);
    const [savedCampaign, setSavedCampaign] = useState(null);
    const listRequest = useRef(0);
    const [page, setPage] = useState(0);
    const [pageSize, setPageSize] = useState(DEFAULT_PAGE_SIZE);
    const [totalPages, setTotalPages] = useState(0);
    const [totalElements, setTotalElements] = useState(0);
    // which page+size the campaigns in state actually belong to. null = nothing loaded yet
    const [loadedKey, setLoadedKey] = useState(null);
    const [error, setError] = useState("");
    // bumping this forces a refetch of the SAME page+size after a delete - folded into
    // requestKey below so it goes through the one effect instead of a second code path
    const [reloadToken, setReloadToken] = useState(0);
    // the campaign waiting on a confirm click, or null when the modal's closed
    const [confirmTarget, setConfirmTarget] = useState(null);
    // id of whichever campaign's delete request is actually in flight right now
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
            // page 3 of "everything" isn't page 3 of "everything called nike" - start over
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
        const request = ++listRequest.current;

        fetchCampaigns(page, pageSize, query)
            .then((result) => {
                if (cancelled || request !== listRequest.current) return;
                // asked past the end (someone deleted campaigns?) - walk back and refetch
                if (page > Math.max(0, result.totalPages - 1)) {
                    setPage(Math.max(0, result.totalPages - 1));
                    return;
                }
                setCampaigns(result.campaigns);
                setTotalPages(result.totalPages);
                setTotalElements(result.totalElements);
                setError("");
                setLoadedKey(requestKey);
            })
            .catch(() => {
                if (cancelled || request !== listRequest.current) return;
                setError("Could not load campaigns.");
                setCampaigns([]); setTotalPages(0); setTotalElements(0);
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

    function openDeleteConfirm(campaign) {
        setConfirmTarget(campaign);
    }

    function handleEmotionsSaved(updated, { emotionsChanged }) {
        listRequest.current++;
        setCampaigns(previous => previous.map(campaign => campaign.id === updated.id ? updated : campaign));
        setSavedCampaign({ campaign: updated, emotionsChanged });
        setError("");
        setReloadToken(value => value + 1);
    }

    async function confirmDelete() {
        const target = confirmTarget;
        if (!target) return;
        setConfirmTarget(null);
        setDeletingId(target.id);
        try {
            await deleteCampaign(target.id);
            setError("");
            // same page+size, fresh data
            setReloadToken(t => t + 1);
        } catch {
            setError("Could not delete that campaign.");
        } finally {
            setDeletingId(null);
        }
    }

    if (loadedKey === null) return <LoadingPage />;

    // read the range off the page we've actually GOT, not the one we've asked for.
    // mixing the two makes the count flash a wrong range while a page is in flight
    const [loadedPage, loadedSize] = loadedKey.split(":").map(Number);
    const firstOnPage = loadedPage * loadedSize + 1;
    const lastOnPage = Math.min(firstOnPage + campaigns.length - 1, totalElements);

    return (
        <div style={{ position: "relative" }}>
            {/* nudged up a smidge so the x stops headbutting the top-right card */}
            <ExitButton style={{ top: "-0.3rem" }} />
            <h1 className="page-heading">View <RainbowWord word="Campaigns" rainbow /></h1>
            {error && <div className="request-error" role="alert"><p className="error-text">{error}</p>
                <button type="button" className="btn-secondary btn--compact" onClick={() => setReloadToken(value => value + 1)} disabled={fetching}>Try again</button>
            </div>}
            {savedCampaign && <div className="campaign-emotion-save-notice" role="status">
                <span>{savedCampaign.emotionsChanged ? "Campaign emotions saved. Run matching to refresh its shortlist." : "Campaign emotion rationale saved. Existing matches have been kept."}</span>
                <button className="btn-secondary btn--compact" type="button" onClick={() => navigate("/creatorshortlist", {
                    state: { campaign: savedCampaign.campaign, emotionsUpdated: savedCampaign.emotionsChanged },
                })}>Open shortlist</button>
            </div>}

            {/* own row, outside the totalElements gate below - a zero-result search
                must never hide the box that got it there */}
            <div className="campaign-search-row">
                <input
                    className="form-input"
                    type="search"
                    value={searchInput}
                    onChange={(e) => setSearchInput(e.target.value)}
                    placeholder="Search by campaign name"
                    aria-label="Search campaigns by name"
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
                {campaigns.map((campaign) => (
                    <CampaignCard
                        key={campaign.id}
                        {...campaign}
                        onClick={() => navigate('/creatorshortlist', { state: { campaign } })}
                        onDelete={() => openDeleteConfirm(campaign)}
                        onEditEmotions={() => setEditingCampaign(campaign)}
                        deleting={deletingId === campaign.id}
                    />
                ))}
            </div>

            {!fetching && campaigns.length === 0 && !error && (
                <p className="vibe-tally-empty">
                    {query
                        ? `Nothing matching "${query}". Try a different name.`
                        : "No campaigns yet — make one and it'll show up here."}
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

            {editingCampaign && <CampaignEmotionEditor key={editingCampaign.id} campaign={editingCampaign}
                onSaved={handleEmotionsSaved} onClose={() => setEditingCampaign(null)} />}
            <Modal
                open={confirmTarget !== null}
                onClose={() => setConfirmTarget(null)}
                title="Delete this campaign?"
                subtitle={confirmTarget ? `"${confirmTarget.campaignName}" and its shortlist scores are gone for good — this can't be undone.` : ""}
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
