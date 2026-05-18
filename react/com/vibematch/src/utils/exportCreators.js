import { formatPercent, formatScore } from "./formatters";

function triggerDownload(blob, filename) {
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = filename;
    a.click();
    URL.revokeObjectURL(url);
}

function emotionEntries(creator) {
    return Object.entries(creator.emotionalProfile ?? {});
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
            `Age: ${c.age} | Gender: ${c.gender} | Country: ${c.country}`,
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
            c.age,
            `"${c.gender}"`,
            `"${c.country}"`,
            `"${formatScore(c.vibeMatchScore)}"`,
            `"${platforms}"`,
            ...emotionKeys.map(k => formatPercent(c.emotionalProfile?.[k] ?? 0)),
        ].join(',');
    });

    const csv = [headers.join(','), ...rows].join('\n');
    triggerDownload(new Blob([csv], { type: 'text/csv' }), `${campaignName}-creators.csv`);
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
            age: c.age,
            gender: c.gender,
            country: c.country,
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
