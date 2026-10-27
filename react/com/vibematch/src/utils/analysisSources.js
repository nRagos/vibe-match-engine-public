/** Provider labels shared by evidence, analysis views and downloaded reports.
 * @author Gabriel Chetty
 */
export const ANALYSIS_SOURCES = [
    { key: "gemini", label: "Video", provider: "Gemini", name: "Gemini video", colour: "#312e81", base: .6,
        meaning: "Video context and delivery." },
    { key: "imentivVisual", label: "Visual", provider: "Imentiv", name: "Imentiv facial expressions", colour: "#312e81", base: .6,
        meaning: "Facial expressions in the analysed video. This source does not interpret scenes or identify the creator." },
    { key: "imentivAudio", label: "Voice", provider: "Imentiv", name: "Imentiv voice", colour: "#6366f1", base: .4,
        meaning: "Vocal expression." },
    { key: "imentivText", label: "Text", provider: "Imentiv", name: "Imentiv text", colour: "#a5b4fc", base: .2,
        meaning: "Analysis of Gemini’s generated video summary. This text source depends on the video interpretation." },
];

export function textSourceMeaning(inputKinds = []) {
    const transcript = inputKinds.includes("TRANSCRIPT") || inputKinds.includes("IMENTIV_TRANSCRIPT");
    if (transcript && inputKinds.includes("GEMINI_SUMMARY"))
        return "Analysis of video transcripts and Gemini-generated summaries, according to each video's recorded input.";
    if (transcript)
        return `Analysis of the video's spoken transcript${inputKinds.includes("IMENTIV_TRANSCRIPT") ? " produced by Imentiv" : ""}. This source does not depend on Gemini's video summary.`;
    return ANALYSIS_SOURCES.find(source => source.key === "imentivText").meaning;
}

export function availableEvidenceSources(coverage) {
    return ANALYSIS_SOURCES.filter(source => coverage?.sourceVideoCounts?.[source.key] > 0);
}
