import { useState, useEffect } from "react";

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

// applyTheme only flips an attribute, which CSS notices instantly and React
// completely does not. anything mixing colours in JS needs its own nudge
const THEME_EVENT = "vibematch-themechange";

export function applyTheme(id) {
    const theme = id || DEFAULT_THEME;
    document.documentElement.dataset.theme = theme;
    try {
        localStorage.setItem(STORAGE_KEY, theme);
    } catch {
        // couldn't remember it - the theme still applies for this visit, just not the next one
    }
    window.dispatchEvent(new CustomEvent(THEME_EVENT, { detail: theme }));
    return theme;
}

// for components that can't just use a var() and need the actual current theme id
export function useTheme() {
    const [theme, setTheme] = useState(getTheme);
    useEffect(() => {
        const onChange = (e) => setTheme(e.detail);
        window.addEventListener(THEME_EVENT, onChange);
        return () => window.removeEventListener(THEME_EVENT, onChange);
    }, []);
    return theme;
}
