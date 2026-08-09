import { useEffect, useMemo, useState } from "react";
import {
    analyseYoutubeCandidate,
    apiErrorMessage,
    fetchCreators,
    syncYoutubeChannel,
} from "../controllers/youtubeController";

const INITIAL_STATUS = "READY";

export default function AnalyseCreatorPage() {
    const [mode, setMode] = useState("existing");
    const [query, setQuery] = useState("");
    const [creators, setCreators] = useState([]);
    const [creatorsLoading, setCreatorsLoading] = useState(false);
    const [selectedCreatorId, setSelectedCreatorId] = useState("");
    const [displayName, setDisplayName] = useState("");
    const [handle, setHandle] = useState("");
    const [maxVideos, setMaxVideos] = useState(10);
    const [status, setStatus] = useState(INITIAL_STATUS);
    const [candidate, setCandidate] = useState(null);
    const [analysis, setAnalysis] = useState(null);
    const [error, setError] = useState("");

    const selectedCreator = useMemo(
        () => creators.find((creator) => creator.id === selectedCreatorId) ?? null,
        [creators, selectedCreatorId],
    );
    const handleLocked = Boolean(selectedCreator?.youtubeHandle);
    const youtubeHandle = selectedCreator?.youtubeHandle ?? handle;
    const working = status === "DISCOVERING" || status === "ANALYSING";

    useEffect(() => {
        if (mode !== "existing") {
            return undefined;
        }

        let cancelled = false;
        const timer = window.setTimeout(async () => {
            setCreatorsLoading(true);
            try {
                const results = await fetchCreators(query);
                if (!cancelled) {
                    setCreators(results);
                }
            } catch (requestError) {
                if (!cancelled) {
                    setError(apiErrorMessage(requestError, "Could not load creators."));
                }
            } finally {
                if (!cancelled) {
                    setCreatorsLoading(false);
                }
            }
        }, 250);

        return () => {
            cancelled = true;
            window.clearTimeout(timer);
        };
    }, [mode, query]);

    function changeMode(nextMode) {
        setMode(nextMode);
        setSelectedCreatorId("");
        setDisplayName("");
        setHandle("");
        resetResult();
    }

    function resetResult() {
        setStatus(INITIAL_STATUS);
        setCandidate(null);
        setAnalysis(null);
        setError("");
    }

    async function startAnalysis(event) {
        event.preventDefault();
        setError("");
        setCandidate(null);
        setAnalysis(null);

        if (mode === "existing" && !selectedCreator) {
            setError("Choose an existing creator first.");
            return;
        }
        if (!youtubeHandle.trim()) {
            setError("Enter a YouTube handle or channel URL.");
            return;
        }
        const searchDepth = Number(maxVideos);
        if (!Number.isInteger(searchDepth) || searchDepth < 1 || searchDepth > 100) {
            setError("Uploads to check must be a whole number from 1 to 100.");
            return;
        }

        let discoveredCandidate = null;
        try {
            setStatus("DISCOVERING");
            const syncResult = await syncYoutubeChannel({
                handle: youtubeHandle,
                creatorId: mode === "existing" ? selectedCreator.id : null,
                displayName: mode === "new" ? displayName : null,
                maxVideos: searchDepth,
            });

            discoveredCandidate = syncResult.latestShortCandidate;
            if (!discoveredCandidate) {
                setStatus("NO_SHORT");
                return;
            }

            setCandidate(discoveredCandidate);
            setStatus("ANALYSING");
            const result = await analyseYoutubeCandidate(discoveredCandidate.id);
            setAnalysis(result);
            setStatus("COMPLETE");
        } catch (requestError) {
            if (discoveredCandidate) {
                setCandidate(discoveredCandidate);
            }
            setStatus("FAILED");
            setError(apiErrorMessage(requestError, "Creator analysis failed."));
        }
    }

    async function retryAnalysis() {
        if (!candidate) {
            return;
        }
        setError("");
        setStatus("ANALYSING");
        try {
            const result = await analyseYoutubeCandidate(candidate.id);
            setAnalysis(result);
            setStatus("COMPLETE");
        } catch (requestError) {
            setStatus("FAILED");
            setError(apiErrorMessage(requestError, "Gemini analysis failed again."));
        }
    }

    return (
        <main className="analyse-creator-page emotion-colours">
            <header className="analyse-creator-header">
                {/* kicker pill benched - the h1 already says this, just bigger */}
                {/* <div className="page-kicker">
                    <span className="page-kicker-dot" />
                    Creator intelligence
                </div> */}
                <h1>Analyse a Creator</h1>
                <p>Find a creator’s latest likely Short, analyse its emotional signals, and refresh their VibeMatch profile.</p>
            </header>

            {/* numbered chips dropped - still an ol so the order is there for screen readers */}
            <ol className="analysis-workflow" aria-label="Analysis workflow">
                <li>Find latest Short</li>
                <li>Analyse emotional cues</li>
                <li>Update creator profile</li>
            </ol>

            <form className="form-container analyse-creator-form" onSubmit={startAnalysis}>
                <div className="section-heading">
                    <div>
                        <p className="form-label">CREATOR SOURCE</p>
                        <h2>Choose who to analyse</h2>
                    </div>
                </div>
                <div className="creator-mode-picker" aria-label="Creator type">
                    <button
                        type="button"
                        className={mode === "existing" ? "pill-active" : "pill"}
                        onClick={() => changeMode("existing")}
                    >
                        EXISTING CREATOR
                    </button>
                    <button
                        type="button"
                        className={mode === "new" ? "pill-active" : "pill"}
                        onClick={() => changeMode("new")}
                    >
                        NEW CREATOR
                    </button>
                </div>

                {mode === "existing" ? (
                    <>
                        <label>
                            <span className="form-label">SEARCH CREATORS</span>
                            <input
                                className="form-input"
                                value={query}
                                onChange={(event) => setQuery(event.target.value)}
                                placeholder="Search by creator name"
                            />
                        </label>
                        <label>
                            <span className="form-label">CREATOR</span>
                            <select
                                className="form-input"
                                value={selectedCreatorId}
                                onChange={(event) => {
                                    setSelectedCreatorId(event.target.value);
                                    setHandle("");
                                    resetResult();
                                }}
                            >
                                <option value="">
                                    {creatorsLoading ? "Loading creators..." : "Select a creator"}
                                </option>
                                {creators.map((creator) => (
                                    <option key={creator.id} value={creator.id}>
                                        {creator.name}{creator.youtubeHandle ? ` — ${creator.youtubeHandle}` : ""}
                                    </option>
                                ))}
                            </select>
                        </label>
                    </>
                ) : (
                    <label>
                        <span className="form-label">DISPLAY NAME</span>
                        <input
                            className="form-input"
                            value={displayName}
                            onChange={(event) => setDisplayName(event.target.value)}
                            placeholder="Creator name (optional)"
                        />
                    </label>
                )}

                <div className="analyse-field-row">
                    <label className="analyse-field-grow">
                        <span className="form-label">YOUTUBE HANDLE OR CHANNEL URL</span>
                        <input
                            className="form-input"
                            value={youtubeHandle}
                            onChange={(event) => setHandle(event.target.value)}
                            placeholder="@creator or youtube.com/@creator"
                            disabled={handleLocked}
                        />
                        {handleLocked && (
                            <small>This creator’s linked YouTube channel is used automatically.</small>
                        )}
                    </label>
                    <label className="analyse-limit-field">
                        <span className="form-label">UPLOADS TO CHECK</span>
                        <input
                            className="form-input"
                            type="number"
                            min="1"
                            max="100"
                            value={maxVideos}
                            onChange={(event) => setMaxVideos(event.target.value)}
                        />
                    </label>
                </div>

                <button className="btn-primary analyse-submit" type="submit" disabled={working}>
                    {status === "DISCOVERING" && "FINDING LATEST SHORT..."}
                    {status === "ANALYSING" && "GEMINI IS ANALYSING..."}
                    {!working && "ANALYSE CREATOR →"}
                </button>
            </form>

            {status === "NO_SHORT" && (
                <section className="analysis-notice">
                    <h2>No likely Short found</h2>
                    <p>No public, non-live Short candidate appeared in the latest {maxVideos} uploads.</p>
                </section>
            )}

            {error && (
                <section className="analysis-notice analysis-error" role="alert">
                    <h2>Analysis could not finish</h2>
                    <p>{error}</p>
                    {candidate && (
                        <button className="btn-secondary" type="button" onClick={retryAnalysis}>
                            RETRY GEMINI ANALYSIS
                        </button>
                    )}
                </section>
            )}

            {candidate && (
                <CandidateResult candidate={candidate} analysis={analysis} status={status} />
            )}
        </main>
    );
}

