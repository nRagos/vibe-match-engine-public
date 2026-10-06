// the house rainbow - same five emotion colours the scores are drawn in.
// deliberately no pale yellow (#fde047): it vanishes against the light --bg
const RAINBOW = ["#f97316", "#4ade80", "#a855f7", "#38bdf8", "#ec4899"];

// one word, one colour per letter. wraps in an aria-label because without it a
// screen reader spells the thing out l-i-k-e-t-h-i-s. adds no spacing of its own -
// whatever sits either side of it in the sentence keeps its own spaces
export default function RainbowWord({ word }) {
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
