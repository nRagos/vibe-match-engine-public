import { EMOTION_KEYS } from "../components/screen elements/emotionHeatmapConfig";
import { Capacitor } from "@capacitor/core";
import { Filesystem, Directory } from "@capacitor/filesystem";
import { Share } from "@capacitor/share";
import { formatPercent, formatScore } from "./formatters";
import { explanationGaps, plainSummary, verdict } from "./matchExplanation";
import { availableEvidenceSources, textSourceMeaning } from "./analysisSources";
import { formatAnalysisTime } from "./explainability";

// Filesystem wants raw base64, but FileReader hands back a "data:<mime>;base64,..." URL
function blobToBase64(blob) {
    return new Promise((resolve, reject) => {
        const reader = new FileReader();
        reader.onerror = reject;
        reader.onload = () => resolve(String(reader.result).split(',')[1]);
        reader.readAsDataURL(blob);
    });
}

async function triggerDownload(blob, filename) {
    if (!Capacitor.isNativePlatform()) {
        const url = URL.createObjectURL(blob);
        const a = document.createElement('a');
        a.href = url;
        a.download = filename;
        document.body.appendChild(a);
        a.click();
        a.remove();
        const revoke = URL.revokeObjectURL.bind(URL);
        setTimeout(() => revoke(url), 1000);
        return;
    }

    // an Android WebView ignores <a download>, so write the file out and hand it
    // to the system share sheet instead
    const data = await blobToBase64(blob);
    const { uri } = await Filesystem.writeFile({
        path: filename,
        data,
        directory: Directory.Cache,
    });
    await Share.share({ title: filename, url: uri });
}

function emotionEntries(creator) {
    return EMOTION_KEYS.map(key => [key, creator.emotionalProfile?.[key] ?? null]);
}

// ===== audience insight (from public comments) =====
// a complementary read for whoever opens the export - it is never part of the match score

const AUDIENCE_NOTE = 'Audience insight is derived from public comments and is not part of the match score.';

function topEntries(scores, count) {
    return Object.entries(scores ?? {}).sort(([, a], [, b]) => b - a).slice(0, count);
}

// "312 comments on 4 Shorts" - the sample size, so nobody over-reads a thin one
function audienceSample(audience) {
    const shorts = audience.shortsAnalysed;
    return `${audience.commentCount} comments on ${shorts} Short${shorts === 1 ? '' : 's'}`;
}

// one compact line for the shortlist table: top vibes, top raw reactions, sample size
function audienceSummary(creator) {
    const audience = creator.audienceProfile;
    if (!audience) return '—';
    const vibes = topEntries(audience.vibes, 3)
        .map(([key, value]) => `${key.toUpperCase()} ${formatPercent(value)}`)
        .join(', ');
    const raw = topEntries(audience.rawEmotions, 2).map(([key]) => key).join(', ');
    return [vibes, raw && `reactions: ${raw}`, `(${audienceSample(audience)})`].filter(Boolean).join('\n');
}

// backend doesn't send age/gender/country yet, so swap the ugly "undefined" for a dash
function orDash(value) {
    return value == null || value === '' ? '—' : value;
}

function recordedEmotion(value) {
    return typeof value === 'number' && Number.isFinite(value) ? formatPercent(value) : 'Not measured';
}

function csvRow(values) {
    return values.map(value => `"${String(value ?? '').replaceAll('"', '""')}"`).join(',');
}

function platformSummary(platform) {
    const term = platform.name?.toLowerCase() === 'youtube' ? 'subscribers' : 'followers';
    return `${platform.name ?? 'Platform'} ${platform.handle ?? ''} (${platform.followers == null ? `${term} not recorded` : `${platform.followers.toLocaleString()} ${term}`})`;
}

function hasCampaignScore(creator, campaignName) {
    return Boolean(campaignName) && typeof creator.vibeMatchScore === 'number' && Number.isFinite(creator.vibeMatchScore);
}

