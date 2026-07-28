import { useEffect } from "react";

// the two profiles compared by RMSD get one colour each, kept consistent everywhere
// they appear (bars, legend dots, formula letters). t is warm because it's brand-crafted,
// c is cool because it's measured from content by AI.
const T_COLOUR = "#c2410c";
const C_COLOUR = "#0f766e";

// illustrative bar heights only. these are not real emotion weights, they're a visual
// anchor showing "same 8 axes, different values". kept static on purpose.
const T_HEIGHTS = [70, 55, 40, 25, 15, 30, 45, 60];
const C_HEIGHTS = [60, 35, 65, 20, 25, 40, 30, 55];

export default function HowScoreIsCalculatedModal({ open, onClose }) {
  useEffect(() => {
    if (!open) return;
    const handleKey = (e) => {
      if (e.key === "Escape") onClose();
    };
    window.addEventListener("keydown", handleKey);
    return () => window.removeEventListener("keydown", handleKey);
  }, [open, onClose]);

  if (!open) return null;

  return (
    <div
      role="dialog"
      aria-modal="true"
      aria-labelledby="score-modal-title"
      onClick={onClose}
      style={{
        position: "fixed",
        inset: 0,
        background: "rgba(0,0,0,0.5)",
        display: "flex",
        alignItems: "center",
        justifyContent: "center",
        padding: "20px",
        zIndex: 1000,
      }}
    >
      <div
        onClick={(e) => e.stopPropagation()}
        style={{
          background: "var(--surface-container-low)",
          borderRadius: "12px",
          width: "100%",
          maxWidth: "620px",
          border: "0.5px solid var(--border)",
        }}
      >
        {/* header */}
        <div style={{ display: "flex", justifyContent: "space-between", alignItems: "flex-start", padding: "20px 22px 18px", borderBottom: "0.5px solid var(--border)" }}>
          <div>
            <h3
              id="score-modal-title"
              style={{ fontFamily: "var(--custom-heading)", fontSize: "18px", fontWeight: 500, margin: "0 0 4px", color: "var(--text-h)" }}
            >
              How the vibe match score is calculated
            </h3>
            <p style={{ fontFamily: "var(--custom-badge)", fontSize: "13px", color: "var(--text)", margin: 0 }}>
              A quick tour of the pipeline behind every score.
            </p>
          </div>
          <button
            onClick={onClose}
            aria-label="Close"
            style={{ background: "transparent", border: "none", padding: "4px", cursor: "pointer", color: "var(--text)", fontSize: "20px", lineHeight: 1 }}
          >
            ×
          </button>
        </div>

        {/* body */}
        <div style={{ padding: "18px 22px 20px" }}>

          {/* step 1: filtering */}
          <div style={{ marginBottom: "14px" }}>
            <div style={{ display: "flex", alignItems: "center", gap: "8px", marginBottom: "8px" }}>
              <span style={{ background: "var(--surface-container-low)", color: "var(--text)", fontFamily: "var(--custom-badge)", fontSize: "11px", fontWeight: 500, padding: "2px 8px", borderRadius: "4px", border: "0.5px solid var(--border)" }}>
                Step 1
              </span>
              <span style={{ fontFamily: "var(--custom-heading)", fontSize: "14px", fontWeight: 500, color: "var(--text-h)" }}>
                Who gets considered
              </span>
            </div>
            <p style={{ fontFamily: "var(--custom-badge)", fontSize: "13px", color: "var(--text)", lineHeight: 1.55, margin: "0 0 10px" }}>
              Before scoring runs, creators are narrowed to a candidate pool. Filtering is about relevance, not vibe.
            </p>
            <div style={{ display: "flex", gap: "6px", flexWrap: "wrap" }}>
              <span style={{ fontFamily: "var(--custom-badge)", fontSize: "12px", color: "var(--text)", background: "var(--surface-container-low)", padding: "4px 10px", borderRadius: "4px", border: "0.5px solid var(--border)" }}>
                ✓ On at least one required platform
              </span>
              <span style={{ fontFamily: "var(--custom-badge)", fontSize: "12px", color: "var(--text)", background: "var(--surface-container-low)", padding: "4px 10px", borderRadius: "4px", border: "0.5px solid var(--border)" }}>
                Follower range (optional)
              </span>
              <span style={{ fontFamily: "var(--custom-badge)", fontSize: "12px", color: "var(--text)", background: "var(--surface-container-low)", padding: "4px 10px", borderRadius: "4px", border: "0.5px solid var(--border)" }}>
                Content category (optional)
              </span>
            </div>
          </div>

          <div style={{ borderTop: "0.5px solid var(--border)", margin: "16px 0" }} />

          {/* step 2: scoring */}
          <div>
            <div style={{ display: "flex", alignItems: "center", gap: "8px", marginBottom: "12px" }}>
              <span style={{ background: "var(--surface-container-low)", color: "var(--text)", fontFamily: "var(--custom-badge)", fontSize: "11px", fontWeight: 500, padding: "2px 8px", borderRadius: "4px", border: "0.5px solid var(--border)" }}>
                Step 2
              </span>
              <span style={{ fontFamily: "var(--custom-heading)", fontSize: "14px", fontWeight: 500, color: "var(--text-h)" }}>
                Root mean squared deviation across 8 Plutchik emotions
              </span>
            </div>

            <div style={{ display: "grid", gridTemplateColumns: "1fr 1fr 1fr", gap: "10px" }}>
              {/* campaign target column (t) */}
              <div style={{ background: "var(--surface-container-low)", borderRadius: "8px", padding: "12px", border: "0.5px solid var(--border)" }}>
                <div style={{ display: "flex", alignItems: "center", gap: "6px", marginBottom: "8px" }}>
                  <span style={{ display: "inline-block", width: "8px", height: "8px", borderRadius: "50%", background: T_COLOUR }} />
                  <span style={{ fontFamily: "var(--custom-heading)", fontSize: "12px", fontWeight: 500, color: "var(--text-h)" }}>
                    Campaign target (<span style={{ color: T_COLOUR }}>t</span>)
                  </span>
                </div>
                <div style={{ display: "flex", alignItems: "flex-end", gap: "3px", height: "32px", marginBottom: "10px" }}>
                  {T_HEIGHTS.map((h, i) => (
                    <div key={i} style={{ width: "8px", height: `${h}%`, background: T_COLOUR, borderRadius: "2px 2px 0 0" }} />
                  ))}
                </div>
                <p style={{ fontFamily: "var(--custom-badge)", fontSize: "11.5px", color: "var(--text)", lineHeight: 1.5, margin: 0 }}>
                  The brand manager dials in 12 emotion sliders. These map onto Plutchik's 8 emotions via a theory-based mapping.
                </p>
              </div>

              {/* RMSD column */}
              <div style={{ background: "var(--surface-container-low)", borderRadius: "8px", padding: "12px", textAlign: "center", border: "0.5px solid var(--border)" }}>
                <div style={{ fontFamily: "var(--custom-heading)", fontSize: "12px", fontWeight: 500, color: "var(--text-h)", marginBottom: "8px" }}>
                  RMSD
                </div>
                <div style={{ background: "var(--surface)", padding: "10px 6px", borderRadius: "6px", marginBottom: "8px", border: "0.5px solid var(--border)" }}>
                  <div style={{ fontFamily: "monospace", fontSize: "12px", color: "var(--text-h)", marginBottom: "4px" }}>
                    score = 1 − RMSD
                  </div>
                  <div style={{ fontFamily: "monospace", fontSize: "10.5px", color: "var(--text)" }}>
                    RMSD = √(Σ(<span style={{ color: T_COLOUR, fontWeight: 500 }}>t</span> − <span style={{ color: C_COLOUR, fontWeight: 500 }}>c</span>)² / 8)
                  </div>
                </div>
                <p style={{ fontFamily: "var(--custom-badge)", fontSize: "11px", color: "var(--text)", lineHeight: 1.5, margin: "0 0 4px" }}>
                  <span style={{ color: T_COLOUR, fontWeight: 500 }}>t</span> = campaign target,{" "}
                  <span style={{ color: C_COLOUR, fontWeight: 500 }}>c</span> = creator measured
                </p>
                <p style={{ fontFamily: "var(--custom-badge)", fontSize: "11.5px", color: "var(--text)", lineHeight: 1.5, margin: 0 }}>
                  Per-emotion mismatch, averaged and inverted. Higher means a closer match.
                </p>
              </div>

              {/* creator measured column (c) */}
              <div style={{ background: "var(--surface-container-low)", borderRadius: "8px", padding: "12px", border: "0.5px solid var(--border)" }}>
                <div style={{ display: "flex", alignItems: "center", gap: "6px", marginBottom: "8px" }}>
                  <span style={{ display: "inline-block", width: "8px", height: "8px", borderRadius: "50%", background: C_COLOUR }} />
                  <span style={{ fontFamily: "var(--custom-heading)", fontSize: "12px", fontWeight: 500, color: "var(--text-h)" }}>
                    Creator's measured vibe (<span style={{ color: C_COLOUR }}>c</span>)
                  </span>
                </div>
                <div style={{ display: "flex", alignItems: "flex-end", gap: "3px", height: "32px", marginBottom: "10px" }}>
                  {C_HEIGHTS.map((h, i) => (
                    <div key={i} style={{ width: "8px", height: `${h}%`, background: C_COLOUR, borderRadius: "2px 2px 0 0" }} />
                  ))}
                </div>
                <p style={{ fontFamily: "var(--custom-badge)", fontSize: "11.5px", color: "var(--text)", lineHeight: 1.5, margin: 0 }}>
                  Extracted from the creator's content by multimodal affective computing models (Imentiv AI for video, Gemini for images). Aggregated across content with recency weighting.
                </p>
              </div>
            </div>
          </div>

          {/* threshold callout */}
          <div style={{ marginTop: "16px", padding: "10px 14px", background: "var(--surface)", borderRadius: "8px", border: "0.5px solid var(--border)" }}>
            <p style={{ fontFamily: "var(--custom-badge)", fontSize: "13px", color: "var(--text-h)", margin: 0, lineHeight: 1.5 }}>
              A creator qualifies for the shortlist when their score reaches the campaign's threshold (default 0.70).
            </p>
          </div>

          {/* authenticity gap footer */}
          <p style={{ fontFamily: "var(--custom-badge)", fontSize: "11.5px", color: "var(--text)", fontStyle: "italic", textAlign: "center", margin: "12px 0 0", lineHeight: 1.5 }}>
            This is how vibe matching closes the authenticity gap between quantitative metrics and qualitative emotional resonance.
          </p>
        </div>
      </div>
    </div>
  );
}
