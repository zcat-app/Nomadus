package io.github.zcat_app.nomadus;

import java.util.Locale;

/** Interface text only. Source content, queries and persisted identifiers stay untouched. */
final class ReaderText {
    private static volatile ReaderLanguage selected = ReaderLanguage.ENGLISH;

    private ReaderText() {}

    static void select(String tag) { selected = ReaderLanguage.resolve(tag); }
    static ReaderLanguage selected() { return selected; }
    static String language() { return selected.tag; }
    static Locale locale() { return selected.locale; }

    /** Screen keys only. Never look up a title supplied by a source. */
    static String backToScreen(String screen) {
        String key = "Back to " + screen;
        return ReaderLanguage.ENGLISH.catalog.containsKey(key) ? tr(key) : format("Back to %1$s", tr(screen));
    }

    static String tr(String english) {
        return selected.catalog.getOrDefault(english, english);
    }

    static String format(String english, Object... args) {
        ReaderLanguage language = selected;
        return String.format(language.locale, language.catalog.getOrDefault(english, english), args);
    }

    static String number(long value) { return String.format(locale(), "%d", value); }

    enum Count {
        TRACKS, MATCHES, ITEMS, REMOVED, COLLECTIONS, SKIPPED, UNAVAILABLE, NOT_SEARCHED, STILL_UNAVAILABLE, MORE_RESULTS
    }

    static String quantity(Count key, int number) {
        ReaderLanguage language = selected;
        String template = language.quantities.get(key).get(language.category(number));
        return String.format(language.locale, template, number);
    }
}
