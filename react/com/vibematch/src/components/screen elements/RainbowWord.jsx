// the house rainbow - same five emotion colours the scores are drawn in.
// deliberately no pale yellow (#fde047): it vanishes against the light --bg
const RAINBOW = ["#f97316", "#4ade80", "#a855f7", "#38bdf8", "#ec4899"];

// one word, one colour per letter... but ONLY when you pass `rainbow`.
// the UI review said the letter-by-letter thing is lovely in big bold titles and
// unreadable in small text (looking at you, light green "i" on a green card), so
// small text gets one solid, readable, themed colour instead (.vibe-word in index.css).
// wraps in an aria-label because without it a screen reader spells the rainbow
// out l-i-k-e-t-h-i-s. adds no spacing of its own - the sentence keeps its spaces
export default function RainbowWord({ word, rainbow = false }) {
    if (!rainbow) {
        return <span className="vibe-word">{word}</span>;
    }
    return (
        <span aria-label={word}>
            {word.split("").map((letter, i) => (
                <span key={i} aria-hidden="true" style={{ color: RAINBOW[i % RAINBOW.length] }}>
                    {letter}
                </span>
            ))}
        </span>
    );
}
