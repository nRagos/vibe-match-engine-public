// pills that sit on a fixed data colour (emotion pills, platform pills).
// the UI review said our full-strength pills were loud AND hard to read (black on
// orange, white-ish on light green). so instead of a solid blob with a guessed text
// colour, a pill now gets a soft tint of its colour with text in a deep shade of the
// SAME colour. still obviously "the orange one", way calmer, way more readable.
// color-mix leans toward the theme's own tokens, so dark mode gets light text for free.

export function softPillStyle(hex) {
    return {
        backgroundColor: `color-mix(in srgb, ${hex} 22%, var(--container-bg))`,
        borderColor: `color-mix(in srgb, ${hex} 45%, var(--container-bg))`,
        color: `color-mix(in srgb, ${hex} 45%, var(--text-h))`,
        fontWeight: 600,
    };
}
