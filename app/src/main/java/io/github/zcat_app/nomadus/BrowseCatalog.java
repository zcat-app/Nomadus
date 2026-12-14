package io.github.zcat_app.nomadus;

import static io.github.zcat_app.nomadus.ReaderText.tr;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** The subjects and collection labels used by the approved Books & guides journey. */
final class BrowseCatalog {
    private BrowseCatalog() {}

    enum Shelf {
        GUIDES("Books & guides", "Cooking, repairs and learning", ""),
        COOKING("Cooking", "Recipes and kitchen skills", "cook|recipe|seasoned advice|food for"),
        REPAIR("Home repair", "Fix things around the house", "ifixit|home improvement|woodwork|mechanic|repair"),
        OUTDOORS("Water & outdoors", "Water, trails and camping",
            "water treatment|outdoor|knots|garden|prepper|survival|ready.gov"),
        LEARNING("Learning", "Books, courses and lessons", "wikiversity|libretexts|wikibooks|gutenberg|course|freecodecamp"),
        TECHNOLOGY("Technology", "Computing and electronics",
            "devdocs|robot|electronics|arduino|raspberry|programming|docs|javascript|computer|linux|radio"),
        OTHER("More reference books", "Other books and guides", ".*"),
        VIDEOS("Video collections", "Talks and how-to videos", ""),
        ALL("All collections", "Browse every collection in the library", "");

        final String title, description;
        final Pattern terms;

        Shelf(String title, String description, String terms) {
            this.title = title;
            this.description = description;
            this.terms = Pattern.compile(terms);
        }

        boolean isSubject() { return this != GUIDES && this != VIDEOS && this != ALL; }
    }

    static boolean hasGuide(Book book) { return subject(book) != null; }

    static Shelf subject(Book book) {
        if (book.wiki || book.health) return null;
        Shelf named = matchSubject(book.name + " " + book.title);
        if (named != null) return named;
        // Tags can admit a video-tagged guide that would otherwise be absent from Books & guides.
        return book.video ? matchSubject(book.tags) : Shelf.OTHER;
    }

    private static Shelf matchSubject(String identity) {
        String text = identity.toLowerCase(Locale.ROOT);
        for (Shelf shelf : Shelf.values()) {
            if (shelf.isSubject() && shelf != Shelf.OTHER && shelf.terms.matcher(text).find()) return shelf;
        }
        return null;
    }

    static String searchHint(Shelf shelf, Book book) {
        if (book == null) {
            if (shelf == Shelf.REPAIR) return tr("Try hinge");
            if (shelf == Shelf.LEARNING) return tr("Try water");
        } else {
            if ("urban-prepper_en_all".equals(book.name)) return tr("Try water");
            String archive = book.path.substring(book.path.lastIndexOf('/') + 1);
            if (archive.startsWith("ifixit_") || archive.startsWith("diy.stackexchange")) return tr("Try hinge");
            if (archive.startsWith("ted_mul_ted-ed") || archive.startsWith("wikiversity_")) return tr("Try water");
        }
        return tr("Search");
    }

    static List<Book> books(List<Book> catalog, Shelf shelf) {
        if (shelf == Shelf.ALL) return catalog;
        List<Book> books = new ArrayList<>();
        for (Book book : catalog) {
            if (shelf == Shelf.VIDEOS) {
                if (book.video) books.add(book);
                continue;
            }
            Shelf match = subject(book);
            if (match != null && (shelf == Shelf.GUIDES || shelf == match)) books.add(book);
        }
        return books;
    }

    static Book byId(List<Book> books, String id) {
        for (Book book : books) if (book.id.equals(id)) return book;
        return null;
    }

    static Book containing(List<Book> books, String path) {
        for (Book book : books) if (path.startsWith(book.path + "/")) return book;
        return null;
    }

    static String title(Book book) {
        switch (book.name) {
            case "ted_mul_ted-ed": return "TED-Ed";
            case "ted_mul_ted-conference": return "TED Talks";
            case "urban-prepper_en_all": return "Urban Prepper";
            default: return book.title;
        }
    }

