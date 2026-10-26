import { jsPDF } from "jspdf";
import autoTable from "jspdf-autotable";
import { Capacitor } from "@capacitor/core";
import { Filesystem, Directory } from "@capacitor/filesystem";
import { Share } from "@capacitor/share";
import { formatPercent, formatScore } from "./formatters";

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
        a.click();
        URL.revokeObjectURL(url);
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
    return Object.entries(creator.emotionalProfile ?? {});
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

export function exportAsTxt(creators, campaignName = 'campaign') {
    const lines = creators.map(c => {
        const platforms = c.platforms
            .map(p => `  - ${p.name} ${p.handle} — ${p.followers.toLocaleString()} followers`)
            .join('\n');
        const emotions = emotionEntries(c)
            .map(([key, value]) => `  ${key.toUpperCase()}: ${formatPercent(value)}`)
            .join('\n');
        return [
            `CREATOR: ${c.name}`,
            `Age: ${orDash(c.age)} | Gender: ${orDash(c.gender)} | Country: ${orDash(c.country)}`,
            `Vibe Match Score: ${formatScore(c.vibeMatchScore)}`,
            `Platforms:`,
            platforms,
            `Emotions:`,
            emotions,
            '─'.repeat(40),
        ].join('\n');
    });

    const header = `CREATOR SHORTLIST — ${campaignName.toUpperCase()}\n${'═'.repeat(40)}\n\n`;
    const content = header + lines.join('\n\n');
    triggerDownload(new Blob([content], { type: 'text/plain' }), `${campaignName}-creators.txt`);
}

export function exportAsCsv(creators, campaignName = 'campaign') {
    const emotionKeys = [...new Set(creators.flatMap(c => emotionEntries(c).map(([key]) => key)))];
    const headers = [
        'Name', 'Age', 'Gender', 'Country', 'Vibe Match Score',
        'Platforms',
        ...emotionKeys,
    ];

    const rows = creators.map(c => {
        const platforms = c.platforms
            .map(p => `${p.name} ${p.handle} (${p.followers.toLocaleString()})`)
            .join(' | ');
        return [
            `"${c.name}"`,
            orDash(c.age),
            `"${orDash(c.gender)}"`,
            `"${orDash(c.country)}"`,
            `"${formatScore(c.vibeMatchScore)}"`,
            `"${platforms}"`,
            ...emotionKeys.map(k => formatPercent(c.emotionalProfile?.[k] ?? 0)),
        ].join(',');
    });

    const csv = [headers.join(','), ...rows].join('\n');
    triggerDownload(new Blob([csv], { type: 'text/csv' }), `${campaignName}-creators.csv`);
}

// the whole campaign as a pdf - campaign details up top, then a table of everyone
// who made the shortlist. jspdf writes the file, autotable draws the table
export function exportAsPdf(creators, campaign = {}) {
    const campaignName = campaign.campaignName ?? 'campaign';
    const doc = new jsPDF({ orientation: 'landscape', unit: 'pt', format: 'a4' });
    const marginX = 40;
    let y = 48;

    doc.setFontSize(18);
    doc.text(`${campaignName}`, marginX, y);

    y += 18;
    doc.setFontSize(10);
    doc.setTextColor(90);
    doc.text(`${campaign.brand ?? '—'}  ·  generated ${new Date().toLocaleString()}`, marginX, y);

    // campaign details, two per line so it stays readable on one page
    y += 22;
    doc.setTextColor(20);
    const details = [
        `Deadline: ${orDash(campaign.launchDate)}`,
        `Platforms: ${(campaign.platforms ?? []).join(', ') || '—'}`,
        `Threshold: ${campaign.vibeThreshold ?? 70}%  (only creators at or above this are shortlisted)`,
        `Keywords: ${(campaign.keywords ?? []).join(', ') || '—'}`,
        `Creators shortlisted: ${creators.length}`,
    ];
    details.forEach(line => {
        doc.text(line, marginX, y);
        y += 14;
    });

    // one row per creator. the sub-score gets a dash when the backend didn't send it
    const body = creators.map(c => [
        c.name,
        formatScore(c.vibeMatchScore),
        c.emotionalAlignmentScore != null ? formatPercent(c.emotionalAlignmentScore) : '—',
        (c.platforms ?? []).map(p => `${p.name} ${p.handle} (${p.followers.toLocaleString()})`).join('\n') || '—',
        emotionEntries(c)
            .sort(([, a], [, b]) => b - a)
            .slice(0, 3)
            .map(([key, value]) => `${key.toUpperCase()} ${formatPercent(value)}`)
            .join(', ') || '—',
        audienceSummary(c),
    ]);

    autoTable(doc, {
        startY: y + 6,
        head: [['Creator', 'Match', 'Emotional', 'Platforms', 'Top emotions', 'Audience (comments)']],
        body,
        styles: { fontSize: 8, cellPadding: 4, valign: 'top' },
        headStyles: { fillColor: [11, 28, 48] },
        columnStyles: { 3: { cellWidth: 160 }, 4: { cellWidth: 140 }, 5: { cellWidth: 170 } },
        margin: { left: marginX, right: marginX },
    });

    // only worth the line when someone on the list actually has an audience read
    if (creators.some(c => c.audienceProfile)) {
        let noteY = doc.lastAutoTable.finalY + 14;
        // a table that fills the page would push the note off the bottom edge
        if (noteY > doc.internal.pageSize.getHeight() - 24) {
            doc.addPage();
            noteY = 48;
        }
        doc.setFontSize(8);
        doc.setTextColor(90);
        doc.text(AUDIENCE_NOTE, marginX, noteY);
    }

    return triggerDownload(doc.output('blob'), `${slugify(campaignName)}-creators.pdf`);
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
    return [...new Set(rows.flatMap(([, emotions]) => Object.keys(emotions)))];
}

