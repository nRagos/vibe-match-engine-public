import PlutchikWheel from "./PlutchikWheel";

export default function EmotionStrengthChart({ emotions }) {
    return <div>
        <PlutchikWheel values={emotions} size={320} readOnly />
        <p className="vibe-timeline-caption">Each petal shows an independent strength from 0 to 100%.</p>
    </div>;
}
