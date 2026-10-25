// five colours, one per letter, read from CSS so the theme picks the shade - see
// --rainbow-1..5 in index.css. light themes (classic/vibey) get a darkened set that
// actually passes contrast on a white page; dark themes (dark/cyber) keep the
// original bright candy-coloured set, since it already reads fine on a dark bg.
// deliberately no pale yellow in either set: it vanishes against a light --bg
const PAGE_VARS = ["--rainbow-1", "--rainbow-2", "--rainbow-3", "--rainbow-4", "--rainbow-5"];

// the "Analyse a creator" home card is a fixed pastel green in every theme (card
// colours don't follow the theme, on purpose), so neither rainbow set above reads on
// it - including the light-theme one, which was only ever tuned against a white page.
// --rainbow-card-1..5 is the lightest shade of each hue that still clears 4.5:1
// against that exact green (#b8dfa8), found by a binary search down from full
// brightness - so it's as close to the bright candy colours as contrast allows.
// same five hexes in every theme, since the card itself never changes colour
const CARD_VARS = ["--rainbow-card-1", "--rainbow-card-2", "--rainbow-card-3", "--rainbow-card-4", "--rainbow-card-5"];

// one word, one colour per letter, everywhere - except inside a button (see
// .btn-primary .rainbow-word in index.css), where it just matches the button's own
// text colour. a button's fill is its own fixed colour regardless of theme (black,
// near-white, neon yellow, purple), so no single rainbow set reads on all of them -
// easier to let it inherit than chase a sixth palette for buttons alone.
// wraps in an aria-label because without it a screen reader spells the thing out
// l-i-k-e-t-h-i-s. adds no spacing of its own - the sentence keeps its own spaces
export default function RainbowWord({ word, tone = "page" }) {
    const vars = tone === "card" ? CARD_VARS : PAGE_VARS;
    return (
        <span className="rainbow-word" aria-label={word}>
            {word.split("").map((letter, i) => (
                <span key={i} aria-hidden="true" style={{ color: `var(${vars[i % vars.length]})` }}>
                    {letter}
                </span>
            ))}
        </span>
    );
}
