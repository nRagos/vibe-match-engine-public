import * as RadixSlider from "@radix-ui/react-slider";

// value is an array — one number [50] for single handle, two [min, max] for dual handle
// onValueChange fires when a handle moves, returns the updated array
export default function Slider({ value, onValueChange, min, max, step, label }) {
    const isDual = value.length === 2;

    return (
        <div className="slider-wrapper">
            {label && <label className="form-label">{label}</label>}

            <RadixSlider.Root
                className="slider-root"
                min={min}
                max={max}
                step={step || 1}
                value={value}
                onValueChange={onValueChange}
            >
                <RadixSlider.Track className="slider-track">
                    <RadixSlider.Range className="slider-range" />
                </RadixSlider.Track>

                {/* renders one thumb for single, two thumbs for dual */}
                <RadixSlider.Thumb className="slider-thumb" aria-label={isDual ? "Minimum" : "Value"} />
                {isDual && <RadixSlider.Thumb className="slider-thumb" aria-label="Maximum" />}
            </RadixSlider.Root>

            {/* show values below — single shows one centred, dual shows min and max on each side.
                dual mode gets lil MIN/MAX tags so you know which number is which */}
            <div className="slider-values">
                <span>{isDual && <span className="slider-values-tag">MIN </span>}{value[0].toLocaleString()}</span>
                {isDual && <span><span className="slider-values-tag">MAX </span>{value[1].toLocaleString()}</span>}
            </div>
        </div>
    );
}
