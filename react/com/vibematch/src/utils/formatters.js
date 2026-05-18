export function clampPercent(value) {
    const numericValue = Number(value);
    if (!Number.isFinite(numericValue)) return 0;
    return Math.min(100, Math.max(0, numericValue));
}

export function formatPercent(value, decimals = 2) {
    return `${clampPercent(value).toFixed(decimals)}%`;
}

export function formatScore(value, decimals = 2) {
    return formatPercent(value, decimals);
}
