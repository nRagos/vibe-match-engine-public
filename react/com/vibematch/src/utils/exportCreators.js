// matches the 12 vibe axes from StepTwo of the campaign builder
const EMOTION_KEYS = ["excitement","serenity","empowerment","playfulness","warmth","joy","anger","sadness","intensity","edginess","inspiration","seriousness"];

function triggerDownload(blob, filename) {
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = filename;
    a.click();
    URL.revokeObjectURL(url);
}

export function exportAsTxt(creators, campaignName = 'campaign') {
    const lines = creators.map(c => {
        const platforms = c.platforms
            .map(p => `  - ${p.name} ${p.handle} — ${p.followers.toLocaleString()} followers`)
            .join('\n');
        const emotions = EMOTION_KEYS
            .map(k => `  ${k.toUpperCase()}: ${c.emotionalProfile[k]}`)
            .join('\n');
        return [
            `CREATOR: ${c.name}`,
            `Age: ${c.age} | Gender: ${c.gender} | Country: ${c.country}`,
            `Vibe Match Score: ${c.vibeMatchScore}%`,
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
    const headers = [
        'Name', 'Age', 'Gender', 'Country', 'Vibe Match Score',
        'Platforms',
        ...EMOTION_KEYS.map(k => k.charAt(0).toUpperCase() + k.slice(1)),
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
            c.vibeMatchScore,
            `"${platforms}"`,
            ...EMOTION_KEYS.map(k => c.emotionalProfile[k]),
        ].join(',');
    });

    const csv = [headers.join(','), ...rows].join('\n');
    triggerDownload(new Blob([csv], { type: 'text/csv' }), `${campaignName}-creators.csv`);
}

export async function exportAsXlsx(creators, campaignName = 'campaign') {
    const ExcelJS = (await import('exceljs')).default;
    const workbook = new ExcelJS.Workbook();
    const sheet = workbook.addWorksheet('Creators');

    sheet.columns = [
        { header: 'Name',             key: 'name',           width: 20 },
        { header: 'Age',              key: 'age',            width: 8  },
        { header: 'Gender',           key: 'gender',         width: 14 },
        { header: 'Country',          key: 'country',        width: 14 },
        { header: 'Vibe Match Score', key: 'vibeMatchScore', width: 18 },
        { header: 'Platforms',        key: 'platforms',      width: 45 },
        ...EMOTION_KEYS.map(k => ({
            header: k.charAt(0).toUpperCase() + k.slice(1),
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
            vibeMatchScore: `${c.vibeMatchScore}%`,
            platforms: c.platforms
                .map(p => `${p.name} ${p.handle} (${p.followers.toLocaleString()})`)
                .join(' | '),
            ...EMOTION_KEYS.reduce((acc, k) => ({ ...acc, [k]: c.emotionalProfile[k] }), {}),
        });
    });

    const buffer = await workbook.xlsx.writeBuffer();
    triggerDownload(
        new Blob([buffer], { type: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet' }),
        `${campaignName}-creators.xlsx`,
    );
}