export function exportProfileAsTxt(creator, heatmap = null, campaignName = null) {
    const platforms = (creator.platforms ?? [])
        .map(p => `  - ${p.name} ${p.handle} — ${p.followers.toLocaleString()} followers`)
        .join('\n');
    const emotions = emotionEntries(creator)
        .map(([key, value]) => `  ${key.toUpperCase()}: ${formatPercent(value)}`)
        .join('\n');

    const lines = [
        `CREATOR PROFILE: ${creator.name}`,
        '═'.repeat(40),
        `Age: ${orDash(creator.age)} | Gender: ${orDash(creator.gender)} | Country: ${orDash(creator.country)}`,
        `Vibe Match Score: ${formatScore(creator.vibeMatchScore)}${campaignName ? ` (with ${campaignName})` : ''}`,
    ];

    const subScores = subScoreEntries(creator);
    if (subScores.length) {
        lines.push('Score Breakdown:');
        subScores.forEach(([label, value]) => lines.push(`  ${label}: ${value}`));
    }

    lines.push('Platforms:', platforms, 'Emotional Profile:', emotions);

    const history = postHistoryRows(heatmap);
    if (history) {
        lines.push('─'.repeat(40));
        if (heatmap.arcShape) lines.push(`Emotional Arc: ${heatmap.arcShape}`);
        if (heatmap.peakEmotion) lines.push(`Peak Emotion: ${heatmap.peakEmotion}`);
        lines.push('Post History (oldest first):');
        history.forEach(([label, postEmotions]) => {
            lines.push(`  ${label}:`);
            Object.entries(postEmotions).forEach(([key, value]) => {
                lines.push(`    ${key.toUpperCase()}: ${formatPercent(value)}`);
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

    triggerDownload(new Blob([lines.join('\n')], { type: 'text/plain' }), `${slugify(creator.name)}-profile.txt`);
}

export function exportProfileAsCsv(creator, heatmap = null, campaignName = null) {
    const emotionKeys = emotionEntries(creator).map(([key]) => key);
    const platforms = (creator.platforms ?? [])
        .map(p => `${p.name} ${p.handle} (${p.followers.toLocaleString()})`)
        .join(' | ');

    // block one: the creator summary, same shape as the shortlist export
    const summaryHeaders = [
        'Name', 'Age', 'Gender', 'Country', 'Vibe Match Score', 'Campaign',
        ...subScoreEntries(creator).map(([label]) => label),
        'Platforms',
        ...emotionKeys,
    ];
    const summaryRow = [
        `"${creator.name}"`,
        orDash(creator.age),
        `"${orDash(creator.gender)}"`,
        `"${orDash(creator.country)}"`,
        `"${formatScore(creator.vibeMatchScore)}"`,
        `"${campaignName ?? ''}"`,
        ...subScoreEntries(creator).map(([, value]) => `"${value}"`),
        `"${platforms}"`,
        ...emotionKeys.map(k => formatPercent(creator.emotionalProfile?.[k] ?? 0)),
    ];

    const blocks = [[summaryHeaders.join(','), summaryRow.join(',')].join('\n')];

    // block two: the per-post emotion matrix, when we have one
    const history = postHistoryRows(heatmap);
    if (history) {
        const historyKeys = historyEmotionKeys(history);
        const matrixHeader = ['Post', ...historyKeys].join(',');
        const matrixRows = history.map(([label, postEmotions]) =>
            [`"${label}"`, ...historyKeys.map(k => formatPercent(postEmotions[k] ?? 0))].join(',')
        );
        blocks.push([matrixHeader, ...matrixRows].join('\n'));
    }

    // block three: the audience read from comments, when there is one
    const audience = creator.audienceProfile;
    if (audience) {
        const rows = [
            ['Audience', 'Emotion', 'Score'].join(','),
            ...Object.entries(audience.vibes ?? {}).map(([key, value]) => ['"Vibe"', `"${key}"`, formatPercent(value)].join(',')),
            ...Object.entries(audience.rawEmotions ?? {}).map(([key, value]) => ['"Reaction"', `"${key}"`, formatPercent(value)].join(',')),
            `"Sample","${audienceSample(audience)}",`,
            `"Note","${AUDIENCE_NOTE}",`,
        ];
        blocks.push(rows.join('\n'));
    }

    triggerDownload(new Blob([blocks.join('\n\n')], { type: 'text/csv' }), `${slugify(creator.name)}-profile.csv`);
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
        .map(p => `${p.name} ${p.handle} (${p.followers.toLocaleString()})`)
        .join(' | ');
    const profileRows = [
        ['Name', creator.name],
        ['Age', orDash(creator.age)],
        ['Gender', orDash(creator.gender)],
        ['Country', orDash(creator.country)],
        ['Vibe Match Score', formatScore(creator.vibeMatchScore)],
        ...(campaignName ? [['Campaign', campaignName]] : []),
        ...subScoreEntries(creator),
        ['Platforms', platforms],
        ...(heatmap?.arcShape ? [['Emotional Arc', heatmap.arcShape]] : []),
        ...(heatmap?.peakEmotion ? [['Peak Emotion', heatmap.peakEmotion]] : []),
        ...emotionEntries(creator).map(([key, value]) => [key.toUpperCase(), formatPercent(value)]),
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
                ...historyKeys.reduce((acc, k) => ({ ...acc, [k]: formatPercent(postEmotions[k] ?? 0) }), {}),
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
            audienceSheet.addRow({ type: 'Vibe', emotion: key, score: formatPercent(value) });
        });
        Object.entries(audience.rawEmotions ?? {}).forEach(([key, value]) => {
            audienceSheet.addRow({ type: 'Reaction', emotion: key, score: formatPercent(value) });
        });
        audienceSheet.addRow({});
        audienceSheet.addRow({ type: 'Sample', emotion: audienceSample(audience) });
        audienceSheet.addRow({ type: 'Note', emotion: AUDIENCE_NOTE });
    }

    const buffer = await workbook.xlsx.writeBuffer();
    triggerDownload(
        new Blob([buffer], { type: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet' }),
        `${slugify(creator.name)}-profile.xlsx`,
    );
}

export async function exportAsXlsx(creators, campaignName = 'campaign') {
    const ExcelJS = (await import('exceljs')).default;
    const workbook = new ExcelJS.Workbook();
    const sheet = workbook.addWorksheet('Creators');
    const emotionKeys = [...new Set(creators.flatMap(c => emotionEntries(c).map(([key]) => key)))];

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
            platforms: c.platforms
                .map(p => `${p.name} ${p.handle} (${p.followers.toLocaleString()})`)
                .join(' | '),
            ...emotionKeys.reduce((acc, k) => ({ ...acc, [k]: formatPercent(c.emotionalProfile?.[k] ?? 0) }), {}),
        });
    });

    const buffer = await workbook.xlsx.writeBuffer();
    triggerDownload(
        new Blob([buffer], { type: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet' }),
        `${campaignName}-creators.xlsx`,
    );
}