// Gabriel: a saved score keeps its own evidence, even after a newer creator analysis.
function evidenceRows(creator, matched) {
    const coverage = matched ? creator.matchExplanation?.evidenceCoverage : creator.evidenceCoverage;
    if (!coverage) return [['Evidence', 'Not recorded for this result']];
    return [
        ['Contributing videos', coverage.contributingVideoCount],
        ['Last contributing analysis', formatAnalysisTime(coverage.lastAnalysedAt)],
        ...availableEvidenceSources(coverage).map(source => [`${source.label} - ${source.provider}`,
            `${coverage.sourceVideoCounts[source.key]} of ${coverage.contributingVideoCount} videos. ${source.key === 'imentivText' ? textSourceMeaning(coverage.sourceInputKinds?.imentivText) : source.meaning}`]),
    ];
}

function evidenceSummary(creator, matched) {
    return evidenceRows(creator, matched).map(([label, value]) => `${label}: ${value}`).join(' | ');
}

export function exportAsTxt(creators, campaignName = 'campaign') {
    const lines = creators.map(c => {
        const platforms = (c.platforms ?? [])
            .map(p => `  - ${platformSummary(p)}`)
            .join('\n');
        const emotions = emotionEntries(c)
            .map(([key, value]) => `  ${key.toUpperCase()}: ${value == null ? "Not measured" : formatPercent(value)}`)
            .join('\n');
        return [
            `CREATOR: ${c.name}`,
            `Age: ${orDash(c.age)} | Gender: ${orDash(c.gender)} | Country: ${orDash(c.country)}`,
            `Vibe Match Score: ${formatScore(c.vibeMatchScore)}`,
            evidenceSummary(c, true),
            `Platforms:`,
            platforms,
            `Emotions:`,
            emotions,
            '─'.repeat(40),
        ].join('\n');
    });

    const header = `CREATOR SHORTLIST — ${campaignName.toUpperCase()}\n${'═'.repeat(40)}\n\n`;
    const content = header + lines.join('\n\n');
    return triggerDownload(new Blob([content], { type: 'text/plain' }), `${slugify(campaignName)}-creators.txt`);
}

export function exportAsCsv(creators, campaignName = 'campaign') {
    const emotionKeys = EMOTION_KEYS;
    const headers = [
        'Name', 'Age', 'Gender', 'Country', 'Vibe Match Score',
        'Platforms',
        ...emotionKeys,
        'Analysis evidence',
    ];

    const rows = creators.map(c => {
        const platforms = (c.platforms ?? [])
            .map(platformSummary)
            .join(' | ');
        return csvRow([
            c.name,
            orDash(c.age),
            orDash(c.gender),
            orDash(c.country),
            formatScore(c.vibeMatchScore),
            platforms,
            ...emotionKeys.map(k => recordedEmotion(c.emotionalProfile?.[k])),
            evidenceSummary(c, true),
        ]);
    });

    const csv = [csvRow(headers), ...rows].join('\r\n');
    return triggerDownload(new Blob([csv], { type: 'text/csv;charset=utf-8' }), `${slugify(campaignName)}-creators.csv`);
}

// ===== the decision-ready shortlist pdf =====
// panel's test was "can I make a decision off this?". so: page one is the answer
// (who to pick + why), then one page per creator with the receipts.
// heads up: jspdf's built-in font only knows basic latin, so no ≥ or → in here

const PDF_HEAD = [11, 28, 48];   // --text-h, same navy as the other exports
const PDF_MUTED = 100;
const PDF_MARGIN = 40;

// stuff the backend doesn't send yet (relevance #2, conflicts #4, audience #17).
// read them if they show up so the report lights up for free later - until
// then say so out loud instead of quietly leaving them off
function notAssessed(value, format = (v) => v) {
    if (value == null || (Array.isArray(value) && value.length === 0)) return 'Not assessed yet';
    return format(value);
}

