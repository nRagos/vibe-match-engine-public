/**
 * Orders older-candidate analysis before streaming the latest video.
 * Deduplication keeps the latest candidate out of the batch, and cancellation is
 * checked between stages before starting any further provider work.
 *
 * @author Gabriel Chetty
 */
export async function analyseCandidateSequence(candidates, analyseBatch, streamLatest, signal) {
    signal?.throwIfAborted();
    if (!candidates.length) throw new Error("No videos to analyse.");
    const latest = candidates[candidates.length - 1];
    const older = [...new Set(candidates.slice(0, -1).map(video => video.id))].filter(id => id !== latest.id);
    if (older.length) await analyseBatch(older);
    signal?.throwIfAborted();
    return streamLatest(latest.id);
}
