import RainbowWord from "./RainbowWord";

// four steps, two pages - wizard owns 1 and 2, shortlist owns 3 and 4. verbs on purpose
const STEPS = [
    { n: 1, label: "Campaign details" },
    { n: 2, label: <>Dial in the <RainbowWord word="vibe" /></> },
    { n: 3, label: "Filter creators" },
    { n: 4, label: "Match & shortlist" },
];

export default function Stepper({ current }) {
    return (
        <nav className="stepper" aria-label="Campaign progress">
            {STEPS.map(step => {
                const active = step.n === current;
                const done = step.n < current;
                return (
                    <div
                        key={step.n}
                        className={active ? "stepper-step stepper-step--active" : "stepper-step"}
                        aria-current={active ? "step" : undefined}
                    >
                        <div className={active ? "stepper-circle stepper-circle--active" : (done ? "stepper-circle stepper-circle--done" : "stepper-circle")}>
                            {step.n}
                        </div>
                        <span className="stepper-label">{step.label}</span>
                    </div>
                );
            })}
        </nav>
    );
}
