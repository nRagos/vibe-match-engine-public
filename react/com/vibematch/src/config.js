// Single source of truth for the backend API base URL.
//
// Set VITE_API_BASE in .env for local development, and in your hosting
// platform's environment variables for deployed builds (.env is gitignored,
// so the host will NOT pick it up automatically).
export const API_BASE = import.meta.env.VITE_API_BASE;

if (!API_BASE) {
    console.error(
        "VITE_API_BASE is not set — every API call will fail. " +
        "Copy .env.example to .env, or set it in your host's environment settings."
    );
}