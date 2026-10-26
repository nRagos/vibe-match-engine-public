package com.vibematch.service.support;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Checks literal words, phrases, and Unicode boundaries without a database or provider.
 *
 * @author Gabriel Chetty
 */
class KeywordMatcherTest {
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "fashion | Fashion tips | true",
            "fashion | #FASHION! | true",
            "fashion | fashionable | false",
            "fashion | fashion_tips | false",
            "art | party outfits | false",
            "art | The art of styling | true",
            "skin care | Simple SKIN CARE tips | true",
            "skin care | skincare tips | false",
            "skin care | care for your skin | false",
            "café | A CAFÉ review | true",
            "café | décaféiné | false",
            "c++ | Learn C++ today | true",
            "c++ | Learn C today | false",
            "100% | 100% cotton | true",
            "a.b | aXb | false",
            "a.b | a.b | true",
            "a|a.*|true",
            "a.*|anything|false",
            "ＦＡＳＨＩＯＮ | fashion tips | true"
    })
    void matchesOnlyTheRequestedWordOrPhrase(String keyword, String text, boolean expected) {
        assertEquals(expected, new KeywordMatcher(List.of(keyword)).matches(text));
    }

    @Test
    void phrasesAcceptRepeatedWhitespaceAndLineBreaks() {
        assertTrue(new KeywordMatcher(List.of(" skin\tcare ")).matches("Daily SKIN\n\u00a0 CARE routine"));
    }

    @Test
    void multipleTermsMatchAnyAndIgnoreBlankOrDuplicateEntries() {
        var matcher = new KeywordMatcher(Arrays.asList(null, " ", "fashion", "FASHION", "travel"));
        assertTrue(matcher.matches("Travel diaries"));
        assertFalse(matcher.matches(null));
        assertFalse(matcher.matches("gaming"));
        assertTrue(new KeywordMatcher(Arrays.asList(null, " ")).isEmpty());
    }

    @Test
    void normalisationDoesNotDependOnTheServersDefaultLocale() {
        Locale original = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));
            assertTrue(new KeywordMatcher(List.of("FITNESS")).matches("fitness"));
        } finally {
            Locale.setDefault(original);
        }
    }
}
