package io.github.zcat_app.nomadus;

import static io.github.zcat_app.nomadus.ReaderText.tr;

import java.io.Serializable;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.regex.Pattern;

/** One collection of the Kiwix catalog, with what a reader can find it by. No Android classes. */
final class Book implements Serializable {
    private static final long serialVersionUID = 1L;
    private static final Pattern MONTH = Pattern.compile("[0-9]{4}-(0[1-9]|1[0-2])");
    private static final Pattern CODE = Pattern.compile("[a-z]{2,3}");

    /** The catalog's id without {@code urn:uuid:}; Kiwix searches by it. */
    final String id;
    final String title, summary, name, language, tags;
    /** Where the collection's content starts, as {@code /content/<archive>}. */
    final String path;
    /** The catalog's update month, as {@code 2026-02}. */
    final String updated;
    final boolean wiki, health, video;

    Book(String id, String title, String summary, String name, String language, String tags, String path,
         String updated, boolean wiki, boolean health, boolean video) {
        this.id = id;
        this.title = title;
        this.summary = summary;
        this.name = name;
        this.language = language;
        this.tags = tags;
        this.path = path;
        this.updated = updated;
        this.wiki = wiki;
        this.health = health;
        this.video = video;
    }

    /** Whether a lowercase term occurs in what the reader can see for this collection. */
    boolean matches(String term) {
        return title.toLowerCase(Locale.ROOT).contains(term)
            || summary.toLowerCase(Locale.ROOT).contains(term)
            || edition().toLowerCase(Locale.ROOT).contains(term);
    }

    boolean wikipediaReader() { return wiki || wikiMed(); }

    boolean generalWikipedia() {
        return wiki && !health && !video && path != null && !id.isEmpty();
    }

    static List<Book> editions(List<Book> books) {
        List<Book> editions = new ArrayList<>();
        for (Book book : books) if (book.generalWikipedia()) editions.add(book);
        // Qualify only otherwise indistinguishable editions. Preserve immutable catalog records
        // for Library and use the exact same scoped name on cards, results and saved copies.
        List<Book> originals = new ArrayList<>(editions);
        for (int i = 0; i < originals.size(); i++) {
            Book book = originals.get(i);
            String archive = book.path.substring(book.path.lastIndexOf('/') + 1);
            String month = archive.substring(archive.lastIndexOf('_') + 1);
            String variant = month;
            boolean duplicate = false;
            for (Book other : originals) {
                if (book == other || !book.editionName().equals(other.editionName())) continue;
                duplicate = true;
                if (other.path.equals(book.path)) {
                    variant = book.id;
                    break;
                }
                if (other.path.endsWith("_" + month) || !month.matches("[0-9]{4}-[0-9]{2}"))
                    variant = archive;
            }
            if (duplicate) editions.set(i, new Book(book.id, book.title + " · " + variant,
                book.summary, book.name, book.language, book.tags, book.path, book.updated, true, false, false));
        }
        // Keep full editions together, followed by the smaller selection.
        editions.sort((a, b) -> Boolean.compare(a.selection(), b.selection()));
        return editions;
    }

    boolean selection() { return name.endsWith("_100") || title.equalsIgnoreCase("Wikipedia 100"); }

    String sourceLanguage() {
        if (language.contains(",")) return tr("Multiple languages");
        if ("ces".equals(language) || "cze".equals(language) || "cs".equals(language)) return tr("Czech");
        if ("en".equals(language)) return tr("English");
        return languageName(language);
    }

    boolean wikiMed() { return health && (name.endsWith("_medicine") || title.startsWith("WikiMed")); }

    int healthOrder() {
        if (wikiMed()) return 0;
        if (name.startsWith("nhs.")) return 1;
        if (name.startsWith("librepathology")) return 2;
        if (name.startsWith("wwwnc.cdc.")) return 3;
        if (name.startsWith("libretexts.")) return 4;
        if (name.startsWith("irp.")) return 5;
        return 6;
    }

    String sectionName() { return wikiMed() ? "WikiMed" : title; }

    String editionName() { return sectionName() + " · " + sourceLanguage(); }

    String searchTitle() { return generalWikipedia() && !selection() ? sourceLanguage() : sectionName(); }

    String searchSubtitle() {
        if (generalWikipedia() && !selection()) return title + " · " + editionKind();
        return selection() || wikiMed() ? sourceLanguage() + " · " + editionKind() : sourceLanguage();
    }

    String searchHint() {
        if (health) return tr("Try aspirin");
        if (selection()) return ReaderText.format("Try %1$s", "water");
        if ("ces".equals(language) || "cs".equals(language)) return tr("Try voda");
        if ("eng".equals(language) || "en".equals(language)) return tr("Try bottled water");
        return ReaderText.format("Search in %1$s", title);
    }

    String editionKind() {
        if (health) return tr("Medical encyclopedia");
        return tr(selection() ? "Selection of 100 articles" : "Full edition");
    }

    String feedKey() { return "books.id=" + id; }

    /** Language, picture variant and date, as the prototype lists them: "English · Full edition · Feb 2026". */
    String edition() {
        List<String> parts = new ArrayList<>();
        List<String> languages = new ArrayList<>();
        for (String code : language.split(",", -1)) if (!code.isEmpty()) languages.add(code);
        if (languages.size() > 1) parts.add(tr("Multiple languages"));
        else if (!languages.isEmpty()) parts.add(languageName(languages.get(0)));
        if (path.contains("_nopic_")) parts.add(tr("Without pictures"));
        else if (path.contains("_maxi_")) parts.add(tr("Full edition"));
        String month = month(updated);
        if (!month.isEmpty()) parts.add(month);
        return String.join(" · ", parts);
    }

    /** The medallion a row for this collection shows. */
    SearchSession.Icon icon() {
        return wiki ? SearchSession.Icon.WIKIPEDIA : video ? SearchSession.Icon.VIDEOS
            : health ? SearchSession.Icon.HEALTH : SearchSession.Icon.BOOK;
    }

    private static String languageName(String code) {
        if ("eng".equals(code)) return tr("English");
        if (!CODE.matcher(code).matches()) return code;
        String name = Locale.forLanguageTag(code).getDisplayLanguage(ReaderText.locale());
        return name.trim().isEmpty() ? code : name;
    }

    private static String month(String updated) {
        String date = updated.substring(0, Math.min(7, updated.length()));
        if (!MONTH.matcher(date).matches()) return date;
        try {
            TimeZone utc = TimeZone.getTimeZone("UTC");
            SimpleDateFormat parse = new SimpleDateFormat("yyyy-MM", Locale.ENGLISH);
            parse.setTimeZone(utc);
            Date parsed = parse.parse(date);
            SimpleDateFormat format = new SimpleDateFormat("MMM yyyy", ReaderText.locale());
            format.setTimeZone(utc);
            return format.format(parsed);
        } catch (ParseException odd) {
            return date;
        }
    }
}
