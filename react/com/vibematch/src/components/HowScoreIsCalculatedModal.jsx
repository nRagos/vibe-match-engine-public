import Modal from "./screen elements/Modal";
import RainbowWord from "./screen elements/RainbowWord";

// t warm (brand-crafted), c cool (AI-measured). themed via CSS vars so the
// colourblind themes get their own verified-safe pair - see VibeRadar.jsx, which
// uses the exact same tokens so the two never drift apart
const T_COLOUR = "var(--target-ink)";
const C_COLOUR = "var(--measured-ink)";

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
              Before anyone is scored, VibeMatch narrows the field to creators who are
              actually{" "}
              <span style={{ color: "var(--text-h)", fontWeight: 500 }}>
                eligible
              </span>
              . This step is pass/fail, a creator either meets every condition or
              drops out, and <RainbowWord word="vibe" /> does not come into it yet.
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
                ✓ On YouTube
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
                Keywords (optional)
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
                Target versus measured, emotion by emotion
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
                  You set a strength from 0 to 100 for each of the 8 core emotions, how much joy, how much anger, and so on, and together those eight values form the target every creator is measured against.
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
                  The gap, as one number
                </div>
                <div
                  style={{
                    background: "var(--surface-container)",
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
                  creator's measured value (both on a 0 to 1 scale here)
                </p>
                <p
                  style={{
                    fontFamily: "var(--custom-explainer)",
                    fontSize: "12.5px",
                    color: "var(--text)",
                    lineHeight: 1.55,
                    margin: "0 0 4px",
                  }}
                >
                  The gap on each emotion is squared, averaged across all eight,
                  then square-rooted. The result is the RMSD, short for
                  root-mean-square deviation, and it is the name you may see in
                  the data. Subtracting it from 1 flips the scale, so a closer
                  match scores higher.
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
                  Gemini interprets each video as a whole. If Gemini is unavailable,
                  Imentiv measures facial expressions instead. Imentiv also measures
                  vocal expression and analyses either the spoken transcript or a
                  Gemini-generated summary. The visual reading has base weight 0.60,
                  voice 0.40, and text 0.20. For each emotion, these weights are divided
                  by the total of the sources that measured it. Missing readings do
                  not become zeroes. The available readings form one emotional
                  profile, with more recent content carrying more weight.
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
              A creator makes the shortlist once their score reaches the campaign's
              threshold, which is{" "}
              <span style={{ fontWeight: 500 }}>0.70 (70%)</span> by default.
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
              That is the whole idea behind <RainbowWord word="vibe" /> matching:
              follower counts show how far a creator reaches, while their actual
              content shows whether they are a real fit.
            </p>
          </div>
      </div>
    </Modal>
  );
}
