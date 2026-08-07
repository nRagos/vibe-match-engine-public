// every check lives here so the wizard steps stay about layout. null = fine, string = the complaint

// ===== step one, one function per field =====

export function validateCampaignName(value) {
    if (!(value ?? "").trim()) return "Campaign name is required.";
    return null;
}

export function validateBrand(value) {
    if (!(value ?? "").trim()) return "Brand is required.";
    return null;
}

export function validateDescription(value) {
    if ((value ?? "").length > 400) return "Description must be under 400 characters.";
    return null;
}

export function validateLaunchDate(value) {
    if (!value) return "Launch date is required.";
    // setHours(0,0,0,0) knocks today back to midnight so picking today still counts
    if (new Date(value) < new Date().setHours(0, 0, 0, 0)) return "Launch date must be today or in the future.";
    return null;
}

export function validatePlatforms(platforms) {
    if ((platforms ?? []).length === 0) return "Please select at least one channel.";
    return null;
}

// ===== keywords, the fussy one =====

// these become the campaign's content categories, so junk here is a filter that matches nobody.
// digit rule counts CHARACTERS not numbers - "top10" is two and fine, "abc123456" is six and bounced
const MAX_DIGITS = 5;
const MAX_KEYWORD_LENGTH = 40;
const MAX_KEYWORDS = 15;

export function validateKeywords(raw) {
    const text = (raw ?? "").trim();
    // keywords are optional - an empty box is a perfectly good answer
    if (!text) return null;

    // forgive one trailing comma, but keep the empties - those gaps ARE the bug we're hunting
    const segments = text.replace(/,\s*$/, "").split(",");

    for (const segment of segments) {
        const keyword = segment.trim();

        // R1 - "lifestyle,,vlog" or "lifestyle, ,vlog" leaves us holding nothing
        if (!keyword) {
            return "Looks like there's a double comma in there — keywords need something between them.";
        }

        // R2 - "!!!" and "---" are not keywords, they're keyboard noise
        if (!/[a-zA-Z0-9]/.test(keyword)) {
            return `"${keyword}" needs at least one letter or number.`;
        }

        // R3 - too many digits and it stopped being a keyword and became a phone number
        const digitCount = (keyword.match(/\d/g) ?? []).length;
        if (digitCount > MAX_DIGITS) {
            return `"${keyword}" has too many numbers — keep it under 6 digits.`;
        }

        // R4 - somebody pasted a whole sentence in
        if (keyword.length > MAX_KEYWORD_LENGTH) {
            return `Keywords should be short — "${keyword.slice(0, 20)}…" is too long.`;
        }
    }

    // R5 - counted after dedupe + lowercase, same normalising the DTO does at submit time
    const unique = new Set(segments.map(s => s.trim().toLowerCase()).filter(Boolean));
    if (unique.size > MAX_KEYWORDS) {
        return "That's a lot of keywords — try 15 or fewer so the filter stays useful.";
    }

    return null;
}

// ===== the composers the Next / Create buttons use =====

// { fieldName: message } for whatever failed. empty object means we're good to go
export function validateStepOne(formData) {
    const checks = {
        campaignName: validateCampaignName(formData.campaignName),
        brand:        validateBrand(formData.brand),
        description:  validateDescription(formData.description),
        keywords:     validateKeywords(formData.keywords),
        launchDate:   validateLaunchDate(formData.launchDate),
        platforms:    validatePlatforms(formData.platforms),
    };

    // strip out the nulls so "is this empty?" is the whole "are we good?" check
    return Object.fromEntries(Object.entries(checks).filter(([, message]) => message));
}

// handy for the single summary line at the bottom of the form - shows the first
// thing that's wrong, in the same order the fields appear on screen
export function firstError(fieldErrors) {
    const messages = Object.values(fieldErrors);
    return messages.length > 0 ? messages[0] : null;
}

/*OKAY here we go some validation
Need at least 4? sliders above zero
But they cant be within a 20 point range- its the same as having no preference? or is it????? more thought needed */
export function validateStepTwo(formData, sliderKeys) {
    const values = sliderKeys.map(key => formData[key]); //gives array of just the values of the sliders
    const nonZero = values.filter(v => v > 0); //filters out the 0s so we can only see which sliders have been affected

    if (nonZero.length < 4) return "Please set at least 4 vibe axes above zero.";

    const highest = Math.max(...nonZero); //I didnt know Math was a thing holy moly thats nice
    const lowest = Math.min(...nonZero);
    if (highest - lowest < 20) return "Your vibe axes are too similar — spread them out more.";

    return null;
}
