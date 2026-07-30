import { useEffect } from "react";

// the two profiles compared by RMSD get one colour each, kept consistent everywhere
// they appear (bars, legend dots, formula letters). t is warm because it's brand-crafted,
// c is cool because it's measured from content by AI. these two colours are NOT used
// outside Step 2, they belong exclusively to the t/c comparison.
const T_COLOUR = "#c2410c";
const C_COLOUR = "#0f766e";

// the single accent used in Step 1 and the closing line for the two emotional-core
// concepts ("vibe" and "authenticity gap"). everything else earns attention through
// font-weight alone, not colour.
const VIBE_ACCENT = "#be185d";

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
          borderRadius: "14px",
          width: "100%",
          maxWidth: "744px",
          border: "0.5px solid var(--border)",
        }}
      >
        {/* header */}
        <div
          style={{
            display: "flex",
            justifyContent: "space-between",
            alignItems: "flex-start",
            padding: "22px 26px 20px",
            borderBottom: "0.5px solid var(--border)",
          }}
        >
          <div>
            <h3
              id="score-modal-title"
              style={{
                fontFamily: "var(--custom-heading)",
                fontSize: "20px",
                fontWeight: 500,
                margin: "0 0 4px",
                color: "var(--text-h)",
                letterSpacing: "-0.01em",
              }}
            >
              How the vibe match score is calculated
            </h3>
            <p
              style={{
                fontFamily: "var(--custom-badge)",
                fontSize: "14px",
                color: "var(--text)",
                margin: 0,
                lineHeight: 1.5,
              }}
            >
              A quick tour of the pipeline behind every score.
            </p>
          </div>
          <button
            onClick={onClose}
            aria-label="Close"
            style={{
              background: "transparent",
              border: "none",
              padding: "4px",
              cursor: "pointer",
              color: "var(--text)",
              fontSize: "22px",
              lineHeight: 1,
            }}
          >
            ×
          </button>
        </div>

        {/* body */}
        <div style={{ padding: "20px 26px 22px" }}>
          {/* step 1: filtering */}
          <div style={{ marginBottom: "18px" }}>
            <div
              style={{
                display: "flex",
                alignItems: "center",
                gap: "10px",
                marginBottom: "10px",
              }}
            >
              <span
                style={{
                  background: "var(--surface-container-low)",
                  color: "var(--text)",
                  fontFamily: "var(--custom-badge)",
                  fontSize: "12px",
                  fontWeight: 500,
                  padding: "3px 10px",
                  borderRadius: "4px",
                  border: "0.5px solid var(--border)",
                }}
              >
                Step 1
              </span>
              <span
                style={{
                  fontFamily: "var(--custom-heading)",
                  fontSize: "16px",
                  fontWeight: 500,
                  color: "var(--text-h)",
                }}
              >
                Who gets considered
              </span>
            </div>
            <p
              style={{
                fontFamily: "var(--custom-badge)",
                fontSize: "14px",
                color: "var(--text)",
                lineHeight: 1.6,
                margin: "0 0 12px",
              }}
            >
              Before scoring runs, creators are narrowed to a candidate pool.{" "}
              <span style={{ color: "var(--text-h)", fontWeight: 500 }}>
                Filtering
              </span>{" "}
              is about{" "}
              <span style={{ color: "var(--text-h)", fontWeight: 500 }}>
                relevance
              </span>
              , not{" "}
              <span style={{ color: VIBE_ACCENT, fontWeight: 500 }}>vibe</span>.
            </p>
            <div style={{ display: "flex", gap: "8px", flexWrap: "wrap" }}>
              <span
                style={{
                  fontFamily: "var(--custom-badge)",
                  fontSize: "13px",
                  color: "var(--text-h)",
                  background: "var(--surface-container-low)",
                  padding: "5px 12px",
                  borderRadius: "6px",
                  border: "0.5px solid var(--border)",
                }}
              >
                ✓ On at least one required platform
              </span>
              <span
                style={{
                  fontFamily: "var(--custom-badge)",
                  fontSize: "13px",
                  color: "var(--text-h)",
                  background: "var(--surface-container-low)",
                  padding: "5px 12px",
                  borderRadius: "6px",
                  border: "0.5px solid var(--border)",
                }}
              >
                Follower range (optional)
              </span>
              <span
                style={{
                  fontFamily: "var(--custom-badge)",
                  fontSize: "13px",
                  color: "var(--text-h)",
                  background: "var(--surface-container-low)",
                  padding: "5px 12px",
                  borderRadius: "6px",
                  border: "0.5px solid var(--border)",
                }}
              >
                Content category (optional)
              </span>
            </div>
          </div>

          <div
            style={{
              borderTop: "0.5px solid var(--border)",
              margin: "18px 0",
            }}
          />

          {/* step 2: scoring */}
          <div>
            <div
              style={{
                display: "flex",
                alignItems: "center",
                gap: "10px",
                marginBottom: "14px",
              }}
            >
              <span
                style={{
                  background: "var(--surface-container-low)",
                  color: "var(--text)",
                  fontFamily: "var(--custom-badge)",
                  fontSize: "12px",
                  fontWeight: 500,
                  padding: "3px 10px",
                  borderRadius: "4px",
                  border: "0.5px solid var(--border)",
                }}
              >
                Step 2
              </span>
              <span
                style={{
                  fontFamily: "var(--custom-heading)",
                  fontSize: "16px",
                  fontWeight: 500,
                  color: "var(--text-h)",
                }}
              >
                Root Mean Squared Deviation across 8 Plutchik emotions
              </span>
            </div>

            <div
              style={{
                display: "grid",
                gridTemplateColumns: "1fr 1fr 1fr",
                gap: "12px",
              }}
            >
              {/* campaign target column (t) */}
              <div
                style={{
                  background: "var(--surface-container-low)",
                  borderRadius: "8px",
                  padding: "14px",
                  border: "0.5px solid var(--border)",
                }}
              >
                <div
                  style={{
                    display: "flex",
                    alignItems: "center",
                    gap: "6px",
                    marginBottom: "10px",
                  }}
                >
                  <span
                    style={{
                      display: "inline-block",
                      width: "8px",
                      height: "8px",
                      borderRadius: "50%",
                      background: T_COLOUR,
                    }}
                  />
                  <span
                    style={{
                      fontFamily: "var(--custom-heading)",
                      fontSize: "13px",
                      fontWeight: 500,
                      color: "var(--text-h)",
                    }}
                  >
                    Campaign target (
                    <span style={{ color: T_COLOUR }}>t</span>)
                  </span>
                </div>
                <div
                  style={{
                    display: "flex",
                    alignItems: "flex-end",
                    gap: "4px",
                    height: "40px",
                    marginBottom: "12px",
                  }}
                >
                  {T_HEIGHTS.map((h, i) => (
                    <div
                      key={i}
                      style={{
                        width: "10px",
                        height: `${h}%`,
                        background: T_COLOUR,
                        borderRadius: "2px 2px 0 0",
                      }}
                    />
                  ))}
                </div>
                <p
                  style={{
                    fontFamily: "var(--custom-badge)",
                    fontSize: "12.5px",
                    color: "var(--text)",
                    lineHeight: 1.55,
                    margin: 0,
                  }}
                >
                  The brand manager dials in 12 emotion sliders. These map onto
                  Plutchik's 8 emotions via a theory-based mapping.
                </p>
              </div>

              {/* RMSD column */}
              <div
                style={{
                  background: "var(--surface-container-low)",
                  borderRadius: "8px",
                  padding: "14px",
                  textAlign: "center",
                  border: "0.5px solid var(--border)",
                }}
              >
                <div
                  style={{
                    fontFamily: "var(--custom-heading)",
                    fontSize: "13px",
                    fontWeight: 500,
                    color: "var(--text-h)",
                    marginBottom: "10px",
                  }}
                >
                  RMSD
                </div>
                <div
                  style={{
                    background: "var(--surface)",
                    padding: "12px 8px",
                    borderRadius: "6px",
                    marginBottom: "10px",
                    border: "0.5px solid var(--border)",
                  }}
                >
                  <div
                    style={{
                      fontFamily:
                        "'SF Mono', 'Consolas', 'Roboto Mono', monospace",
                      fontSize: "14px",
                      color: "var(--text-h)",
                      marginBottom: "6px",
                    }}
                  >
                    score = 1 − RMSD
                  </div>
                  <div
                    style={{
                      fontFamily:
                        "'SF Mono', 'Consolas', 'Roboto Mono', monospace",
                      fontSize: "12px",
                      color: "var(--text)",
                    }}
                  >
                    RMSD = √(Σ(
                    <span style={{ color: T_COLOUR, fontWeight: 500 }}>t</span>{" "}
                    −{" "}
                    <span style={{ color: C_COLOUR, fontWeight: 500 }}>c</span>
                    )² / 8)
                  </div>
                </div>
                <p
                  style={{
                    fontFamily: "var(--custom-badge)",
                    fontSize: "12px",
                    color: "var(--text)",
                    lineHeight: 1.55,
                    margin: "0 0 4px",
                  }}
                >
                  <span style={{ color: T_COLOUR, fontWeight: 500 }}>t</span> =
                  campaign target,{" "}
                  <span style={{ color: C_COLOUR, fontWeight: 500 }}>c</span> =
                  creator measured
                </p>
                <p
                  style={{
                    fontFamily: "var(--custom-badge)",
                    fontSize: "12.5px",
                    color: "var(--text)",
                    lineHeight: 1.55,
                    margin: 0,
                  }}
                >
                  Per-emotion mismatch, averaged and inverted. Higher means a
                  closer match.
                </p>
              </div>

              {/* creator measured column (c) */}
              <div
                style={{
                  background: "var(--surface-container-low)",
                  borderRadius: "8px",
                  padding: "14px",
                  border: "0.5px solid var(--border)",
                }}
              >
                <div
                  style={{
                    display: "flex",
                    alignItems: "center",
                    gap: "6px",
                    marginBottom: "10px",
                  }}
                >
                  <span
                    style={{
                      display: "inline-block",
                      width: "8px",
                      height: "8px",
                      borderRadius: "50%",
                      background: C_COLOUR,
                    }}
                  />
                  <span
                    style={{
                      fontFamily: "var(--custom-heading)",
                      fontSize: "13px",
                      fontWeight: 500,
                      color: "var(--text-h)",
                    }}
                  >
                    Creator's measured vibe (
                    <span style={{ color: C_COLOUR }}>c</span>)
                  </span>
                </div>
                <div
                  style={{
                    display: "flex",
                    alignItems: "flex-end",
                    gap: "4px",
                    height: "40px",
                    marginBottom: "12px",
                  }}
                >
                  {C_HEIGHTS.map((h, i) => (
                    <div
                      key={i}
                      style={{
                        width: "10px",
                        height: `${h}%`,
                        background: C_COLOUR,
                        borderRadius: "2px 2px 0 0",
                      }}
                    />
                  ))}
                </div>
                <p
                  style={{
                    fontFamily: "var(--custom-badge)",
                    fontSize: "12.5px",
                    color: "var(--text)",
                    lineHeight: 1.55,
                    margin: 0,
                  }}
                >
                  Extracted from the creator's content by multimodal affective
                  computing models (Imentiv AI for video, Gemini for images).
                  Aggregated with recency weighting.
                </p>
              </div>
            </div>
          </div>

          {/* threshold callout */}
          <div
            style={{
              marginTop: "18px",
              padding: "12px 16px",
              background: "var(--surface-container-low)",
              borderRadius: "8px",
              border: "0.5px solid var(--border)",
            }}
          >
            <p
              style={{
                fontFamily: "var(--custom-badge)",
                fontSize: "14px",
                color: "var(--text-h)",
                margin: 0,
                lineHeight: 1.5,
              }}
            >
              A creator qualifies for the shortlist when their score reaches the
              campaign's threshold (default{" "}
              <span style={{ fontWeight: 500 }}>0.70</span>).
            </p>
          </div>

          {/* authenticity gap closing line */}
          <div
            style={{
              borderTop: "0.5px solid var(--border)",
              marginTop: "18px",
              paddingTop: "16px",
            }}
          >
            <p
              style={{
                fontFamily: "var(--custom-badge)",
                fontSize: "14px",
                color: "var(--text-h)",
                textAlign: "center",
                margin: 0,
                lineHeight: 1.6,
              }}
            >
              This is how vibe matching closes the{" "}
              <span
                style={{
                  color: VIBE_ACCENT,
                  fontWeight: 500,
                  borderBottom: `1.5px solid ${VIBE_ACCENT}`,
                  paddingBottom: "1px",
                }}
              >
                authenticity gap
              </span>{" "}
              between{" "}
              <span style={{ fontWeight: 500 }}>quantitative metrics</span> and{" "}
              <span style={{ fontWeight: 500 }}>
                qualitative emotional resonance
              </span>
              .
            </p>
          </div>
        </div>
      </div>
    </div>
  );
}
