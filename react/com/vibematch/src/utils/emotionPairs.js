// the 12 axes in wheel order - index i sits opposite index i+6
export const WHEEL_ORDER = [
    "joy",
    "playfulness",
    "excitement",
    "anger",
    "edginess",
    "intensity",
    "sadness",
    "seriousness",
    "serenity",
    "warmth",
    "inspiration",
    "empowerment",
];

// all six sit opposite, but only the genuinely contradictory ones get sum<=100.
// red bull is intense AND empowering, so clamping that pair would be a lie
export const OPPOSING_PAIRS = [
    { a: "joy",         b: "sadness",     clamp: true  },
    { a: "excitement",  b: "serenity",    clamp: true  },
    { a: "playfulness", b: "seriousness", clamp: true  },
    { a: "anger",       b: "warmth",      clamp: true  },
    { a: "edginess",    b: "inspiration", clamp: false },
    { a: "intensity",   b: "empowerment", clamp: false },
];

// emotion key -> its partner + clamp flag, so callers don't hunt through OPPOSING_PAIRS
function findPair(key) {
    for (const pair of OPPOSING_PAIRS) {
        if (pair.a === key) return { partner: pair.b, clamp: pair.clamp };
        if (pair.b === key) return { partner: pair.a, clamp: pair.clamp };
    }
    return null;
}

// setting one emotion can shove its opposite down. nothing outside that pair moves
export function applyOpposingClamp(values, key, nextValue) {
    const clamped = Math.max(0, Math.min(100, nextValue));
    const pair = findPair(key);

    // no pair, or this pair isn't a clamped one - just set it
    if (!pair || !pair.clamp) {
        return { ...values, [key]: clamped };
    }

    const currentPartnerValue = values[pair.partner] ?? 0;
    const result = { ...values, [key]: clamped };

    // only push the partner down, never up - the dragged one always wins
    if (clamped + currentPartnerValue > 100) {
        result[pair.partner] = Math.max(0, 100 - clamped);
    }

    return result;
}

// an ai suggestion can come back joyful AND sad, so the bigger side wins and the other
// goes to 0. blunter than the drag clamp on purpose - fires every time, not just past 100
export function normaliseSuggestedWeights(values) {
    const result = { ...values };

    for (const pair of OPPOSING_PAIRS) {
        if (!pair.clamp) continue; // edginess/inspiration + intensity/empowerment pass through

        const aValue = result[pair.a] ?? 0;
        const bValue = result[pair.b] ?? 0;

        // ties go to a, so the same suggestion always produces the same wheel
        if (aValue >= bValue) {
            result[pair.b] = 0;
        } else {
            result[pair.a] = 0;
        }
    }

    return result;
}