function CandidateResult({ candidate, analysis, status }) {
    const scores = analysis?.scores ?? {};
    const profile = analysis?.creatorEmotionalProfile ?? {};

    return (
        <section className="analysis-results">
            <article className="candidate-card">
                {candidate.thumbnailUrl && (
                    <img src={candidate.thumbnailUrl} alt="" className="candidate-thumbnail" />
                )}
                <div>
                    <p className="form-label">LATEST SHORT CANDIDATE · {candidate.confidence} CONFIDENCE</p>
                    <h2>{candidate.title}</h2>
                    <a href={candidate.watchUrl} target="_blank" rel="noreferrer">
                        Watch on YouTube ↗
                    </a>
                    {status === "ANALYSING" && <p>Gemini is analysing the public URL…</p>}
                </div>
            </article>

            {analysis && (
                <>
                    <article className="analysis-panel">
                        <div className="analysis-heading-row">
                            <div>
                                <p className="form-label">CONTENT EMOTIONS</p>
                                <h2>Gemini analysis</h2>
                            </div>
                            {/* confidence badge benched - a model grading its own homework
                                isn't something to put in front of a brand
                            <span className="analysis-confidence">
                                {Math.round((analysis.confidence ?? 0) * 100)}% confidence
                            </span> */}
                        </div>
                        <EmotionGrid values={scores} />
                        {analysis.evidence?.length > 0 && (
                            <div className="analysis-copy-list">
                                <p className="form-label">EVIDENCE</p>
                                <ul>{analysis.evidence.map((item) => <li key={item}>{item}</li>)}</ul>
                            </div>
                        )}
                        {analysis.warnings?.length > 0 && (
                            <div className="analysis-copy-list analysis-warning-list">
                                <p className="form-label">WARNINGS</p>
                                <ul>{analysis.warnings.map((item) => <li key={item}>{item}</li>)}</ul>
                            </div>
                        )}
                    </article>

                    <article className="analysis-panel">
                        <p className="form-label">UPDATED CREATOR PROFILE</p>
                        <h2>{analysis.analysedContentCount} analysed content item{analysis.analysedContentCount === 1 ? "" : "s"}</h2>
                        <EmotionGrid values={profile} />
                        <p className="analysis-footnote">
                            Campaign matching will use this profile the next time Match is run.
                        </p>
                    </article>
                </>
            )}
        </section>
    );
}

function EmotionGrid({ values }) {
    return (
        <div className="emotion-score-grid">
            {Object.entries(values).map(([emotion, value]) => (
                <div
                    className="emotion-score"
                    key={emotion}
                    style={{ "--slider-colour": `var(--${emotion}, var(--secondary))` }}
                >
                    <span>{emotion}</span>
                    <strong>{Math.round((value ?? 0) * 100)}%</strong>
                    <div className="progress-track">
                        <div className="progress-fill" style={{ width: `${(value ?? 0) * 100}%` }} />
                    </div>
                </div>
            ))}
        </div>
    );
}
