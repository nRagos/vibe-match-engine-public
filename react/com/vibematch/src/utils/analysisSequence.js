/**
 * Streams each candidate in publication order, avoiding a silent, long-running
 * batch request. Cancellation is checked before starting further provider work.
 *
 * @author Gabriel Chetty
 */
export async function analyseCandidateSequence(candidates, streamCandidate, signal) {
    signal?.throwIfAborted();
    if (!candidates.length) throw new Error("No videos to analyse.");
    const unique = candidates.filter((candidate, index) =>
        candidates.findLastIndex(video => video.id === candidate.id) === index);
    let result;
    for (const [index, candidate] of unique.entries()) {
        signal?.throwIfAborted();
        result = await streamCandidate(candidate.id, index, unique.length);
        signal?.throwIfAborted();
    }
    return result;
}
