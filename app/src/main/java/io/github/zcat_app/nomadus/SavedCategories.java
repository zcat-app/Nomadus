package io.github.zcat_app.nomadus;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Library shelf membership, independent of bookmark titles and translated source labels. */
final class SavedCategories {
    enum Category {
        WIKIPEDIA("Wikipedia"), GUIDES("Books & guides"), VIDEOS("Videos"),
        HEALTH("Health & medicine"), UNKNOWN("Uncategorized");

        final String label;
        Category(String label) { this.label = label; }
        int bit() { return 1 << ordinal(); }
    }

    private final Map<String, Integer> memberships = new HashMap<>();

    static SavedCategories from(List<Book> books) {
        SavedCategories result = new SavedCategories();
        for (Book book : books) {
            if (book.path == null) continue;
            int bits = 0;
            if (book.generalWikipedia()) bits |= Category.WIKIPEDIA.bit();
            if (BrowseCatalog.hasGuide(book)) bits |= Category.GUIDES.bit();
            if (book.video) bits |= Category.VIDEOS.bit();
            if (book.health) bits |= Category.HEALTH.bit();
            if (bits == 0) continue;
            // Article downloads and bookmarks share the same identity across Wikipedia updates.
            result.memberships.merge(WikiArchive.key(book.path + "/"), bits, (a, b) -> a | b);
            if (book.video && !book.id.isEmpty()) result.memberships.put(videoKey(book.id, book.path), bits);
        }
        return result;
    }

    private static String videoKey(String id, String path) { return id.length() + ":" + id + path; }

    int forPath(String path, String videoId) {
        int end = path.indexOf('/', "/content/".length());
        if (!path.startsWith("/content/") || end <= "/content/".length()) return Category.UNKNOWN.bit();
        String key = videoId == null ? WikiArchive.key(path.substring(0, end + 1))
            : videoKey(videoId, path.substring(0, end));
        return memberships.getOrDefault(key, Category.UNKNOWN.bit());
    }

    // Only the archive keys and flags are needed when the catalog cannot be reached.
    Set<String> snapshot() {
        Set<String> entries = new HashSet<>();
        memberships.forEach((key, bits) -> entries.add(bits + ":" + key));
        return entries;
    }

    static SavedCategories cached(Set<String> entries) {
        SavedCategories result = new SavedCategories();
        for (String entry : entries) {
            int split = entry.indexOf(':');
            if (split < 1) continue;
            try {
                int bits = Integer.parseInt(entry.substring(0, split));
                if (bits > 0 && bits < Category.UNKNOWN.bit()) result.memberships.put(entry.substring(split + 1), bits);
            } catch (NumberFormatException ignored) {
                // A damaged entry leaves just that source uncategorized.
            }
        }
        return result;
    }
}
