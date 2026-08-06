// four steps, two pages - the wizard owns 1 and 2, the shortlist owns 3 and 4.
// verb phrases on purpose, "Setup" told the user nothing
const STEPS = [
    { n: 1, label: "Campaign details" },
    { n: 2, label: "Dial in the vibe" },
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
