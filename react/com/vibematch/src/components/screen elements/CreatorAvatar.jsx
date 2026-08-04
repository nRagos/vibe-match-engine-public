import { useState } from "react";

// one colour per creator, same name always lands on the same one
const FALLBACK_COLOURS = ["#a855f7", "#2dd4bf", "#f5b301", "#1e3a8a", "#065f46", "#ef4444", "#ec4899"];

function colourFor(name) {
    let hash = 0;
    for (let i = 0; i < name.length; i++) hash = (hash * 31 + name.charCodeAt(i)) | 0;
    return FALLBACK_COLOURS[Math.abs(hash) % FALLBACK_COLOURS.length];
}

function initialsFor(name) {
    return name.trim().split(/\s+/).slice(0, 2).map(w => w[0]).join("").toUpperCase();
}

// real photo if we have one, initials circle if we don't. our seeded creators are
// made up so most of them land on initials - way better than a broken image icon
export default function CreatorAvatar({ name = "?", src, size = 48 }) {
    const [failed, setFailed] = useState(false);
    const showPhoto = Boolean(src) && !failed;

    const shared = {
        width: size,
        height: size,
        borderRadius: "50%",
        flexShrink: 0,
        border: "1px solid var(--border)",
    };

    if (showPhoto) {
        return (
            <img
                src={src}
                alt={name}
                loading="lazy"
                referrerPolicy="no-referrer"
                // dead url? fall back to initials instead of a broken icon
                onError={() => setFailed(true)}
                style={{ ...shared, objectFit: "cover" }}
            />
        );
    }

    return (
        <div
            aria-label={name}
            style={{
                ...shared,
                backgroundColor: colourFor(name),
                color: "#ffffff",
                display: "flex",
                alignItems: "center",
                justifyContent: "center",
                fontFamily: "var(--custom-heading)",
                fontWeight: 700,
                fontSize: size * 0.36,
            }}
        >
            {initialsFor(name)}
        </div>
    );
}
