import { analyseCandidateSequence } from "../utils/analysisSequence";
import { useEffect, useMemo, useRef, useState } from "react";
import { ExitButton } from "../components/screen elements/Exit";
import RainbowWord from "../components/screen elements/RainbowWord";
import {
    analyseWithStream,
    apiErrorMessage,
    fetchCreators,
    syncYoutubeChannel,
} from "../controllers/youtubeController";
import {
    EMOTION_KEYS,
} from "../components/screen elements/emotionHeatmapConfig";
import MultimodalAnalysisPanel from "../components/MultimodalAnalysisPanel";

const INITIAL_STATUS = "READY";

/**
 * Runs the creator-analysis workflow from YouTube discovery through Gemini scoring,
 * then presents the latest content signals and the creator's refreshed profile.
 *
 * @author Gabriel Chetty
 * @version 2.0
 * @since 2026-08-09
 */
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
    const [candidates, setCandidates] = useState([]);
    const [candidate, setCandidate] = useState(null);
    const [analysis, setAnalysis] = useState(null);
    const [analysisIndex, setAnalysisIndex] = useState(0);
    const [reconnecting, setReconnecting] = useState(false);
    const [error, setError] = useState("");

    // Live multimodal progress for the current Short, driven by the SSE stream
    const [multimodalStage, setMultimodalStage] = useState("idle");
    const [geminiScores, setGeminiScores] = useState(null);
    const [geminiSkipped, setGeminiSkipped] = useState(false);
    const [imentivVisualScores, setImentivVisualScores] = useState(null);
    const [imentivVisualSkipped, setImentivVisualSkipped] = useState(false);
    const [fallbackStarted, setFallbackStarted] = useState(false);
    const [sourceStatuses, setSourceStatuses] = useState({});
    const [geminiElapsedMs, setGeminiElapsedMs] = useState(null);
    const [imentivScores, setImentivScores] = useState(null);
    const [imentivElapsedMs, setImentivElapsedMs] = useState(null);
    const [imentivSkipped, setImentivSkipped] = useState(false);
    const [imentivSkipReason, setImentivSkipReason] = useState(null);
    const [textScores, setTextScores] = useState(null);
    const [textElapsedMs, setTextElapsedMs] = useState(null);
    const [textSkipped, setTextSkipped] = useState(false);
    const [textSkipReason, setTextSkipReason] = useState(null);
    const [aggregatedScores, setAggregatedScores] = useState(null);
    const [signalWeights, setSignalWeights] = useState(null);
    // tracks the open stream so a resubmission closes any previous one instead of
    // leaving it running in the background
    const eventSourceRef = useRef(null);
    const operationRef = useRef(null);
    useEffect(() => () => { operationRef.current?.abort(); eventSourceRef.current?.close(); }, []);

    const selectedCreator = useMemo(
        () => creators.find((creator) => creator.id === selectedCreatorId) ?? null,
        [creators, selectedCreatorId],
    );
    // a linked channel is the source of truth for an existing creator, so the
    // handle stays locked instead of letting this analysis silently relink them.
    const handleLocked = Boolean(selectedCreator?.youtubeHandle);
    const youtubeHandle = selectedCreator?.youtubeHandle ?? handle;
    // discovery and Gemini analysis are separate states, but both must block a
    // second submission while the current workflow owns the result state.
    const working = status === "DISCOVERING" || status === "ANALYSING";

    // wait for a short pause in typing before searching. cleanup clears a pending
    // timer and makes an already-running response harmless after the query changes.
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
        operationRef.current?.abort();
        setStatus(INITIAL_STATUS);
        setAnalysisIndex(0);
        setCandidates([]);
        setCandidate(null);
        setAnalysis(null);
        setError("");
        resetMultimodalState();
    }

    function resetMultimodalState() {
        eventSourceRef.current?.close();
        eventSourceRef.current = null;
        setReconnecting(false);
        setMultimodalStage("idle");
        setGeminiScores(null);
        setGeminiSkipped(false);
        setImentivVisualScores(null);
        setImentivVisualSkipped(false);
        setFallbackStarted(false);
        setSourceStatuses({});
        setGeminiElapsedMs(null);
        setImentivScores(null);
        setImentivElapsedMs(null);
        setImentivSkipped(false);
        setImentivSkipReason(null);
        setTextScores(null);
        setTextElapsedMs(null);
        setTextSkipped(false);
        setTextSkipReason(null);
        setAggregatedScores(null);
        setSignalWeights(null);
    }

    // opens the real time multimodal stream for one candidate, closing any previous
    // stream first so a resubmission never leaves an old connection running
    function openMultimodalStream(candidateId, signal) {
        signal.throwIfAborted();
        eventSourceRef.current?.close();
        setAnalysis(null);
        setReconnecting(false);
        setMultimodalStage("processing");
        setGeminiScores(null);
        setGeminiSkipped(false);
        setImentivVisualScores(null);
        setImentivVisualSkipped(false);
        setFallbackStarted(false);
        setSourceStatuses({});
        setGeminiElapsedMs(null);
        setImentivScores(null);
        setImentivElapsedMs(null);
        setImentivSkipped(false);
        setImentivSkipReason(null);
        setTextScores(null);
        setTextElapsedMs(null);
        setTextSkipped(false);
        setTextSkipReason(null);
        setAggregatedScores(null);
        setSignalWeights(null);

        return new Promise((resolve, reject) => {
            const cancel = () => { eventSourceRef.current?.close(); reject(new DOMException("Analysis view closed", "AbortError")); };
            signal.addEventListener("abort", cancel, { once: true });
            const callbacks = {
                onStarted: () => setMultimodalStage("processing"),
                onReconnecting: () => setReconnecting(true),
                onGeminiComplete: (data) => {
                    setGeminiScores(data.scores);
                    setGeminiElapsedMs(data.elapsedMs);
                    setMultimodalStage("gemini-done");
                },
                onGeminiSkipped: () => setGeminiSkipped(true),
                onImentivFallbackStarted: () => {
                    setFallbackStarted(true);
                    setGeminiSkipped(true);
                    setMultimodalStage("imentiv-fallback");
                },
                onImentivVisualComplete: (data) => setImentivVisualScores(data.scores),
                onImentivVisualSkipped: (data) => {
                    setImentivVisualSkipped(true);
                    setSourceStatuses(previous => ({ ...previous, imentivVisual: data.reason }));
                },
                onImentivComplete: (data) => {
                    setImentivScores(data.scores);
                    setImentivElapsedMs(data.elapsedMs);
                },
                onImentivSkipped: (data) => {
                    setImentivSkipped(true);
                    setImentivSkipReason(data.reason);
                },
                onTextComplete: (data) => {
                    setTextScores(data.scores);
                    setTextElapsedMs(data.elapsedMs);
                },
                onTextSkipped: (data) => {
                    setTextSkipped(true);
                    setTextSkipReason(data.reason);
                },
                onAggregationComplete: (data) => {
                    setReconnecting(false);
                    // Cached replay and the final snapshot are authoritative if progress was missed.
                    if (data.providerScores) {
                        const statuses = data.sourceStatuses ?? {};
                        const recorded = key => statuses[key] === "READY" ? data.providerScores[key] : null;
                        setGeminiScores(recorded("gemini"));
                        setGeminiSkipped(statuses.gemini !== "READY");
                        setImentivVisualScores(recorded("imentivVisual"));
                        setImentivVisualSkipped(Boolean(statuses.imentivVisual) && statuses.imentivVisual !== "READY");
                        setFallbackStarted(Boolean(statuses.imentivVisual) && !["SKIPPED", "DISABLED"].includes(statuses.imentivVisual));
                        setImentivScores(recorded("imentivAudio"));
                        setImentivSkipped(statuses.imentivAudio !== "READY");
                        setTextScores(recorded("imentivText"));
                        setTextSkipped(statuses.imentivText !== "READY");
                    }
                    setSourceStatuses(data.sourceStatuses ?? {});
                    setAnalysis(data);
                    setAggregatedScores(data.contentScores);
                    setSignalWeights(data.effectiveWeights);
                    setMultimodalStage("aggregated");
                    eventSourceRef.current?.close();
                    signal.removeEventListener("abort", cancel);
                    resolve(data);
                },
                onFailed: (data) => {
                    setReconnecting(false);
                    setError(data.error || data.message || "Analysis stream failed.");
                    setMultimodalStage("idle");
                    signal.removeEventListener("abort", cancel);
                    reject(new Error(data.error || data.message || "Analysis failed."));
                },
            };
            // Closing a view can race a queued browser event; ignore callbacks from that operation.
            eventSourceRef.current = analyseWithStream(candidateId, Object.fromEntries(
                Object.entries(callbacks).map(([name, callback]) => [name, data => { if (!signal.aborted) callback(data); }]),
            ));
        });
    }

    const resolvedMultimodalStage = multimodalStage !== "idle" && (geminiScores || imentivVisualScores || (fallbackStarted && imentivVisualSkipped)) &&
        (imentivScores || imentivSkipped) && (textScores || textSkipped) && !aggregatedScores
        ? "all-models-done" : multimodalStage;

    function analyseInOrder(videos, signal) {
        return analyseCandidateSequence(videos, (id, index) => {
            setCandidate(videos.find(video => video.id === id));
            setAnalysisIndex(index + 1);
            return openMultimodalStream(id, signal);
        }, signal);
    }

    async function startAnalysis(event) {
        event.preventDefault();
        setError("");
        setAnalysisIndex(0);
        setCandidates([]);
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

        operationRef.current?.abort();
        const operation = new AbortController();
        operationRef.current = operation;
        try {
            setStatus("DISCOVERING");
            const syncResult = await syncYoutubeChannel({
                handle: youtubeHandle,
                creatorId: mode === "existing" ? selectedCreator.id : null,
                displayName: mode === "new" ? displayName : null,
                maxVideos: searchDepth,
            });

            if (operation.signal.aborted) return;

            // newer sync responses return every likely Short. keep the legacy
            // latest-only field as a compatibility fallback for older backends.
            const discoveredCandidates = syncResult.shortCandidates?.length
                ? syncResult.shortCandidates
                : (syncResult.latestShortCandidate ? [syncResult.latestShortCandidate] : []);
            if (discoveredCandidates.length === 0) {
                setStatus("NO_SHORT");
                return;
            }

            // sync candidates arrive oldest to newest, matching the order the batch
            // analyser uses for profile weighting; the final item drives the latest card.
            const latestCandidate = discoveredCandidates[discoveredCandidates.length - 1];
            setCandidates(discoveredCandidates);
            setCandidate(latestCandidate);
            setStatus("ANALYSING");

            const result = await analyseInOrder(discoveredCandidates, operation.signal);
            setAnalysis(result);
            setStatus("COMPLETE");
        } catch (requestError) {
            if (operation.signal.aborted) return;
            // Retain discovery and the failed candidate so retry can reuse saved work.
            setStatus("FAILED");
            setError(apiErrorMessage(requestError, requestError.message || "Creator analysis failed."));
        }
    }

    // discovery already succeeded at this point, so retry only repeats the ordered
    // analysis and leaves the YouTube sync/quota-consuming step alone.
    async function retryAnalysis() {
        if (candidates.length === 0) {
            return;
        }
        setError("");
        setStatus("ANALYSING");
        operationRef.current?.abort();
        const operation = new AbortController();
        operationRef.current = operation;
        try {
            const result = await analyseInOrder(candidates, operation.signal);
            setCandidate(candidates[candidates.length - 1]);
            setAnalysis(result);
            setStatus("COMPLETE");
        } catch (requestError) {
            if (operation.signal.aborted) return;
            setStatus("FAILED");
            setError(apiErrorMessage(requestError, requestError.message || "Analysis failed again."));
        }
    }

    return (
        <div className="analyse-creator-page emotion-colours" style={{ position: "relative" }}>
            <header className="analyse-creator-header">
                {/* the × sits in the heading row so the intro copy gets full width on phones */}
                <div className="page-header-row">
                    <h1>Analyse a <RainbowWord word="Creator" rainbow /></h1>
                    <ExitButton />
                </div>
                <p>Find a creator’s recent likely Shorts, analyse them chronologically, and refresh their weighted VibeMatch profile.</p>
            </header>

            {/* numbered chips dropped - still an ol so the order is there for screen readers */}
            <ol className="analysis-workflow" aria-label="Analysis workflow">
                <li>Find recent Shorts</li>
                <li>Analyse oldest to newest</li>
                <li>Update weighted profile</li>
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
                            <small>This creator's linked YouTube channel is used automatically.</small>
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

                <button className="btn-primary btn-primary--card2 analyse-submit" type="submit" disabled={working}>
                    {status === "DISCOVERING" && "FINDING RECENT SHORTS..."}
                    {status === "ANALYSING" && `ANALYSING SHORT ${analysisIndex} OF ${candidates.length}...`}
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
                            RETRY SHORT ANALYSES
                        </button>
                    )}
                </section>
            )}

            {candidate && (
                <CandidateResult
                    candidate={candidate}
                    analysis={analysis}
                    status={status}
                    batchSize={candidates.length}
                    analysisIndex={analysisIndex}
                    reconnecting={reconnecting}
                    multimodalStage={resolvedMultimodalStage}
                    geminiScores={geminiScores}
                    geminiSkipped={geminiSkipped}
                    imentivVisualScores={imentivVisualScores}
                    imentivVisualSkipped={imentivVisualSkipped}
                    fallbackStarted={fallbackStarted}
                    sourceStatuses={sourceStatuses}
                    geminiElapsedMs={geminiElapsedMs}
                    imentivScores={imentivScores}
                    imentivElapsedMs={imentivElapsedMs}
                    imentivSkipped={imentivSkipped}
                    imentivSkipReason={imentivSkipReason}
                    textScores={textScores}
                    textElapsedMs={textElapsedMs}
                    textSkipped={textSkipped}
                    textSkipReason={textSkipReason}
                    aggregatedScores={aggregatedScores}
                    signalWeights={signalWeights}
                />
            )}
        </div>
    );
}