// why we'd pick them, in one breath. used on both the summary and the dossier
function rationale(creator, gaps, threshold) {
    const lines = [
        `${verdict(creator.vibeMatchScore, threshold)}: ${formatScore(creator.vibeMatchScore)} vs a ${threshold}% bar.`,
        plainSummary(gaps),
    ];
    const audiences = (creator.platforms ?? []).map(platformSummary);
    if (audiences.length) lines.push(`Audience by platform: ${audiences.join('; ')}.`);
    return lines.join(' ');
}

// prints wrapped text and hands back the next free y
function paragraph(doc, text, y, { size = 10, colour = 20, width } = {}) {
    doc.setFontSize(size);
    doc.setTextColor(colour);
    const lines = doc.splitTextToSize(text, width ?? doc.internal.pageSize.getWidth() - PDF_MARGIN * 2);
    doc.text(lines, PDF_MARGIN, y);
    return y + lines.length * size * 1.3;
}

function sectionLabel(doc, text, y) {
    doc.setFontSize(8);
    doc.setTextColor(PDF_MUTED);
    doc.text(text.toUpperCase(), PDF_MARGIN, y);
    return y + 12;
}

function topTargetEmotions(campaign, count = 4) {
    return EMOTION_KEYS.map(key => [key, campaign.emotionalProfile?.[key]])
        .filter(([, value]) => typeof value === "number" && Number.isFinite(value) && value > 0)
        .sort(([, a], [, b]) => b - a)
        .slice(0, count)
        .map(([key, value]) => `${key} ${Math.round(value)}`)
        .join(', ') || '—';
}

function addSummaryPage(doc, ranked, campaign, threshold, autoTable) {
    const campaignName = campaign.campaignName ?? 'Campaign';
    let y = 50;

    doc.setFontSize(20);
    doc.setTextColor(...PDF_HEAD);
    doc.text(`${campaignName}: creator shortlist`, PDF_MARGIN, y);
    y += 16;
    y = paragraph(doc, `${campaign.brand ?? '—'}  ·  generated ${new Date().toLocaleString(undefined, { dateStyle: 'medium', timeStyle: 'long' })}`, y, { size: 9, colour: PDF_MUTED });

    // the answer first - that's the whole point of a decision report
    y += 10;
    y = sectionLabel(doc, 'Recommendation', y);
    if (ranked.length === 0) {
        y = paragraph(doc, `No creators cleared the ${threshold}% threshold. Try lowering it, broadening the keywords or widening the follower range.`, y, { size: 12 });
    } else {
        const { creator, gaps } = ranked[0];
        y = paragraph(doc, `Go with ${creator.name}.`, y + 6, { size: 14, colour: PDF_HEAD[0] });
        y = paragraph(doc, rationale(creator, gaps, threshold), y, { size: 10 });
        if (ranked.length > 1) {
            const backups = ranked.slice(1, 3).map(({ creator: c }) => `${c.name} (${formatScore(c.vibeMatchScore)})`).join(' and ');
            y = paragraph(doc, `Backup${ranked.length > 2 ? 's' : ''}: ${backups}.`, y, { size: 10 });
        }
    }

    // what we were matching against, so the numbers below mean something
    y += 8;
    y = sectionLabel(doc, 'The brief', y);
    const brief = [
        campaign.description ? `About: ${campaign.description}` : null,
        `Target vibe (strongest asks): ${topTargetEmotions(campaign)}`,
        `Platforms: ${(campaign.platforms ?? []).join(', ') || '—'}   ·   Keywords: ${(campaign.keywords ?? []).join(', ') || '—'}`,
        `Deadline: ${orDash(campaign.launchDate)}   ·   Match threshold: ${threshold}% (${ranked.length} creator${ranked.length === 1 ? '' : 's'} cleared it)`,
    ].filter(Boolean);
    brief.forEach((line) => { y = paragraph(doc, line, y, { size: 9 }); });

    // everyone, ranked, one line each. details live on their own pages
    if (ranked.length > 0) {
        // relevance/risk columns only earn their space once the backend sends them -
        // a column of "not assessed yet" x20 is just noise
        const hasRelevance = ranked.some(({ creator: c }) => c.relevanceScore != null);
        const hasRisks = ranked.some(({ creator: c }) => (c.conflicts ?? []).length > 0);

        y += 8;
        y = sectionLabel(doc, 'Ranked shortlist', y);
        autoTable(doc, {
            startY: y,
            head: [['#', 'Creator', 'Match', 'Verdict', 'Why', ...(hasRelevance ? ['Relevance'] : []), ...(hasRisks ? ['Risks'] : [])]],
            body: ranked.map(({ creator: c, gaps }, i) => [
                i + 1,
                c.name,
                formatScore(c.vibeMatchScore),
                verdict(c.vibeMatchScore, threshold),
                plainSummary(gaps),
                ...(hasRelevance ? [notAssessed(c.relevanceScore, formatPercent)] : []),
                ...(hasRisks ? [notAssessed(c.conflicts, (list) => list.join(', '))] : []),
            ]),
            styles: { fontSize: 8, cellPadding: 4, valign: 'top' },
            headStyles: { fillColor: PDF_HEAD },
            columnStyles: { 0: { cellWidth: 18 }, 1: { cellWidth: 90 }, 2: { cellWidth: 46 }, 3: { cellWidth: 60 } },
            margin: { left: PDF_MARGIN, right: PDF_MARGIN },
        });
        y = doc.lastAutoTable.finalY + 8;

        if (!hasRelevance || !hasRisks) {
            paragraph(doc, 'Ranked on emotional fit only. Relevance and competitor conflicts are not assessed. Audience emotion, where recorded, is a separate insight from public comments.', y, { size: 8, colour: PDF_MUTED });
        }
    }
}

