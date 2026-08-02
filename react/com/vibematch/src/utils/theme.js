// where the chosen theme lives. writes a data-theme attribute onto <html> so a future
// index.css can do [data-theme="cyber"] { --bg: ... } and everything just changes.
// nothing reads it yet, that's fine - the wiring's here for when someone does

const STORAGE_KEY = "vibematch-theme";
const DEFAULT_THEME = "classic";

// localStorage can throw in private-browsing mode, so everything's wrapped. a theme
// that fails to save is annoying, a theme that takes the whole app down is worse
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
        // couldn't remember it - the theme still applies for this visit, just not the next one
    }
    return theme;
}