function CandidateResult({
    candidate,
    analysis,
    status,
    batchSize,
    analysisIndex,
    reconnecting,
    multimodalStage,
    geminiScores,
    geminiSkipped,
    imentivVisualScores,
    imentivVisualSkipped,
    fallbackStarted,
    sourceStatuses,
    geminiElapsedMs,
    imentivScores,
    imentivElapsedMs,
    imentivSkipped,
    imentivSkipReason,
    textScores,
    textElapsedMs,
    textSkipped,
    textSkipReason,
    aggregatedScores,
    signalWeights,
}) {
    // scores describe the latest Short; creatorEmotionalProfile is the weighted
    // cross-content aggregate. both are projected onto the same eight emotion axes.
    const scores = (analysis?.contentScores ?? {});
    const profile = (analysis?.creatorEmotionalProfile ?? {});
    const completeContent = EMOTION_KEYS.every(key => typeof scores[key] === "number" && Number.isFinite(scores[key]));
    const completeProfile = EMOTION_KEYS.every(key => typeof profile[key] === "number" && Number.isFinite(profile[key]));

    return (
        <section className="analysis-results">
            <article className={`candidate-card${candidate.thumbnailUrl ? "" : " candidate-card-text-only"}`}>
                {candidate.thumbnailUrl && (
                    <img src={candidate.thumbnailUrl} alt="" className="candidate-thumbnail" />
                )}
                <div>
                    <p className="form-label">{status === "COMPLETE" ? `LATEST OF ${batchSize} SHORT${batchSize === 1 ? "" : "S"}`
                        : `SHORT ${analysisIndex} OF ${batchSize}`}</p>
                    <h2>{candidate.title}</h2>
                    {/* was a bare <a> with no class - the global `a { text-decoration: none;
                        color: inherit }` rule made it completely invisible as a link */}
                    <a href={candidate.watchUrl} target="_blank" rel="noreferrer" className="link-external">
                        Watch on YouTube ↗
                    </a>
                    {status === "ANALYSING" && <p>{reconnecting ? "Connection interrupted. Checking the saved analysis; you can keep this page open."
                        : fallbackStarted ? "Analysing facial expressions, voice and spoken text."
                        : geminiScores ? "Analysing vocal expression and text." : "Gemini is analysing the video."}</p>}
                </div>
            </article>

            {multimodalStage !== "idle" && (
                <MultimodalAnalysisPanel
                    stage={multimodalStage}
                    geminiScores={geminiScores}
                    geminiSkipped={geminiSkipped}
                    imentivVisualScores={imentivVisualScores}
                    imentivVisualSkipped={imentivVisualSkipped}
                    fallbackStarted={fallbackStarted}
                    sourceStatuses={sourceStatuses}
                    geminiElapsedMs={geminiElapsedMs}
                    imentivScores={imentivScores}
                    imentivElapsedMs={imentivElapsedMs}
                    imentivSkipped={imentivSkipped}
                    imentivSkipReason={imentivSkipReason}
                    textScores={textScores}
                    textElapsedMs={textElapsedMs}
                    textSkipped={textSkipped}
                    textSkipReason={textSkipReason}
                    aggregatedScores={aggregatedScores}
                    signalWeights={signalWeights}
                />
            )}

            {analysis && status === "COMPLETE" && (
                <>
                    {batchSize > 1 && (
                        <article className="analysis-notice">
                            <p>
                                Analysed {batchSize} Shorts from oldest to newest. Newer content receives
                                greater influence in the creator profile.
                            </p>
                        </article>
                    )}
                    <article className="analysis-panel">
                        <div className="analysis-heading-row">
                            <div>
                                <p className="form-label">MULTIMODAL EMOTION ANALYSIS</p>
                                <h2>Latest content analysis</h2>
                            </div>
                            {/* confidence badge benched - a model grading its own homework isn't something to put in front of a brand */}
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
                        <p className="form-label">{completeContent ? "UPDATED CREATOR PROFILE" : "SAVED CREATOR PROFILE"}</p>
                        <h2>{analysis.analysedContentCount} analysed content item{analysis.analysedContentCount === 1 ? "" : "s"}</h2>
                        <EmotionGrid values={profile} />
                        <p className="analysis-footnote">
                            {completeContent ? "Campaign matching will use this profile the next time Match is run."
                                : completeProfile ? "This video's readings are incomplete. Matching continues to use the last complete creator profile."
                                    : "This video's readings are incomplete. A complete eight-emotion profile is needed before matching."}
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
            {/* Keep missing measurements visible without turning them into measured zeroes. */}
            {EMOTION_KEYS.map((emotion) => {
                const value = typeof values[emotion] === "number" && Number.isFinite(values[emotion]) ? values[emotion] : null;
                return (
                    <div
                        className="emotion-score"
                        key={emotion}
                        style={{ "--slider-colour": `var(--${emotion}, var(--secondary))` }}
                    >
                        <span>{emotion}</span>
                        <strong>{value == null ? "Not measured" : `${Math.round(value * 100)}%`}</strong>
                        <div className="progress-track">
                            <div className="progress-fill" style={{ width: `${value == null ? 0 : value * 100}%` }} />
                        </div>
                    </div>
                );
            })}
        </div>
    );
}