function addCreatorPage(doc, { creator, gaps }, rank, threshold, autoTable) {
    doc.addPage();
    let y = 50;

    doc.setFontSize(9);
    doc.setTextColor(PDF_MUTED);
    doc.text(`#${rank}  ·  ${verdict(creator.vibeMatchScore, threshold).toUpperCase()}`, PDF_MARGIN, y);
    y += 20;
    doc.setFontSize(18);
    doc.setTextColor(...PDF_HEAD);
    doc.text(creator.name ?? 'Unnamed creator', PDF_MARGIN, y);
    doc.text(formatScore(creator.vibeMatchScore), doc.internal.pageSize.getWidth() - PDF_MARGIN, y, { align: 'right' });
    y += 22;

    y = sectionLabel(doc, 'Why this score', y);
    y = paragraph(doc, plainSummary(gaps), y, { size: 11 });
    y += 4;

    // the receipts: what the brand asked for vs what this creator actually gives
    if (gaps.length > 0) {
        autoTable(doc, {
            startY: y,
            head: [['Emotion', 'Target', 'Measured', 'Gap']],
            body: gaps.map((g) => [
                g.key,
                Math.round(g.target),
                Math.round(g.measured),
                `${g.gap > 0 ? '+' : ''}${Math.round(g.gap)}`,
            ]),
            styles: { fontSize: 8, cellPadding: 3 },
            headStyles: { fillColor: PDF_HEAD },
            margin: { left: PDF_MARGIN, right: PDF_MARGIN },
            didParseCell: (data) => {
                // numbers right-aligned, headers included, so they actually sit over their column
                if (data.column.index > 0) data.cell.styles.halign = 'right';
                // tint the big misses so the eye lands on what's dragging the score
                if (data.section === 'body' && Math.abs(gaps[data.row.index].gap) > 10) {
                    data.cell.styles.fillColor = [253, 226, 226];
                }
            },
        });
        y = doc.lastAutoTable.finalY + 6;
        y = paragraph(doc, 'Sorted biggest gap first. Highlighted rows are more than 10 points off target. Negative = less than asked for, positive = more.', y, { size: 7, colour: PDF_MUTED });
    }

    y += 10;
    y = sectionLabel(doc, 'Key metrics', y);
    const platformLines = (creator.platforms ?? []).map(platformSummary);
    const metrics = [
        ...platformLines,
        creator.emotionalAlignmentScore != null ? `Emotional alignment: ${formatPercent(creator.emotionalAlignmentScore)}` : null,
        ...evidenceRows(creator, true).map(([label, value]) => `${label}: ${value}`),
    ].filter(Boolean);
    metrics.forEach((line) => { y = paragraph(doc, line, y, { size: 9 }); });

    y += 10;
    y = sectionLabel(doc, 'Relevance, risks and audience', y);
    y = paragraph(doc, `Relevance to the campaign: ${notAssessed(creator.relevanceScore, formatPercent)}`, y, { size: 9 });
    y = paragraph(doc, `Conflicts and risks: ${notAssessed(creator.conflicts, (list) => list.join(', '))}`, y, { size: 9 });
    if (!creator.audienceProfile) y = paragraph(doc, `Audience response: ${notAssessed(creator.audienceResponse)}`, y, { size: 9 });

    y += 10;
    if (creator.audienceProfile) {
        y = sectionLabel(doc, 'Audience emotion from comments', y);
        y = paragraph(doc, audienceSummary(creator), y, { size: 9 });
        y = paragraph(doc, AUDIENCE_NOTE, y, { size: 8, colour: PDF_MUTED });
        y += 10;
    }

    y = sectionLabel(doc, 'Recommendation', y);
    paragraph(doc, rationale(creator, gaps, threshold), y, { size: 10 });
}

