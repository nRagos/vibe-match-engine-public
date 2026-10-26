package com.vibematch.service.support;

import java.text.Normalizer;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Matches campaign words and phrases against saved metadata without provider calls.
 * <p>
 * Case and whitespace are normalised consistently for both sides. Unicode word
 * boundaries prevent short terms from matching inside unrelated words, while
 * quoting each term keeps punctuation literal rather than executable regex.
 * </p>
 *
 * @author Gabriel Chetty
 */
public final class KeywordMatcher {
    private static final Pattern WHITESPACE = Pattern.compile("[\\s\\p{Z}]+");
    private static final String WORD = "[\\p{L}\\p{M}\\p{N}_]";
    private final List<Pattern> patterns;

    public KeywordMatcher(Collection<String> keywords) {
        patterns = (keywords == null ? List.<String>of() : keywords).stream()
                .filter(Objects::nonNull)
                .map(KeywordMatcher::normalise)
                .filter(term -> !term.isEmpty())
                .distinct()
                .map(term -> Pattern.compile("(?<!" + WORD + ")" + Pattern.quote(term) + "(?!" + WORD + ")"))
                .toList();
    }

    public boolean isEmpty() {
        return patterns.isEmpty();
    }

    /** Each field is checked independently, so a phrase cannot span two unrelated fields. */
    public boolean matches(String text) {
        if (text == null || text.isBlank()) return false;
        String normalised = normalise(text);
        return patterns.stream().anyMatch(pattern -> pattern.matcher(normalised).find());
    }

    private static String normalise(String value) {
        return WHITESPACE.matcher(Normalizer.normalize(value, Normalizer.Form.NFKC))
                .replaceAll(" ").strip().toLowerCase(Locale.ROOT);
    }
}
