import Modal from "./screen elements/Modal";
import RainbowWord from "./screen elements/RainbowWord";

// t warm (brand-crafted), c cool (AI-measured). these two belong to the t/c comparison and nothing else
const T_COLOUR = "#c2410c";
const C_COLOUR = "#0f766e";

// the one accent left for "authenticity gap" - "vibe" itself went multicolour, so it
// gets RainbowWord instead of this now
const VIBE_ACCENT = "#be185d";

// illustrative only, NOT real weights - just shows "same 8 axes, different values"
const T_HEIGHTS = [70, 55, 40, 25, 15, 30, 45, 60];
const C_HEIGHTS = [60, 35, 65, 20, 25, 40, 30, 55];

// Modal owns the overlay/escape/close plumbing now, this file just brings content
export default function HowScoreIsCalculatedModal({ open, onClose }) {
  return (
    <Modal
      open={open}
      onClose={onClose}
      title={<>How the <RainbowWord word="vibe" rainbow /> match score is calculated</>}
      subtitle="A quick tour of the pipeline behind every score."
    >
      {/* body */}
      <div>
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
                fontFamily: "var(--custom-explainer)",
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
              <span style={{ fontWeight: 500 }}><RainbowWord word="vibe" /></span>.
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
                    fontFamily: "var(--custom-explainer)",
                    fontSize: "12.5px",
                    color: "var(--text)",
                    lineHeight: 1.55,
                    margin: 0,
                  }}
                >
                  The brand manager sets eight independent Plutchik emotion strengths. Matching compares these directly with the creator?s eight measured strengths.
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
                    fontFamily: "var(--custom-explainer)",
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
                    Creator's measured <RainbowWord word="vibe" /> (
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
                    fontFamily: "var(--custom-explainer)",
                    fontSize: "12.5px",
                    color: "var(--text)",
                    lineHeight: 1.55,
                    margin: 0,
                  }}
                >
                  Emotional signals are measured by two complementary models: Gemini analyses the
                  full video holistically, while Imentiv AI independently measures vocal
                  emotion from speech prosody (pitch, tone, rhythm) through audio analysis. Imentiv also analyses the Gemini-generated content summary. Available readings are blended per emotion at base weights 0.60 / 0.40 / 0.20, then aggregated into a single emotional profile,
                  weighted more heavily toward recent content.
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
                fontFamily: "var(--custom-explainer)",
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
                fontFamily: "var(--custom-explainer)",
                fontSize: "14px",
                color: "var(--text-h)",
                textAlign: "center",
                margin: 0,
                lineHeight: 1.6,
              }}
            >
              This is how <RainbowWord word="vibe" /> matching closes the{" "}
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
              between a brand campaign and a creator, using{" "}
              <span style={{ fontWeight: 500 }}>quantitative metrics</span> and{" "}
              <span style={{ fontWeight: 500 }}>
                qualitative emotional resonance
              </span>
              .
            </p>
          </div>
      </div>
    </Modal>
  );
}