// page numbers go on last, once we know how many pages there are
function addPageNumbers(doc, campaignName) {
    const pages = doc.getNumberOfPages();
    const { width, height } = { width: doc.internal.pageSize.getWidth(), height: doc.internal.pageSize.getHeight() };
    for (let i = 1; i <= pages; i++) {
        doc.setPage(i);
        doc.setFontSize(7);
        doc.setTextColor(PDF_MUTED);
        doc.text(`VibeMatch  ·  ${campaignName}`, PDF_MARGIN, height - 20);
        doc.text(`${i} / ${pages}`, width - PDF_MARGIN, height - 20, { align: 'right' });
    }
}

/**
 * Exports the shortlist using each saved score's original comparison inputs.
 * Shared summary wording keeps the PDF consistent with the score explanation panel.
 *
 * @author Gabriel Chetty
 */
export async function exportAsPdf(creators, campaign = {}) {
    // Gabriel: load the report libraries only when a PDF is requested.
    const [{ jsPDF }, { default: autoTable }] = await Promise.all([import('jspdf'), import('jspdf-autotable')]);
    const campaignName = campaign.campaignName ?? 'campaign';
    const threshold = campaign.vibeThreshold ?? 70;
    const doc = new jsPDF({ orientation: 'portrait', unit: 'pt', format: 'a4' });

    // work out every creator's gaps once, best match first
    const ranked = [...creators]
        .sort((a, b) => b.vibeMatchScore - a.vibeMatchScore)
        .map((creator) => ({ creator, gaps: explanationGaps(creator.matchExplanation) }));

    addSummaryPage(doc, ranked, campaign, threshold, autoTable);
    ranked.forEach((entry, i) => addCreatorPage(doc, entry, i + 1, threshold, autoTable));
    addPageNumbers(doc, campaignName);

    return triggerDownload(doc.output('blob'), `${slugify(campaignName)}-shortlist.pdf`);
}

// ===== single-creator dossier exports (used by the creator profile page) =====

// turns "Maya Moodring" into "maya-moodring" for tidy filenames
function slugify(name) {
    const slug = (name ?? '').toLowerCase().replace(/[^a-z0-9]+/g, '-').replace(/^-+|-+$/g, '');
    return slug || 'creator';
}

// the signal behind the match score - skips it if the backend didn't send it
function subScoreEntries(creator) {
    const entries = [];
    if (creator.emotionalAlignmentScore != null) entries.push(['Emotional Alignment', formatPercent(creator.emotionalAlignmentScore)]);
    return entries;
}

