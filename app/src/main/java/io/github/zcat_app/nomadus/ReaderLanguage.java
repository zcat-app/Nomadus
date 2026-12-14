package io.github.zcat_app.nomadus;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import static io.github.zcat_app.nomadus.ReaderText.Count;

/** Only reviewed catalogs appear in Settings. Persist tags, never chooser indices. */
enum ReaderLanguage {
    ENGLISH("en", "English", Form.ONE, Form.OTHER),
    CZECH("cs", "Čeština", Form.ONE, Form.FEW, Form.OTHER) {
        @Override Form category(int n) {
            if (n == 1) return Form.ONE;
            return n >= 2 && n <= 4 ? Form.FEW : Form.OTHER;
        }
    },
    SPANISH("es", "Español", Form.ONE, Form.OTHER),
    GERMAN("de", "Deutsch", Form.ONE, Form.OTHER),
    FRENCH("fr", "Français", Form.ONE, Form.OTHER) {
        @Override Form category(int n) { return n <= 1 ? Form.ONE : Form.OTHER; }
    },
    RUSSIAN("ru", "Русский", Form.ONE, Form.FEW, Form.MANY) {
        @Override Form category(int n) {
            int lastTwo = n % 100;
            if (lastTwo >= 11 && lastTwo <= 14) return Form.MANY;
            int last = n % 10;
            if (last == 1) return Form.ONE;
            return last >= 2 && last <= 4 ? Form.FEW : Form.MANY;
        }
    },
    BRAZILIAN_PORTUGUESE("pt-BR", "Português (Brasil)", Form.ONE, Form.OTHER) {
        @Override Form category(int n) { return n <= 1 ? Form.ONE : Form.OTHER; }
    },
    THAI("th", "ไทย", Form.OTHER),
    JAPANESE("ja", "日本語", Form.OTHER),
    SIMPLIFIED_CHINESE("zh-Hans", "简体中文", Form.OTHER),
    KOREAN("ko", "한국어", Form.OTHER);

    // Cardinal forms for the nonnegative integer counts used by the reader.
    enum Form { ZERO, ONE, TWO, FEW, MANY, OTHER }
    Form category(int n) { return forms.length == 1 ? forms[0] : (n == 1 ? Form.ONE : Form.OTHER); }

    final String tag, name;
    final Locale locale;
    final Map<String, String> catalog = new HashMap<>();
    final Map<Count, Map<Form, String>> quantities = new EnumMap<>(Count.class);
    private final Form[] forms;

    ReaderLanguage(String tag, String name, Form... forms) {
        this.tag = tag;
        this.name = name;
        this.locale = Locale.forLanguageTag(tag);
        this.forms = forms;
    }

    static {
        ReaderCatalog.load();
        SpanishCatalog.load(SPANISH);
        GermanCatalog.load(GERMAN);
        FrenchCatalog.load(FRENCH);
        RussianCatalog.load(RUSSIAN);
        BrazilianPortugueseCatalog.load(BRAZILIAN_PORTUGUESE);
        ThaiCatalog.load(THAI);
        JapaneseCatalog.load(JAPANESE);
        SimplifiedChineseCatalog.load(SIMPLIFIED_CHINESE);
        KoreanCatalog.load(KOREAN);
    }

    static ReaderLanguage resolve(String tag) {
        for (ReaderLanguage language : values())
            if (language.tag.equalsIgnoreCase(tag)) return language;
        return ENGLISH;
    }

    static String[] names() {
        ReaderLanguage[] languages = values();
        String[] result = new String[languages.length];
        for (ReaderLanguage language : languages) result[language.ordinal()] = language.name;
        return result;
    }

    void message(String key, String translation) {
        if (catalog.put(key, translation) != null) throw new IllegalArgumentException("Duplicate: " + key);
    }

    void quantity(Count key, String... strings) {
        if (forms.length != strings.length) throw new IllegalArgumentException("Missing forms: " + key);
        Map<Form, String> byForm = new EnumMap<>(Form.class);
        for (int i = 0; i < forms.length; i++) byForm.put(forms[i], strings[i]);
        if (quantities.put(key, byForm) != null) throw new IllegalArgumentException("Duplicate: " + key);
    }
}
