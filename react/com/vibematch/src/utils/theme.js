// stamps data-theme onto <html> so index.css can do [data-theme="cyber"] { --bg: ... } one day

const STORAGE_KEY = "vibematch-theme";
const DEFAULT_THEME = "classic";

// localStorage throws in private browsing - a lost theme is annoying, a dead app is worse
export function getTheme() {
    try {
        return localStorage.getItem(STORAGE_KEY) ?? DEFAULT_THEME;
    } catch {
        return DEFAULT_THEME;
    }
}

export function applyTheme(id) {
    const theme = id || DEFAULT_THEME;
    document.documentElement.dataset.theme = theme;
    try {
        localStorage.setItem(STORAGE_KEY, theme);
    } catch {
        // couldn't remember it - still applies this visit, just not the next one
    }
    return theme;
}