// per-post rows oldest first plus OVERALL. null when there's nothing, so exports can skip the section
function postHistoryRows(heatmap) {
    if (!heatmap || (heatmap.isEmpty && heatmap.isEmpty())) return null;
    const rows = (heatmap.segments ?? []).map((s, i) => [`POST ${i + 1}`, s.emotions ?? {}]);
    if (Object.keys(heatmap.overall ?? {}).length) rows.push(['OVERALL', heatmap.overall]);
    return rows.length ? rows : null;
}

// every emotion key that shows up anywhere in the history, stable order
function historyEmotionKeys(rows) {
    return EMOTION_KEYS.filter(key => rows.some(([, emotions]) => key in emotions));
}

export function exportProfileAsTxt(creator, heatmap = null, campaignName = null) {
    const platforms = (creator.platforms ?? [])
        .map(p => `  - ${platformSummary(p)}`)
        .join('\n');
    const emotions = emotionEntries(creator)
        .map(([key, value]) => `  ${key.toUpperCase()}: ${value == null ? "Not measured" : formatPercent(value)}`)
        .join('\n');

    const lines = [
        `CREATOR PROFILE: ${creator.name}`,
        '═'.repeat(40),
        `Age: ${orDash(creator.age)} | Gender: ${orDash(creator.gender)} | Country: ${orDash(creator.country)}`,
        ...(hasCampaignScore(creator, campaignName) ? [`Vibe Match Score: ${formatScore(creator.vibeMatchScore)} (with ${campaignName})`] : []),
    ];

    const subScores = hasCampaignScore(creator, campaignName) ? subScoreEntries(creator) : [];
    if (subScores.length) {
        lines.push('Score Breakdown:');
        subScores.forEach(([label, value]) => lines.push(`  ${label}: ${value}`));
    }

    lines.push('Platforms:', platforms, 'Emotional Profile:', emotions,
        'Analysis evidence:', ...evidenceRows(creator, hasCampaignScore(creator, campaignName)).map(([label, value]) => `  ${label}: ${value}`));

    const history = postHistoryRows(heatmap);
    if (history) {
        lines.push('─'.repeat(40));
        if (heatmap.arcShape) lines.push(`Emotional Arc: ${heatmap.arcShape}`);
        if (heatmap.peakEmotion) lines.push(`Peak Emotion: ${heatmap.peakEmotion}`);
        lines.push('Post History (oldest first):');
        history.forEach(([label, postEmotions]) => {
            lines.push(`  ${label}:`);
            Object.entries(postEmotions).forEach(([key, value]) => {
                lines.push(`    ${key.toUpperCase()}: ${value == null ? "Not measured" : formatPercent(value)}`);
            });
        });
    }

    const audience = creator.audienceProfile;
    if (audience) {
        lines.push('─'.repeat(40), `Audience Emotional Profile (from ${audienceSample(audience)}):`);
        Object.entries(audience.vibes ?? {}).forEach(([key, value]) => {
            lines.push(`  ${key.toUpperCase()}: ${formatPercent(value)}`);
        });
        lines.push('Top Audience Reactions:');
        topEntries(audience.rawEmotions, 5).forEach(([key, value]) => {
            lines.push(`  ${key}: ${formatPercent(value)}`);
        });
        lines.push(AUDIENCE_NOTE);
    }

    return triggerDownload(new Blob([lines.join('\n')], { type: 'text/plain' }), `${slugify(creator.name)}-profile.txt`);
}

