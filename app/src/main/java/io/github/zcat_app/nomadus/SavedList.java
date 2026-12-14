package io.github.zcat_app.nomadus;

import io.github.zcat_app.nomadus.SavedCategories.Category;

import java.text.Collator;
import java.util.function.ToIntFunction;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Locale;

/** One view of the per-library stores. Never reorders the source lists. */
final class SavedList {
    enum Kind {
        ARTICLE("Articles", "Article"), VIDEO("Videos", "Video"), PLACE("Places", "Saved place"),
        MEDICINE("Medicine labels", "Medicine label");

        final String plural, label;
        Kind(String plural, String label) {
            this.plural = plural;
            this.label = label;
        }

        int bit() { return 1 << ordinal(); }
    }

    enum Availability {
        AVAILABLE("Available"), UNAVAILABLE("Unavailable"), REVIEW("Needs review");
        final String label;
        Availability(String label) { this.label = label; }
        int bit() { return 1 << ordinal(); }
    }

    enum Order {
        AZ("A–Z", "name, A to Z"), ZA("Z–A", "name, Z to A"),
        NEWEST("Newest", "save date, newest first"), OLDEST("Oldest", "save date, oldest first");

        final String label, description;
        Order(String label, String description) {
            this.label = label;
            this.description = description;
        }

        Order next() { return values()[(ordinal() + 1) % values().length]; }

        Comparator<Item> comparator() {
            if (this == AZ || this == ZA) {
                Collator names = Collator.getInstance(ReaderText.locale());
                names.setStrength(Collator.PRIMARY);
                Comparator<Item> alphabetical = (a, b) -> names.compare(a.title, b.title);
                return this == AZ ? alphabetical : alphabetical.reversed();
            }
            // Stable sort leaves all undated legacy records at the end in their original order.
            return (a, b) -> {
                if (a.savedAt == 0 || b.savedAt == 0) return Long.compare(b.savedAt, a.savedAt);
                return this == NEWEST ? Long.compare(b.savedAt, a.savedAt) : Long.compare(a.savedAt, b.savedAt);
            };
        }
    }

    static final class Item {
        final Kind kind;
        final String id, title, source;
        final long savedAt;
        final int index;
        final Availability availability;

        Item(Kind kind, String id, String title, String source, long savedAt, int index) {
            this(kind, id, title, source, savedAt, index, Availability.AVAILABLE);
        }

        Item(Kind kind, String id, String title, String source, long savedAt, int index, Availability availability) {
            this.availability = availability;
            this.kind = kind;
            this.id = kind == Kind.MEDICINE ? MedicineBookmarks.canonical(id) : id;
            this.title = title;
            this.source = source;
            this.savedAt = savedAt;
            this.index = index;
        }

        String key() { return "saved:" + kind + ":" + id; }
    }

    /** One row per article. The bookmark's original position and date belong to Undo,
     * even when the Downloads tab orders that row by the time the copy was made. */
    static final class Articles {
        private final Map<String, Item> bookmarks = new LinkedHashMap<>();
        private final Map<String, WikiArchive.Copy> copies = new LinkedHashMap<>();

        void addBookmark(Item item) { bookmarks.putIfAbsent(WikiArchive.key(item.id), item); }
        void addCopy(WikiArchive.Copy copy) { copies.put(WikiArchive.key(copy.path), copy); }
        Item bookmark(String path) { return bookmarks.get(WikiArchive.key(path)); }
        WikiArchive.Copy download(String path) { return copies.get(WikiArchive.key(path)); }

        WikiArchive.Copy download(String path, boolean exactEdition) {
            return ReadingPosition.displayCopy(path, download(path), exactEdition, false);
        }

        List<Item> rows(boolean downloads) {
            List<Item> items = new ArrayList<>();
            for (Item item : bookmarks.values()) {
                WikiArchive.Copy copy = download(item.id);
                if (!downloads) items.add(item);
                else if (copy != null)
                    items.add(new Item(Kind.ARTICLE, item.id, item.title, item.source, copy.savedAt, item.index));
            }
            for (WikiArchive.Copy copy : copies.values()) {
                if (bookmark(copy.path) == null)
                    items.add(new Item(Kind.ARTICLE, copy.path, copy.title, copy.source, copy.savedAt, -1));
            }
            return items;
        }
    }

    static int tabTypes(int mask, boolean downloads) {
        return downloads ? mask & (Kind.ARTICLE.bit() | Kind.VIDEO.bit()) : mask;
    }

    final List<Item> rows = new ArrayList<>();
    final int[] counts = new int[Kind.values().length];

    final int[] availabilityCounts = new int[Availability.values().length];
    final int[] categoryCounts = new int[Category.values().length];

    SavedList(List<Item> items, String query, int mask, Order order) {
        this(items, query, mask, order, 0, item -> Category.UNKNOWN.bit());
    }

    SavedList(List<Item> items, String query, int mask, Order order, int categories, ToIntFunction<Item> membership) {
        this(items, query, mask, order, categories, membership, 0);
    }

    SavedList(List<Item> items, String query, int mask, Order order, int categories, ToIntFunction<Item> membership,
              int availability) {
        String needle = query.trim().toLowerCase(Locale.ROOT);
        for (Item item : items) {
            if (!(item.title + " " + item.source).toLowerCase(Locale.ROOT).contains(needle)) continue;
            int bits = membership.applyAsInt(item);
            boolean typeMatch = mask == 0 || (mask & item.kind.bit()) != 0;
            boolean categoryMatch = categories == 0 || (bits & categories) != 0;
            if (typeMatch && categoryMatch) availabilityCounts[item.availability.ordinal()]++;
            if (availability != 0 && (availability & item.availability.bit()) == 0) continue;
            // Each count respects both other groups, never its own siblings.
            if (categoryMatch) counts[item.kind.ordinal()]++;
            if (typeMatch) {
                for (Category category : Category.values())
                    if ((bits & category.bit()) != 0) categoryCounts[category.ordinal()]++;
                if (categoryMatch) rows.add(item);
            }
        }
        rows.sort(order.comparator());
    }
}