    /** Short, distinct labels for the section list, filter and reader. */
    static String sourceTitle(Book book, List<Book> catalog) {
        String name = shortName(book);
        String date = archiveDate(book);
        boolean collision = false, sameDate = false;
        for (Book other : catalog) {
            if (other.id.equals(book.id) || !name.equalsIgnoreCase(shortName(other))) continue;
            // Where languages differ, the language line already distinguishes the editions.
            if (book.generalWikipedia() && other.generalWikipedia()
                    && !book.sourceLanguage().equals(other.sourceLanguage())) continue;
            if (book.path == null || book.path.equals(other.path)) return name + " · " + book.id;
            collision = true;
            sameDate |= date.equals(archiveDate(other));
        }
        if (!collision) return name;
        if (!date.isEmpty() && !sameDate) return name + " · " + date;
        return name + " · " + book.path.substring(book.path.lastIndexOf('/') + 1);
    }

    private static String shortName(Book book) {
        if (book.wikiMed()) return "WikiMed";
        if ("ifixit_en_all".equals(book.name)) return "iFixit";
        if (book.name.startsWith("canadian-prepper_") && book.summary.contains(":"))
            return "Canadian Prepper · " + book.summary.substring(0, book.summary.indexOf(':')).trim();
        if (book.name.startsWith("gutenberg_en_lcc-"))
            return book.title + " · LCC " + book.name.substring("gutenberg_en_lcc-".length()).toUpperCase(Locale.ROOT);
        if ("gutenberg_mul_all".equals(book.name)) return book.title;
        if ("wikibooks_en_all".equals(book.name)) {
            if (book.path.contains("_maxi_")) return book.title + " · " + tr("Full edition");
            if (book.path.contains("_nopic_")) return book.title + " · " + tr("Without pictures");
        }
        return title(book);
    }

    private static String archiveDate(Book book) {
        String archive = book.path == null ? "" : book.path;
        String date = archive.substring(archive.lastIndexOf('_') + 1);
        return date.matches("[0-9]{4}-[0-9]{2}[a-z]?") ? date : "";
    }

    static String sourceSubtitle(Book book) {
        String date = archiveDate(book);
        return book.sourceLanguage() + (date.isEmpty() ? "" : " · " + date);
    }

    static String summary(Book book) {
        switch (book.name) {
            case "ifixit_en_all": return tr("Step-by-step repair guides for everyday devices");
            case "diy.stackexchange.com_en_all": return tr("Questions and answers about home improvement");
            case "woodworking.stackexchange.com_en_all": return tr("Advice for woodworkers");
            case "mechanics.stackexchange.com_en_all": return tr("Vehicle repair and maintenance questions");
            case "zimgit-water_en": return tr("Water collection and purification");
            case "wikiversity_en_all": return tr("Open courses and learning resources");
            case "wikipedia_en_all": return tr("The offline encyclopedia");
            case "wikipedia_en_100": return tr("A selection of 100 Wikipedia articles");
            case "ted_mul_ted-ed": return tr("Short animated lessons");
            case "ted_mul_ted-conference": return tr("Talks from TED conferences");
            case "urban-prepper_en_all": return tr("Practical videos about emergency preparedness");
            default: return book.summary;
        }
    }

    static String scopeEdition(Book book, List<Book> catalog) {
        for (Book sibling : catalog) {
            if (!sibling.id.equals(book.id) && title(sibling).equalsIgnoreCase(title(book))) {
                return edition(book, catalog);
            }
        }
        return "";
    }

    static String edition(Book book, List<Book> catalog) {
        String edition = book.edition();
        boolean sameEdition = false, sameSummary = false;
        for (Book sibling : catalog) {
            if (sibling.id.equals(book.id) || !title(sibling).equalsIgnoreCase(title(book))
                || !sibling.edition().equals(edition)) continue;
            sameEdition = true;
            sameSummary |= summary(sibling).equals(summary(book));
        }
        if (!sameEdition) return edition;
        String distinction = !summary(book).isEmpty() && !sameSummary
            ? summary(book) : book.path.substring(book.path.lastIndexOf('/') + 1);
        return edition.isEmpty() ? distinction : distinction + " · " + edition;
    }

    static boolean matches(Book book, String needle) {
        return book.matches(needle) || title(book).toLowerCase(Locale.ROOT).contains(needle)
            || summary(book).toLowerCase(Locale.ROOT).contains(needle);
    }
}