export function exportProfileAsCsv(creator, heatmap = null, campaignName = null) {
    const emotionKeys = emotionEntries(creator).map(([key]) => key);
    const platforms = (creator.platforms ?? [])
        .map(platformSummary)
        .join(' | ');

    // block one: the creator summary, same shape as the shortlist export
    const matched = hasCampaignScore(creator, campaignName);
    const subScores = matched ? subScoreEntries(creator) : [];
    const summaryHeaders = [
        'Name', 'Age', 'Gender', 'Country',
        ...(matched ? ['Vibe Match Score', 'Campaign'] : []),
        ...subScores.map(([label]) => label),
        'Platforms',
        ...emotionKeys,
    ];
    const summaryRow = [
        creator.name,
        orDash(creator.age),
        orDash(creator.gender),
        orDash(creator.country),
        ...(matched ? [formatScore(creator.vibeMatchScore), campaignName] : []),
        ...subScores.map(([, value]) => value),
        platforms,
        ...emotionKeys.map(k => recordedEmotion(creator.emotionalProfile?.[k])),
    ];

    const blocks = [[csvRow(summaryHeaders), csvRow(summaryRow)].join('\r\n')];
    blocks.push([['Analysis evidence', 'Recorded coverage'], ...evidenceRows(creator, matched)].map(csvRow).join('\r\n'));

    // block two: the per-post emotion matrix, when we have one
    const history = postHistoryRows(heatmap);
    if (history) {
        const historyKeys = historyEmotionKeys(history);
        const matrixHeader = csvRow(['Post', ...historyKeys]);
        const matrixRows = history.map(([label, postEmotions]) =>
            csvRow([label, ...historyKeys.map(k => recordedEmotion(postEmotions[k]))])
        );
        blocks.push([matrixHeader, ...matrixRows].join('\n'));
    }

    const audience = creator.audienceProfile;
    if (audience) {
        const rows = [
            ['Audience', 'Emotion', 'Score'],
            ...Object.entries(audience.vibes ?? {}).map(([key, value]) => ['Emotion', key, formatPercent(value)]),
            ...Object.entries(audience.rawEmotions ?? {}).map(([key, value]) => ['Reaction', key, formatPercent(value)]),
            ['Sample', audienceSample(audience), ''], ['Note', AUDIENCE_NOTE, ''],
        ];
        blocks.push(rows.map(csvRow).join('\r\n'));
    }

    return triggerDownload(new Blob([blocks.join('\r\n\r\n')], { type: 'text/csv;charset=utf-8' }), `${slugify(creator.name)}-profile.csv`);
}

export async function exportProfileAsXlsx(creator, heatmap = null, campaignName = null) {
    const ExcelJS = (await import('exceljs')).default;
    const workbook = new ExcelJS.Workbook();

    // header style on the new sheets follows the current design system
    const styleHeaderRow = (row) => row.eachCell(cell => {
        cell.font = { bold: true, color: { argb: 'FFFFFFFF' } };
        cell.fill = { type: 'pattern', pattern: 'solid', fgColor: { argb: 'FF0B1C30' } };
        cell.alignment = { vertical: 'middle' };
    });

    // sheet one: the profile as tidy label/value rows
    const profileSheet = workbook.addWorksheet('Profile');
    profileSheet.columns = [
        { header: 'Field', key: 'field', width: 26 },
        { header: 'Value', key: 'value', width: 50 },
    ];
    styleHeaderRow(profileSheet.getRow(1));

    const platforms = (creator.platforms ?? [])
        .map(platformSummary)
        .join(' | ');
    const profileRows = [
        ['Name', creator.name],
        ['Age', orDash(creator.age)],
        ['Gender', orDash(creator.gender)],
        ['Country', orDash(creator.country)],
        ...(hasCampaignScore(creator, campaignName) ? [['Vibe Match Score', formatScore(creator.vibeMatchScore)], ['Campaign', campaignName], ...subScoreEntries(creator)] : []),
        ['Platforms', platforms],
        ...(heatmap?.arcShape ? [['Emotional Arc', heatmap.arcShape]] : []),
        ...(heatmap?.peakEmotion ? [['Peak Emotion', heatmap.peakEmotion]] : []),
        ...emotionEntries(creator).map(([key, value]) => [key.toUpperCase(), value == null ? "Not measured" : formatPercent(value)]),
        ...evidenceRows(creator, hasCampaignScore(creator, campaignName)),
    ];
    profileRows.forEach(([field, value]) => profileSheet.addRow({ field, value }));

    // sheet two: the per-post emotion matrix, when we have one
    const history = postHistoryRows(heatmap);
    if (history) {
        const historyKeys = historyEmotionKeys(history);
        const historySheet = workbook.addWorksheet('Post History');
        historySheet.columns = [
            { header: 'Post', key: 'post', width: 12 },
            ...historyKeys.map(k => ({ header: k, key: k, width: 14 })),
        ];
        styleHeaderRow(historySheet.getRow(1));
        history.forEach(([label, postEmotions]) => {
            historySheet.addRow({
                post: label,
                ...historyKeys.reduce((acc, k) => ({ ...acc, [k]: recordedEmotion(postEmotions[k]) }), {}),
            });
        });
    }

    // sheet three: the audience read from comments, when there is one
    const audience = creator.audienceProfile;
    if (audience) {
        const audienceSheet = workbook.addWorksheet('Audience');
        audienceSheet.columns = [
            { header: 'Type', key: 'type', width: 12 },
            { header: 'Emotion', key: 'emotion', width: 22 },
            { header: 'Score', key: 'score', width: 12 },
        ];
        styleHeaderRow(audienceSheet.getRow(1));
        Object.entries(audience.vibes ?? {}).forEach(([key, value]) => {
            audienceSheet.addRow({ type: 'Emotion', emotion: key, score: formatPercent(value) });
        });
        Object.entries(audience.rawEmotions ?? {}).forEach(([key, value]) => {
            audienceSheet.addRow({ type: 'Reaction', emotion: key, score: formatPercent(value) });
        });
        audienceSheet.addRow({});
        audienceSheet.addRow({ type: 'Sample', emotion: audienceSample(audience) });
        audienceSheet.addRow({ type: 'Note', emotion: AUDIENCE_NOTE });
    }

    const buffer = await workbook.xlsx.writeBuffer();
    return triggerDownload(
        new Blob([buffer], { type: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet' }),
        `${slugify(creator.name)}-profile.xlsx`,
    );
}

export async function exportAsXlsx(creators, campaignName = 'campaign') {
    const ExcelJS = (await import('exceljs')).default;
    const workbook = new ExcelJS.Workbook();
    const sheet = workbook.addWorksheet('Creators');
    const emotionKeys = EMOTION_KEYS;

    sheet.columns = [
        { header: 'Name',             key: 'name',           width: 20 },
        { header: 'Age',              key: 'age',            width: 8  },
        { header: 'Gender',           key: 'gender',         width: 14 },
        { header: 'Country',          key: 'country',        width: 14 },
        { header: 'Vibe Match Score', key: 'vibeMatchScore', width: 18 },
        { header: 'Platforms',        key: 'platforms',      width: 45 },
        ...emotionKeys.map(k => ({
            header: k,
            key: k,
            width: 14,
        })),
        { header: 'Analysis evidence', key: 'analysisEvidence', width: 80 },
    ];

    // yellow header row to match the app design
    sheet.getRow(1).eachCell(cell => {
        cell.font = { bold: true, color: { argb: 'FF1F2330' } };
        cell.fill = { type: 'pattern', pattern: 'solid', fgColor: { argb: 'FFF4B628' } };
        cell.alignment = { vertical: 'middle' };
    });

    creators.forEach(c => {
        sheet.addRow({
            name: c.name,
            age: orDash(c.age),
            gender: orDash(c.gender),
            country: orDash(c.country),
            vibeMatchScore: formatScore(c.vibeMatchScore),
            platforms: (c.platforms ?? [])
                .map(platformSummary)
                .join(' | '),
            ...emotionKeys.reduce((acc, k) => ({ ...acc, [k]: recordedEmotion(c.emotionalProfile?.[k]) }), {}),
            analysisEvidence: evidenceSummary(c, true),
        });
    });

    const buffer = await workbook.xlsx.writeBuffer();
    return triggerDownload(
        new Blob([buffer], { type: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet' }),
        `${slugify(campaignName)}-creators.xlsx`,
    );
}
