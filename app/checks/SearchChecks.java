package io.github.zcat_app.nomadus;

import io.github.zcat_app.nomadus.SavedCategories.Category;
import io.github.zcat_app.nomadus.SearchSession.Action;
import io.github.zcat_app.nomadus.SearchSession.Cursor;
import io.github.zcat_app.nomadus.SearchSession.Icon;
import io.github.zcat_app.nomadus.SearchSession.Page;
import io.github.zcat_app.nomadus.SearchSession.Pane;
import io.github.zcat_app.nomadus.SearchSession.Row;
import io.github.zcat_app.nomadus.SearchSession.Type;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Host checks for the plain-Java search logic. They cover what the prototype's search.js does with
 * pages: first-seen order, the raw-record cursor, look-ahead, a failed page keeping its offset, a
 * stale response, empty against unavailable, and collection matching. Run with checks/search-checks.sh.
 */
public class SearchChecks {
    private static int groups, assertions;

    public static void main(String[] args) throws Exception {
        pages();
        wikipediaEditions();
        sectionSearch();
        healthSearch();
        editionPresentation();
        mixedSearch();
        retainedLocalTypes();
        suggestionPunctuation();
        queuedBeforePause();
        mixedEmpty();
        globalRelevance();
        sourceOrder();
        publishedRowsStayInPlace();
        firstSeen();
        lookAhead();
        failedPage();
        multilingualSearch();
        restrictedCollectionRetry();
        restoredArticleWarnings();
        emptyAgainstUnavailable();
        staleResponse();
        pendingPaging();
        visibleList();
        localMatches();
        editionLine();
        savedState();
        mixedSaved();
        savedCategories();
        personalCollections();
        medicineBookmarks();
        relocatedMedicine();
        browseScope();
        interfaceLanguage();
        connectionRefresh();
        localizedMetadata();
        if (args.length > 0) live(URI.create(args[0]));
        System.out.println("PASS: " + assertions + " assertions in " + groups + " search check groups"
            + (args.length > 0 ? ", with one live read of " + args[0] : ""));
    }

    private static void interfaceLanguage() {
        ReaderText.select("en");
        Row source = SearchSession.articlePage(Collections.singletonList(
            new SearchSession.Hit("Saved", "/content/book/page", "Settings")), 0, 1).rows.get(0);
        Row unnamed = SearchSession.articlePage(Collections.singletonList(
            new SearchSession.Hit("", "/content/book/other", "")), 0, 1).rows.get(0);
        Row medicine = SearchSession.medicinePage(Collections.singletonList(
            new SearchSession.Label("1", "Search", "Library"))).rows.get(0);
        Row map = SearchSession.mapRows(Collections.singletonList(
            new Region("earth", "", new double[4], 0, true)), "world").get(0);
        ReaderText.select("cs");
        eq("cs", ReaderText.locale().getLanguage(), "selected reader locale");
        eq("Nastavení", ReaderText.tr("Settings"), "Settings menu");
        eq("Zpět k připojení", ReaderText.backToScreen("Connection"), "Connection Settings return");
        String outage = "Could not reach NOMAD. Check the address and connect to its Wi-Fi, then try again.";
        eq("K NOMADu se nelze připojit. Zkontrolujte adresu a připojení k jeho Wi-Fi a zkuste to znovu.",
            ReaderText.tr(outage), "connection error follows Settings language");
        eq("Jazyk rozhraní", ReaderText.tr("Interface language"), "language selector");
        eq("Další možnosti", ReaderText.tr("More options"), "overflow accessibility label");
        eq("Připojit", ReaderText.tr("Connect"), "connection action");
        eq("Uložené", ReaderText.tr("Saved"), "Saved screen");
        eq("2 položky.", ReaderText.quantity(ReaderText.Count.ITEMS, 2), "Czech few form");
        eq("Saved, Settings", source.localized().description(), "source fields matching UI keys stay untouched");
        eq("Článek", unnamed.localized().title, "reader fallback changes with language");
        eq("Search", medicine.localized().title, "brand name stays untouched");
        eq("Generický název · Library", medicine.localized().detail, "generic name stays untouched");
        eq("Přehled světa", map.localized().title, "map label follows language");
        eq("Offline mapa", ReaderText.tr("Offline map"), "WebView title follows language");
        eq("%1$s. Mapu posunete pomocí šipek.", ReaderText.tr("%1$s map. Use the arrow keys to pan."),
            "pan instructions follow language");
        eq("Stisknutím klávesy Enter použijete střed mapy.", ReaderText.tr("Press Enter to use the map center."),
            "pin keyboard instructions follow language");
        ReaderText.select("en");
        eq("World overview", map.localized().title, "map label restores English");
        eq("Back to Connection", ReaderText.backToScreen("Connection"), "connection return restores English");
        eq(outage, ReaderText.tr(outage), "connection error restores English");
        eq("Article", unnamed.localized().title, "fallback restores English");
        ReaderText.select("unknown");
        eq("en", ReaderText.language(), "unknown preference falls back to English");
        ok("reader language switches in place while preserving source data");
    }

    private static void connectionRefresh() throws Exception {
        LibraryRefresh<List<String>> refresh = new LibraryRefresh<>();
        URI server = NomadAddress.parse("http://nomad.local:8080");
        URI other = NomadAddress.parse("http://nomad.local:8080/other");
        List<String> healthy = Arrays.asList("Wikipedia", "Videos");
        refresh.publish(7, server, Collections.emptyList());
        refresh.publish(7, server, healthy);
        eq(null, refresh.take(8, server), "different task cannot consume discovery");
        eq(null, refresh.take(7, other), "different library on same host cannot consume discovery");
        eq(healthy, refresh.peek(7, server), "player sees recovery and leaves catalog available");
        eq(healthy, refresh.take(7, NomadAddress.parse("nomad.local/")), "same address receives newest catalog");
        eq(null, refresh.take(7, server), "later navigation cannot reinstall an old catalog");
        boolean rejected = false;
        try {
            NomadAddress.parse("http://");
        } catch (java.net.URISyntaxException invalid) {
            rejected = true;
        }
        check(rejected, "malformed address does not reach discovery");
        eq("Connect", ReaderText.tr("Connect"), "Connect remains the action after validation");
        ok("Settings reconnect hands fresh discovery through the player only to the same library");
    }

    private static void localizedMetadata() {
        Region world = new Region("earth", "", new double[4], 0, true);
        List<Region> available = Collections.singletonList(world);
        String stored = world.displayName();
        ReaderText.select("cs");
        eq("Přehled světa", Region.savedLabel(available, "earth", stored), "saved metadata uses live region");
        eq("Přehled světa", world.displayName(), "new saves use the current language");
        eq("World overview", Region.savedLabel(available, "missing", stored), "missing region preserves fallback");
        eq("Saved", Region.savedLabel(available, "custom", "Saved"), "fallback matching a UI key stays unchanged");
        eq("špendlík", ReaderText.tr("pin"), "pin coordinate action");
        eq("Zpět do knihovny", ReaderText.backToScreen("Library"), "Library destination is inflected");
        eq("Zpět do nastavení", ReaderText.backToScreen("Settings"), "Settings destination is inflected");
        SearchSession.ArticleFailures issues = new SearchSession.ArticleFailures();
        issues.restricted.add("first");
        eq("1 vícejazyčná sbírka přeskočena", issues.summary(), "singular warning");
        for (int count = 2; count <= 4; count++) {
            issues.restricted.add("book " + count);
            eq(count + " vícejazyčné sbírky přeskočeny", issues.summary(), "Czech few form");
        }
        issues.restricted.add("fifth");
        eq("5 vícejazyčných sbírek přeskočeno", issues.summary(), "Czech plural warning");
        issues.restricted.clear();
        issues.unavailable.addAll(Arrays.asList("one", "two"));
        eq("2 sbírky nedostupné", issues.summary(), "unavailable few form");
        issues.restricted.add("three");
        eq("3 neprohledané sbírky", issues.summary(), "combined few form");
        ReaderText.select("en");
        eq("World overview", Region.savedLabel(available, "earth", "Přehled světa"), "metadata restores English");
        eq("3 collections not searched", issues.summary(), "English count restored");
        ok("region fallback, pin, Czech navigation and collection quantities");
    }

    private static void medicineBookmarks() throws IOException {
        java.io.File directory = java.nio.file.Files.createTempDirectory("nomadus-label-checks").toFile();
        try {
            String server = "http://nomad.local:8080";
            MedicineBookmarks store = new MedicineBookmarks(directory, server);
            MedicineBookmarks.Entry first = new MedicineBookmarks.Entry("set-one", "149621", "Aspirin",
                "Allegiant Health", 10);
            MedicineBookmarks.Entry second = new MedicineBookmarks.Entry("set-two", "149989", "Aspirin",
                "NuCare Pharmceuticals,Inc.", 20);
            store.change(first, 0, true);
            store.change(second, 1, true);
            store.change(first, 1, true);
            store = new MedicineBookmarks(directory, server);
            eq(2, store.read().size(), "repeated save after restart is idempotent");
            eq(first.set, store.read().get(0).set, "a repeat cannot move an existing save");
            eq(second.manufacturer, store.find(second.set).manufacturer, "same title retains exact manufacturer");
            check(first.matches(first.row, first.set), "exact row and set remain readable");
            check(!first.matches(first.row, second.set) && !first.matches(second.row, first.set)
                && !first.matches(first.row, null), "stale row, changed set and missing set cannot substitute a label");
            MedicineBookmarks elsewhere = new MedicineBookmarks(directory, "http://nomad.local:9090");
            check(elsewhere.read().isEmpty(), "same host on a different port is a separate library");
            check(new MedicineBookmarks(directory, server).hasEntries() && !elsewhere.hasEntries(),
                "offline launch finds medicine bookmarks only for the saved server");
            elsewhere.change(second, 0, true);
            store.change(second, 1, false);
            check(store.find(second.set) == null && elsewhere.find(second.set) != null, "remove only in current library");
            store.change(second, 1, true);
            eq(second.savedAt, store.read().get(1).savedAt, "Undo keeps timestamp and position");
            store.change(first, 0, false);
            MedicineBookmarks.Entry newer = new MedicineBookmarks.Entry(first.set, "456", first.title, first.manufacturer, 55);
            store.change(newer, 0, true);
            store.change(first, 0, true);
            eq(newer.row, store.find(first.set).row, "Undo cannot overwrite a newer bookmark for the same set");
            boolean rejected = false;
            try {
                store.change(new MedicineBookmarks.Entry("", "3", "Unknown", "", 0), 0, true);
            } catch (IOException invalid) { rejected = true; }
            check(rejected && store.read().size() == 2, "saving requires a verified set");
            SavedList.Item legacy = new SavedList.Item(SavedList.Kind.ARTICLE, "set-one", "Aspirin", "Wikipedia", 0, 0);
            SavedList.Item a = new SavedList.Item(SavedList.Kind.MEDICINE, first.set, first.title,
                first.manufacturer, first.savedAt, 0);
            SavedList.Item b = new SavedList.Item(SavedList.Kind.MEDICINE, second.set, second.title,
                second.manufacturer, second.savedAt, 1);
            List<SavedList.Item> items = Arrays.asList(legacy, a, b);
            int medicine = SavedList.Kind.MEDICINE.bit();
            check(!a.key().equals(legacy.key()) && !a.key().equals(b.key()), "stable, type-specific return targets");
            SavedList filtered = new SavedList(items, "aspirin", medicine, SavedList.Order.NEWEST);
            eq(Arrays.asList(b, a), filtered.rows, "sort two same-name labels by save time");
            check(Arrays.equals(new int[]{1, 0, 0, 2}, filtered.counts), "saved label count independent of article mask");
            eq(Collections.singletonList(b), new SavedList(items, "nucare", 0, SavedList.Order.AZ).rows,
                "Saved finds an exact manufacturer by name");
            eq(SavedList.Kind.VIDEO.bit(), SavedList.tabTypes(medicine | SavedList.Kind.VIDEO.bit(), true),
                "medicine never contributes to Downloads");
            eq(0, SavedList.tabTypes(medicine, true), "Downloads never filtered by medicines");
            eq(medicine, SavedList.tabTypes(medicine, false), "All saved preserves the medicine filter");
            ok("library-specific medicine bookmarks, duplicate names, removal, Undo, stale IDs and Saved filters");
        } finally {
            java.io.File[] files = directory.listFiles();
            if (files != null) for (java.io.File file : files) java.nio.file.Files.deleteIfExists(file.toPath());
            java.nio.file.Files.deleteIfExists(directory.toPath());
        }
    }

    private static void relocatedMedicine() throws IOException {
        java.io.File directory = java.nio.file.Files.createTempDirectory("nomadus-relocated-label").toFile();
        try {
            String server = "http://nomad.local:8080";
            String lower = "88b54062-8b3d-4024-a957-62b3255184b9";
            String upper = lower.toUpperCase(java.util.Locale.ROOT);
            String distinct = "a0705f4f-55cb-214a-e053-2995a90aa680";
            MedicineBookmarks store = new MedicineBookmarks(directory, server);
            MedicineBookmarks.Entry original = new MedicineBookmarks.Entry(lower, "149621", "Aspirin", "Allegiant", 20);
            MedicineBookmarks.Entry same = new MedicineBookmarks.Entry(upper, original.row, original.title, original.manufacturer, 20);
            MedicineBookmarks.Entry other = new MedicineBookmarks.Entry(distinct, "149989", "Aspirin", "NuCare", 30);
            check(original.matches(original.row, upper) && same.matches(original.row, lower), "GUID case is not identity");
            check(!same.matches(other.row, upper) && !same.matches(original.row, distinct), "row and other set stay strict");
            store.change(original, 0, true);
            store.change(other, 1, true);
            store.change(same, 1, true);
            eq(2, store.read().size(), "case-only duplicate ignored");
            eq(lower, store.find(upper).set, "canonical set persisted and found via uppercase");
            eq(new SavedList.Item(SavedList.Kind.MEDICINE, upper, "A", "", 0, 0).key(),
                new SavedList.Item(SavedList.Kind.MEDICINE, lower, "A", "", 0, 0).key(), "case-independent Saved target");
            store.change(same, 0, false);
            check(store.find(lower) == null, "uppercase removal");
            store.change(same, 0, true);
            MedicineBookmarks.Entry updated = new MedicineBookmarks.Entry(upper, "201", "Aspirin", "Allegiant Health", 0);
            store.new Lookup("202").verified(updated);
            eq(original.row, store.find(lower).row, "wrong requested row does not move a bookmark");
            MedicineBookmarks elsewhere = new MedicineBookmarks(directory, "http://other.local");
            elsewhere.change(original, 0, true);
            MedicineBookmarks.Lookup late = store.new Lookup("202");
            store.new Lookup(updated.row).verified(updated);
            MedicineBookmarks.Entry moved = new MedicineBookmarks(directory, server).read().get(0);
            eq(updated.row, moved.row, "rediscovery relocates the bookmark in place across restart");
            eq(updated.manufacturer, moved.manufacturer, "manufacturer follows verified detail");
            eq(original.savedAt, moved.savedAt, "relocation keeps save timestamp");
            eq(other.row, store.find(distinct).row, "same title on a different set is untouched");
            eq(original.row, elsewhere.find(lower).row, "library scopes remain separate");
            late.verified(new MedicineBookmarks.Entry(lower, "202", "Aspirin", "Stale", 0));
            store.change(original, 0, true);
            eq(moved.row, store.find(upper).row, "late completion and older Undo cannot revert verified relocation");
            boolean stale = false;
            try { store.change(original, 0, false); } catch (IOException changed) { stale = true; }
            check(stale && store.find(upper) != null, "old reader cannot remove a newer row");
            MedicineBookmarks.Lookup removed = store.new Lookup(original.row);
            store.change(moved, 0, false);
            removed.verified(original);
            check(store.find(upper) == null, "late detail cannot resurrect a removed bookmark");
            store.change(moved, 0, true);
            eq(moved.row, store.read().get(0).row, "Undo preserves relocated row and position");
            MedicineBookmarks.Lookup replaced = store.new Lookup(original.row);
            store.change(moved, 0, false);
            store.change(new MedicineBookmarks.Entry(lower, moved.row, moved.title, moved.manufacturer, 60), 0, true);
            replaced.verified(original);
            eq(moved.row, store.find(lower).row, "old lookup cannot replace a new save at the same row");
            eq(60L, store.find(upper).savedAt, "new timestamp preserved");
            ok("case-insensitive label sets, exact rediscovery and stale reader protection");
        } finally {
            java.io.File[] files = directory.listFiles();
            if (files != null) for (java.io.File file : files) java.nio.file.Files.deleteIfExists(file.toPath());
            java.nio.file.Files.deleteIfExists(directory.toPath());
        }
    }

    private static void personalCollections() throws IOException {
        java.io.File directory = java.nio.file.Files.createTempDirectory("personal-collections").toFile();
        String server = "http://nomad.local:8080";
        try {
            BookmarkCollections draft = new BookmarkCollections(directory, server);
            check(draft.error(null, "   ") != null, "reject blank collection names");
            check(draft.error(null, "unFILED") != null && draft.error(null, "Nezařazené") != null,
                "reserve the automatic view across language changes");
            for (String space : Arrays.asList("\u00a0", "\u3000", "\ufeff", "\u202f", "\u2003", "\u2028")) {
                check(draft.error(null, space + " " + space) != null, "reject Unicode blank");
                check(draft.error(null, space + "Unfiled" + space) != null, "reserve padded Unfiled");
                check(draft.error(null, space + "Nezařazené" + space) != null, "reserve padded Czech Unfiled");
            }
            BookmarkCollections.Group trip = draft.create("\u00a0Výlety\u3000");
            BookmarkCollections.Group kit = draft.create("Kit");
            check(draft.error(kit, "\u3000vÝLETY\u00a0") != null
                && draft.error(null, "\ufeffKIT\u202f") != null, "reject padded duplicates on rename and create");
            check(draft.error(kit, "vÝLETY") != null && draft.error(trip, "výlety") == null,
                "duplicate name rejected except for same collection");
            List<SavedList.Item> items = new ArrayList<>();
            Map<String, String> keys = new HashMap<>();
            for (SavedList.Kind kind : SavedList.Kind.values()) {
                SavedList.Item item = new SavedList.Item(kind, "same", "Water", "Source", 10, 0);
                String key = BookmarkCollections.key(item, "10");
                check(draft.matches(BookmarkCollections.UNFILED, key), "new bookmark starts Unfiled");
                items.add(item);
                keys.put(item.key(), key);
                trip.members.add(key);
                check(!draft.matches(BookmarkCollections.UNFILED, key), "filed bookmark leaves Unfiled");
            }
            eq(4, trip.members.size(), "independent identities across four kinds");
            String first = keys.get(items.get(0).key());
            kit.members.add(first);
            SavedList.Item download = new SavedList.Item(SavedList.Kind.ARTICLE, "same", "Water", "Source", 22, -1);
            items.add(download);
            check(BookmarkCollections.key(download, "10") == null && !draft.matches(BookmarkCollections.UNFILED, null),
                "download-only rows never count as bookmarks");
            draft.save();
            BookmarkCollections reopened = new BookmarkCollections(directory, server);
            check(reopened.matches(trip.id, first) && reopened.matches(kit.id, first), "two memberships survive relaunch");
            check(new BookmarkCollections(directory, server + "1").groups.isEmpty(), "collections stay library-local");
            eq("Výlety", reopened.find(trip.id).name, "create persists trimmed Unicode name");
            reopened.find(trip.id).rename("\ufeffWeek\u00a0end\u3000");
            reopened.find(trip.id).members.remove(first);
            reopened.save();
            check(!reopened.matches(trip.id, first) && reopened.matches(kit.id, first), "single membership removal");
            reopened.find(trip.id).members.add(first);
            reopened.save();
            BookmarkCollections fresh = new BookmarkCollections(directory, server);
            eq("Week\u00a0end", fresh.find(trip.id).name, "rename trims ends, preserves interior and collection identity");
            check(fresh.matches(trip.id, first), "Undo restores membership");
            List<SavedList.Item> visible = fresh.scope(items, keys, trip.id);
            eq(4, visible.size(), "mixed scope excludes download-only rows");
            eq(1, new SavedList(visible, "water", SavedList.Kind.VIDEO.bit(), SavedList.Order.AZ,
                Category.UNKNOWN.bit(), item -> Category.UNKNOWN.bit()).rows.size(), "scope intersects query, type and category");
            SavedList.Item original = items.remove(0);
            eq(0, fresh.scope(items, keys, kit.id).size(), "global removal hides every membership");
            items.add(original);
            String restored = BookmarkCollections.key(original, "10");
            check(fresh.matches(trip.id, restored) && fresh.matches(kit.id, restored), "global Undo restores both joins");
            check(fresh.matches(BookmarkCollections.UNFILED, BookmarkCollections.key(original, "11")),
                "new save cannot inherit old memberships");
            fresh.groups.remove(fresh.find(trip.id));
            fresh.save();
            eq(3, fresh.scope(items, keys, BookmarkCollections.UNFILED).size(), "last membership deleted returns to Unfiled");
            eq(5, fresh.scope(items, keys, null).size(), "clear preserves bookmarks and downloads");
            boolean refused = false;
            try { draft.save(); } catch (IOException changed) { refused = true; }
            check(refused, "stale drafts cannot overwrite edits");
            // Model the rows SavedMapPlaces emits for a zoom change, Undo and a fresh save.
            SavedList.Item spot = new SavedList.Item(SavedList.Kind.PLACE, "uuid-1", "Brno", "CZ", 100, 0);
            SavedList.Item updated = new SavedList.Item(SavedList.Kind.PLACE, spot.id, "Brno", "CZ", 200, 0);
            String member = BookmarkCollections.key(spot, "100");
            BookmarkCollections.Group other = fresh.create("Other");
            fresh.find(kit.id).members.add(member);
            other.members.add(member);
            fresh.save();
            BookmarkCollections places = new BookmarkCollections(directory, server);
            String repeated = BookmarkCollections.key(updated, "200");
            keys.put(updated.key(), repeated);
            List<SavedList.Item> pins = new ArrayList<>();
            for (String id : Arrays.asList(kit.id, other.id)) {
                check(places.matches(id, repeated), "repeat save keeps place UUID membership despite changed timestamp");
                check(places.scope(pins, keys, id).isEmpty(), "removed place absent from each collection");
                pins.add(updated);
                eq(1, places.scope(pins, keys, id).size(), "restoring original place UUID restores each membership");
                pins.clear();
            }
            SavedList.Item replacement = new SavedList.Item(SavedList.Kind.PLACE, "uuid-2", "Brno", "CZ", 200, 0);
            check(places.matches(BookmarkCollections.UNFILED, BookmarkCollections.key(replacement, "200")),
                "fresh save after removal creates a different unfiled place even at the same timestamp");
            ok("personal collections, membership Undo, identity, persistence, scoped filters and automatic Unfiled");
        } finally {
            java.io.File[] files = directory.listFiles();
            if (files != null) for (java.io.File file : files) java.nio.file.Files.deleteIfExists(file.toPath());
            java.nio.file.Files.deleteIfExists(directory.toPath());
        }
    }

    private static void savedCategories() {
        Book prepper = new Book("p", "Urban Prepper", "", "urban-prepper_en_all", "eng", "",
            "/content/prepper", "", false, false, true);
        Book ted = new Book("t", "TED-Ed", "", "ted_mul_ted-ed", "eng", "",
            "/content/ted", "", false, false, true);
        Book wiki = new Book("w", "Wikipedia", "", "", "eng", "",
            "/content/wikipedia_en_all_2026-03", "", true, false, false);
        Book health = new Book("h", "WikiMed", "", "", "eng", "",
            "/content/wikimed", "", true, true, false);
        Book guide = new Book("g", "iFixit", "", "", "eng", "",
            "/content/ifixit", "", false, false, false);
        SavedCategories live = SavedCategories.from(Arrays.asList(prepper, ted, wiki, health, guide));
        int both = Category.GUIDES.bit() | Category.VIDEOS.bit();
        for (SavedCategories catalog : Arrays.asList(live, SavedCategories.cached(live.snapshot()))) {
            eq(both, catalog.forPath("/content/prepper/watch", "p"), "Urban Prepper belongs to two shelves");
            eq(Category.VIDEOS.bit(), catalog.forPath("/content/ted/watch", "t"), "TED is video only");
            eq(Category.UNKNOWN.bit(), catalog.forPath("/content/prepper/watch", "t"), "video archive mismatch");
            eq(Category.UNKNOWN.bit(), catalog.forPath("/content/ted2/watch", "t"), "archive path boundary");
            eq(Category.WIKIPEDIA.bit(), catalog.forPath("/content/wikipedia_en_all_2025-11/A/Well", null),
                "an older Wikipedia month is the same collection");
            eq(Category.HEALTH.bit(), catalog.forPath("/content/wikimed/A/Well", null), "health, not general Wikipedia");
            eq(Category.GUIDES.bit(), catalog.forPath("/content/ifixit/A/Wrench", null), "article in a guide");
            eq(Category.UNKNOWN.bit(), catalog.forPath("old", null), "missing archive metadata");
        }
        eq(Category.UNKNOWN.bit(), SavedCategories.cached(Collections.emptySet()).forPath("/content/ted/watch", "t"),
            "no cached catalog");
        eq(Category.UNKNOWN.bit(), SavedCategories.cached(Collections.singleton("bad:/content/ted/"))
            .forPath("/content/ted/watch", null), "damaged cache");
        SavedList.Item video = new SavedList.Item(SavedList.Kind.VIDEO, "p", "Water", "Urban Prepper", 2, 0);
        SavedList.Item talk = new SavedList.Item(SavedList.Kind.VIDEO, "t", "Talk", "TED", 1, 1);
        SavedList.Item repair = new SavedList.Item(SavedList.Kind.ARTICLE, "g", "Water pump", "iFixit", 3, 0);
        SavedList.Item place = new SavedList.Item(SavedList.Kind.PLACE, "p", "Waterworks", "Brno", 4, 0);
        List<SavedList.Item> items = new ArrayList<>(Arrays.asList(video, talk, repair, place));
        java.util.function.ToIntFunction<SavedList.Item> shelves = item -> item == video ? both
            : item == talk ? Category.VIDEOS.bit() : item == repair ? Category.GUIDES.bit() : Category.UNKNOWN.bit();
        int types = SavedList.Kind.ARTICLE.bit() | SavedList.Kind.VIDEO.bit();
        SavedList grouped = new SavedList(items, "", types, SavedList.Order.NEWEST, both, shelves);
        eq(Arrays.asList(repair, video, talk), grouped.rows, "overlap appears once in date order");
        check(Arrays.equals(new int[]{0, 2, 2, 0, 0}, grouped.categoryCounts), "category counts apply types");
        check(Arrays.equals(new int[]{1, 2, 0, 0}, grouped.counts), "type counts apply categories");
        SavedList scoped = new SavedList(items, " WATER ", SavedList.Kind.VIDEO.bit(), SavedList.Order.AZ,
            Category.GUIDES.bit(), shelves);
        eq(Collections.singletonList(video), scoped.rows, "both groups intersect the applied query");
        check(Arrays.equals(new int[]{1, 1, 0, 0}, scoped.counts), "unchecked type count stays available");
        check(Arrays.equals(new int[]{0, 1, 1, 0, 0}, scoped.categoryCounts), "unchecked category count stays available");
        eq(Collections.singletonList(place), new SavedList(items, "", 0, SavedList.Order.AZ,
            Category.UNKNOWN.bit(), shelves).rows, "uncategorized includes places");
        items.remove(video);
        check(new SavedList(items, "water", SavedList.Kind.VIDEO.bit(), SavedList.Order.AZ, both, shelves)
            .rows.isEmpty(), "removal empties scoped results");
        items.add(0, video);
        eq(grouped.rows, new SavedList(items, "", types, SavedList.Order.NEWEST, both, shelves).rows,
            "restored item has one position under the same filters");
        eq(4, new SavedList(items, "", 0, SavedList.Order.AZ, 0, shelves).rows.size(), "both groups cleared");
        ok("Saved source memberships, offline snapshot, category and type counts, removal and restoration");
    }

    private static void mixedSaved() {
        SavedList.Item legacy = new SavedList.Item(SavedList.Kind.ARTICLE, "same", "Well", "Wikipedia", 0, 0);
        SavedList.Item old = new SavedList.Item(SavedList.Kind.ARTICLE, "a", "Bucket", "Water tools", 1500, 1);
        SavedList.Item video = new SavedList.Item(SavedList.Kind.VIDEO, "same", "Water", "Film", 1000, 0);
        SavedList.Item recent = new SavedList.Item(SavedList.Kind.PLACE, "p", "Abbey", "Czechia", 2000, 0);
        SavedList.Item undated = new SavedList.Item(SavedList.Kind.PLACE, "q", "Lake", "Water district", 0, 1);
        List<SavedList.Item> items = Arrays.asList(legacy, old, video, recent, undated);
        check(!legacy.key().equals(video.key()), "same raw id in different stores is distinct");
        SavedList.Order order = SavedList.Order.AZ;
        eq(Arrays.asList(recent, old, undated, video, legacy), new SavedList(items, "", 0, order).rows, "A to Z");
        order = order.next();
        eq(Arrays.asList(legacy, video, undated, old, recent), new SavedList(items, "", 0, order).rows, "Z to A");
        order = order.next();
        eq(Arrays.asList(recent, old, video, legacy, undated), new SavedList(items, "", 0, order).rows, "newest first");
        order = order.next();
        eq(Arrays.asList(video, old, recent, legacy, undated), new SavedList(items, "", 0, order).rows, "oldest first");
        eq(SavedList.Order.AZ, order.next(), "fourth tap returns to name");
        int types = SavedList.Kind.ARTICLE.bit() | SavedList.Kind.PLACE.bit();
        SavedList filtered = new SavedList(items, " WaTer ", types, order);
        eq(Arrays.asList(old, undated), filtered.rows, "type union intersects title and source matches");
        check(Arrays.equals(new int[]{1, 1, 1, 0}, filtered.counts), "counts include matching unchecked types");
        check(new SavedList(items, "absent", 0, order).rows.isEmpty(), "empty search result");
        eq(legacy, items.get(0), "does not reorder source stores");
        ok("Saved mixed list sort cycle, stable legacy dates, counts and filters");
    }

    private static void check(boolean condition, String what) {
        assertions++;
        if (!condition) throw new AssertionError(what);
    }

    private static void eq(Object expected, Object actual, String what) {
        assertions++;
        if (!java.util.Objects.equals(expected, actual))
            throw new AssertionError(what + ": expected " + expected + " but was " + actual);
    }

    private static void ok(String name) {
        groups++;
        System.out.println("ok   " + name);
    }

    /** A source with a scripted answer for each offset it is asked for. */
    private static final class Scripted implements SearchSession.Feed {
        final String key, name;
        String catalogLanguage = "";
        boolean available = true;
        List<String> names = null;
        final Map<Integer, Object> pages = new HashMap<>();
        final List<Integer> asked = new ArrayList<>();

        Scripted(String key, String name) {
            this.key = key;
            this.name = name;
        }

        Scripted page(int offset, Page page) {
            pages.put(offset, page);
            return this;
        }

        Scripted fails(int offset) {
            pages.put(offset, new IOException("Unexpected HTTP 400"));
            return this;
        }

        Scripted language(String tag) {
            catalogLanguage = tag;
            return this;
        }

        Scripted holds(String... collections) {
            names = Arrays.asList(collections);
            return this;
        }

        public String key() { return key; }
        public String language() { return catalogLanguage; }
        public boolean available() { return available; }
        public List<String> names() { return names == null ? Collections.singletonList(name) : names; }

        public Page read(int offset) throws IOException {
            asked.add(offset);
            Object answer = pages.get(offset);
            if (answer instanceof IOException) throw (IOException) answer;
            return answer == null ? new Page(Collections.emptyList(), 0, false) : (Page) answer;
        }
    }

    /** A page of raw count {@code count} holding the given label IDs. */
    private static Page labels(int count, boolean more, int first, int ids) {
        List<Row> rows = new ArrayList<>();
        for (int i = 0; i < ids; i++) rows.add(new Row(String.valueOf(first + i), "Label " + (first + i), "Medicine label", "", Icon.HEALTH));
        return new Page(rows, count, more);
    }

    private static List<String> ids(List<Row> rows) {
        List<String> ids = new ArrayList<>();
        for (Row row : rows) ids.add(row.id);
        return ids;
    }

    private static SearchSession.Pane search(SearchSession session, Type type, SearchSession.Feed... feeds) {
        session.add(type, Arrays.asList(feeds), Collections.<Row>emptyList());
        return session.pane(type);
    }

    /** Runs one load to its end on the calling thread, through the real loader. */
    private static void run(SearchSession session, Pane pane, Action action) {
        AtomicInteger ended = new AtomicInteger();
        new SearchLoader(Runnable::run, Runnable::run).load(session, pane, action, (s, p, a, run) -> ended.incrementAndGet());
        check(ended.get() == 1, "a load reports once that it has ended");
    }

    private static void sectionSearch() {
        Book guide = book("fix", "iFixit", "", "eng", "/content/fix", "", false, true);
        Book outdoor = book("urban", "Urban Prepper", "", "eng", "/content/urban", "", false, true);
        Book learning = book("g", "Gutenberg", "", "eng,ces", "/content/g", "", false, false);
        List<Book> scope = Arrays.asList(guide, outdoor, learning);
        SearchSession broad = SearchSession.editions("water", scope, false, Collections.emptySet());
        broad.shelf = BrowseCatalog.Shelf.GUIDES;
        Scripted first = new Scripted(guide.feedKey(), guide.title).page(0, page(2, false, "a", "b"));
        Scripted second = new Scripted(outdoor.feedKey(), outdoor.title).page(0, page(2, false, "v", "w"));
        Scripted last = new Scripted(learning.feedKey(), learning.title);
        last.pages.put(0, new SearchSession.LanguageRestriction());
        Pane pane = search(broad, Type.ARTICLES, first, second, last);
        run(broad, pane, Action.INITIAL);
        eq(Arrays.asList("REPAIR", "OUTDOORS", "LEARNING"), broad.choices(), "guide subjects use shelf order");
        eq("(2)", broad.editionCount("OUTDOORS"), "loaded count for a whole subject");
        eq("(—)", broad.editionCount("LEARNING"), "an unsupported guide is not an empty guide");
        eq(Collections.singletonList("Gutenberg"), broad.unsupportedSources(), "unsupported source is disclosed");
        eq(Collections.emptyList(), broad.editionFailures(), "language restriction does not offer a futile retry");
        run(broad, pane, Action.MORE);
        eq(Arrays.asList("a", "v", "b", "w"), ids(broad.showing(pane)), "broader search paged");
        broad.checkEdition("OUTDOORS", true, SearchSession.Order.RELEVANCE);
        broad.checkEdition("REPAIR", true, SearchSession.Order.AZ);
        broad.checkEdition("REPAIR", false, SearchSession.Order.ZA);
        eq(SearchSession.Order.RELEVANCE, SearchSession.restore(broad.snapshot()).broaderOrder(),
            "a later sort and recreation cannot overwrite pre-selection order");
        check(broad.selectionChanged(), "a checked subject can be submitted as a narrower query");
        eq(Collections.emptyList(), broad.unsupportedSources(), "only current scope contributes warnings");
        eq(Arrays.asList("v", "w"), ids(broad.showing(pane)), "a subject excludes other guides");
        SearchSession narrow = SearchSession.editions("zz", scope, false, broad.editionSelection());
        narrow.shelf = broad.shelf;
        broad.revertSelection();
        narrow.previousSearch = broad.snapshot();
        Pane none = search(narrow, Type.ARTICLES, first, new Scripted(outdoor.feedKey(), outdoor.title), last);
        run(narrow, none, Action.INITIAL);
        eq("No matches. Try another search.", narrow.editionStatus(), "empty subject stays selected");
        check(narrow.editionChoice("OUTDOORS") && !narrow.selectionChanged(), "the selected empty subject is available");
        SearchSession restored = SearchSession.restore(narrow.snapshot());
        eq(Collections.singleton("OUTDOORS"), restored.editionSelection(), "restored subject");
        SearchSession original = SearchSession.restore(restored.previousSearch);
        eq(Arrays.asList("a", "v", "b", "w"), ids(original.showing(original.pane(Type.ARTICLES))),
            "Back after rotation restores all loaded results and original scope");
        eq(Collections.emptySet(), original.editionSelection(), "broader selection restored");
        Book ted = new Book("t", "TED ted-ed", "", "ted_mul_ted-ed", "eng,spa", "", "/content/ted", "", false, false, true);
        SearchSession videos = SearchSession.editions("cockroach", Arrays.asList(ted, outdoor), false, Collections.emptySet());
        videos.shelf = BrowseCatalog.Shelf.VIDEOS;
        Pane items = search(videos, Type.ARTICLES, new Scripted(ted.feedKey(), ted.title)
            .page(0, new Page(page(1, false, "beatbox").rows, 1, false, true)), second);
        run(videos, items, Action.INITIAL);
        eq(Collections.singletonList("TED-Ed"), videos.titlesOnly(items), "title lookup names the visible collection");
        videos.checkEdition(outdoor, true);
        eq(Collections.emptyList(), videos.titlesOnly(items), "title-only note scoped to checked sources");
        check(!SearchSession.videoItem(guide, "/content/fix/Guide/hinge")
            && SearchSession.videoItem(outdoor, "/content/urban/index/Water_Module"), "route by item path");
        ok("section subjects, empty selection, restored broader page and title coverage");
        sourceTitleCollision();
        duplicateSectionSources();
    }

    private static void sourceTitleCollision() {
        Book book = new Book("d", "Destination", "", "d", "eng", "", "/content/d", "", false, false, false);
        SearchSession all = SearchSession.editions("Water", Collections.singletonList(book), false, Collections.emptySet());
        all.shelf = BrowseCatalog.Shelf.ALL;
        Pane pane = search(all, Type.ARTICLES,
            new Scripted(book.feedKey(), book.title).page(0, page(1, false, book.path + "/Water")));
        run(all, pane, Action.INITIAL);
        ReaderText.select("cs");
        eq("Cílová knihovna", ReaderText.tr(book.title), "collision with the transfer dialog key");
        String label = all.filterLabel(book.feedKey());
        eq("Destination", label, "filter checkbox keeps the source title");
        eq("Destination (1)", ReaderText.format("%1$s %2$s", label, all.editionCount(book)),
            "filter accessibility uses the same source title");
        eq("Zpět – Destination", ReaderText.format("Back to %1$s", BrowseCatalog.sourceTitle(book, Collections.singletonList(book))),
            "Browse Back describes the verbatim source title");
        eq("Články", all.filterLabel(Type.ARTICLES), "reader-owned type is translated");
        eq("OK", ReaderText.tr("OK"), "Czech acknowledgement");
        ReaderText.select("en");
        eq("Destination", all.filterLabel(book.feedKey()), "source title after switching back");
        eq("Articles", all.filterLabel(Type.ARTICLES), "English type restored");
        ok("filter source titles that collide with dialog text");
    }

    private static void duplicateSectionSources() {
        Book older = book("one", "Wikipedia", "", "eng", "/content/wikipedia_en_all_maxi_2026-03", "", true, false);
        Book newer = book("two", "Wikipedia", "", "eng", "/content/wikipedia_en_all_maxi_2026-10", "", true, false);
        Book sameMonth = book("three", "Wikipedia", "", "eng", "/content/wikipedia_en_all_nopic_2026-10", "", true, false);
        List<Book> catalog = Arrays.asList(older, newer, sameMonth);
        SearchSession all = SearchSession.editions("Water", catalog, false, Collections.emptySet());
        all.shelf = BrowseCatalog.Shelf.ALL;
        check(all.sourceName(older).contains("2026-03"), "two full editions show distinct dates");
        check(!all.choiceName(newer.feedKey()).equals(all.choiceName(sameMonth.feedKey())), "same month variants differ");
        check(!all.sourceName(newer).equals(all.sourceName(older)), "same-language article sources differ");
        Scripted first = new Scripted(older.feedKey(), older.title).page(0, page(1, false, older.path + "/Water"));
        Scripted second = new Scripted(newer.feedKey(), newer.title).page(0, page(1, false, newer.path + "/Water"));
        Pane pane = search(all, Type.ARTICLES, first, second, new Scripted(sameMonth.feedKey(), sameMonth.title));
        run(all, pane, Action.INITIAL);
        all.checkEdition(newer.feedKey(), true, SearchSession.Order.ZA);
        SearchSession restored = SearchSession.restore(all.snapshot());
        eq(SearchSession.Order.ZA, restored.broaderOrder(), "retain original reverse sort across rotation");
        eq(Collections.singletonList(newer.path + "/Water"), ids(restored.showing(restored.pane(Type.ARTICLES))),
            "same-name source selected by UUID, not display name");
        Book a = new Book("a", "Wikibooks", "", "wikibooks_en_all", "eng", "",
            "/content/wikibooks_en_all_maxi_2026-05", "", false, false, false);
        Book b = new Book("b", "Wikibooks", "", "wikibooks_en_all", "eng", "",
            "/content/wikibooks_en_all_maxi_2026-10", "", false, false, false);
        eq("Wikibooks · Full edition", BrowseCatalog.sourceTitle(a, Collections.singletonList(a)), "short unique name");
        check(!BrowseCatalog.sourceTitle(a, Arrays.asList(a, b)).equals(BrowseCatalog.sourceTitle(b, Arrays.asList(a, b))),
            "same Wikibooks variant distinguished after aliasing");
        ok("All collections duplicate source identity, scoped selection and pre-selection sort");
    }

    private static void healthSearch() {
        Book med = new Book("med", "WikiMed", "", "wikipedia_en_medicine",
            "eng", "", "/content/med", "", false, true, false);
        SearchSession health = SearchSession.editions("aspirin", Collections.singletonList(med), false, Collections.emptySet());
        health.sectionLabels = true;
        Scripted guide = new Scripted(med.feedKey(), med.title).fails(0);
        Scripted labels = new Scripted("labels", "Medicine labels").fails(0);
        Pane pane = search(health, Type.ARTICLES, guide, labels);
        run(health, pane, Action.INITIAL);
        eq(Arrays.asList(med.feedKey(), "labels"), health.choices(), "Health places labels after WikiMed");
        eq("WikiMed", health.choiceName(med.feedKey()), "Health choice uses the short source name");
        eq("Couldn’t search this section.", health.editionStatus(), "total outage is not empty");
        labels.page(0, SearchSession.medicinePage(Collections.singletonList(
            new SearchSession.Label("10", "Excedrin", "aspirin"))));
        run(health, pane, Action.RETRY);
        eq("Unavailable: WikiMed · English", health.editionStatus(), "partial outage keeps labels");
        eq("", health.showing(pane).get(0).note, "group metadata cannot supply an exact manufacturer");
        eq("10", health.showing(pane).get(0).medicine.id, "exact ID available for manufacturer lookup");
        guide.page(0, page(1, false, "/content/med/Aspirin"));
        run(health, pane, Action.RETRY);
        eq(Arrays.asList("10", "/content/med/Aspirin"), ids(health.showing(pane)), "retry retains published row");
        eq(Arrays.asList(0, 0), labels.asked, "no repeat request to healthy source");
        health.checkEdition("labels", true);
        SearchSession copy = SearchSession.restore(health.snapshot());
        copy.reconnect(Arrays.asList(guide, labels), null);
        eq("10", copy.mixed(0, SearchSession.Order.ZA).get(0).row.medicine.id, "label identity after sorting and restoration");
        SearchSession only = SearchSession.editions("aspirin", Collections.emptyList(), false, Collections.emptySet());
        only.sectionLabels = true;
        Pane sole = search(only, Type.ARTICLES, labels);
        run(only, sole, Action.INITIAL);
        check(!only.showEditionFilter() && only.showing(sole).size() == 1, "label-only installation");
        ok("mixed and label-only Health searches, total and partial outage, scoped retry and reader identity");
    }

    private static void wikipediaEditions() {
        Book en = book("en", "Wikipedia", "", "eng", "/content/en", "", true, false);
        Book cs = book("cs", "Wikipedie", "", "ces", "/content/cs", "", true, false);
        Book small = book("100", "Wikipedia 100", "", "eng", "/content/100", "", true, false);
        Book med = new Book("med", "WikiMed Medical Encyclopedia", "", "wikipedia_en_medicine",
            "eng", "", "/content/med", "", true, true, false);
        eq(Collections.emptyList(), Book.editions(Collections.singletonList(med)), "WikiMed belongs in Health");
        eq(Collections.singletonList(cs), Book.editions(Arrays.asList(cs, med)), "one general edition");
        List<Book> scope = Book.editions(Arrays.asList(small, en, med, cs));
        eq(Arrays.asList(en, cs, small), scope, "full editions first, even with the same language");
        eq("Selection of 100 articles", small.editionKind(), "100 describes content rather than illustrations");
        ReaderText.select("cs");
        eq("Wikipedia · Angličtina", en.editionName(), "source identity survives a language change");
        eq("Wikipedie · Čeština", cs.editionName(), "Czech edition translated independently");
        ReaderText.select("en");

        SearchSession session = SearchSession.editions("water", scope, false, Collections.emptySet());
        eq(3, session.articleGroups().size(), "one request per installed archive");
        Scripted first = new Scripted(en.feedKey(), en.title).page(0, page(3, true, "e1", "e2", "e3"))
            .page(3, page(1, false, "e4"));
        Scripted second = new Scripted(cs.feedKey(), cs.title).fails(0);
        Scripted third = new Scripted(small.feedKey(), small.title).page(0, page(2, false, "s1", "s2"));
        Pane pane = search(session, Type.ARTICLES, first, second, third);
        run(session, pane, Action.INITIAL);
        eq(Arrays.asList("e1", "s1", "e2"), ids(session.showing(pane)), "mixed edition relevance");
        eq("(—)", session.editionCount(cs), "failure distinct from zero");
        eq("(3+)", session.editionCount(en), "count of loaded records");
        session.checkEdition(en, true);
        eq(Collections.emptyList(), session.editionFailures(), "unselected outage does not block a healthy edition");
        run(session, pane, Action.MORE);
        eq(Arrays.asList("e1", "e2", "e3", "e4"), ids(session.showing(pane)), "paging in a selected source");
        session.checkEdition(cs, true);
        session.checkEdition(en, false);
        eq("Unavailable: Wikipedie · Czech", session.editionStatus(), "failed filter remains selected");
        second.page(0, page(1, false, "c1"));
        run(session, pane, Action.RETRY);
        eq(Collections.singletonList("c1"), ids(session.showing(pane)), "retry preserves checked edition");
        eq(Collections.singletonList(0), third.asked, "no unrelated retries");
        session.select(Type.ARTICLES, "c1");
        SearchSession restored = SearchSession.restore(session.snapshot());
        restored.reconnect(Arrays.asList(first, second, third), null);
        eq(session.editionSelection(), restored.editionSelection(), "restored edition choice");
        eq("c1", restored.selectedRow(), "restored article identity");
        restored.checkEdition(restored.articleScope().get(1), false);
        eq(Arrays.asList("e1", "c1", "s1"), ids(restored.showing(restored.visible())),
            "clearing all selections returns the first batch from all editions");
        run(restored, restored.visible(), Action.MORE);
        eq(Arrays.asList("e1", "c1", "s1", "e2", "s2", "e3"), ids(restored.showing(restored.visible())),
            "the rest of the fetched rows are still available");
        SearchSession empty = SearchSession.editions("other", scope, false, session.editionSelection());
        Pane none = search(empty, Type.ARTICLES, first, new Scripted(cs.feedKey(), cs.title), third);
        run(empty, none, Action.INITIAL);
        eq("No matches. Try another search.", empty.editionStatus(), "an empty filter never broadens");
        eq("(0)", empty.editionCount(cs), "successful empty count");

        SearchSession direct = SearchSession.editions("voda", Collections.singletonList(cs), true, Collections.emptySet());
        second.pages.put(0, new SearchSession.EditionRemoved());
        Pane one = search(direct, Type.ARTICLES, second);
        run(direct, one, Action.INITIAL);
        eq("This edition is no longer available.", direct.editionStatus(), "confirmed removal");
        second.page(0, page(1, false, "c1"));
        run(direct, one, Action.RETRY);
        check(!direct.removed(cs), "retry can recover the same archive");
        SearchSession identical = SearchSession.editions("same", Arrays.asList(en, small), false, Collections.emptySet());
        Page full = SearchSession.articlePage(Collections.singletonList(new SearchSession.Hit("Same", "/content/en/Same", "Wikipedia")), 0, 1);
        Page limited = SearchSession.articlePage(Collections.singletonList(new SearchSession.Hit("Same", "/content/100/Same", "Wikipedia 100")), 0, 1);
        Pane repeated = search(identical, Type.ARTICLES, first.page(0, full), third.page(0, limited));
        run(identical, repeated, Action.INITIAL);
        eq(Arrays.asList("/content/en/Same", "/content/100/Same"), ids(identical.showing(repeated)),
            "identical article titles keep distinct archive identities");
        ok("Wikipedia editions, source filters, paging, restoration, empty results and removal");
    }

    private static void editionPresentation() {
        Book full = book("full", "Wikipedia", "", "eng", "/content/wikipedia_en_all_maxi_2026-02", "", true, false);
        Book plain = book("plain", "Wikipedia", "", "eng", "/content/wikipedia_en_all_nopic_2026-01", "", true, false);
        List<Book> scope = Book.editions(Arrays.asList(full, plain));
        Book first = scope.get(0), second = scope.get(1);
        check(!first.sectionName().equals(second.sectionName()), "same title/language: unique shelf rows");
        check(!first.editionName().equals(second.editionName()), "unique choices and hit subtitles");
        check(!first.searchSubtitle().equals(second.searchSubtitle()), "unique direct search subtitles");
        eq("Wikipedia", full.title, "catalog title unaffected");
        eq("full", first.id, "same identity");
        eq(full.path, first.path, "same archive");
        Book sameMonth = book("other", "Wikipedia", "", "eng", "/content/wikipedia_en_all_nopic_2026-02", "", true, false);
        List<Book> variants = Book.editions(Arrays.asList(full, sameMonth));
        check(!variants.get(0).editionName().equals(variants.get(1).editionName()), "same month variants");
        Book med = new Book("med", "WikiMed Medical Encyclopedia", "", "wikipedia_en_medicine",
            "eng", "", "/content/wikipedia_en_medicine_maxi_2026-10", "", false, true, false);
        check(med.wikipediaReader() && !med.generalWikipedia(), "WikiMed reader actions, Health scope");
        check(!new Book("guide", "Medical Library", "", "zimgit-medicine_en", "eng", "",
            "/content/guide", "", false, true, false).wikipediaReader(), "ordinary health guides unaffected");

        List<SearchSession.Hit> hits = new ArrayList<>();
        for (String title : Arrays.asList("Lake", "Ocean", "Stream", "Bivalvia", "Water", "Aqua"))
            hits.add(new SearchSession.Hit(title, full.path + "/" + title, full.title));
        Scripted a = new Scripted(first.feedKey(), first.title).page(0, SearchSession.articlePage(hits, 0, hits.size()));
        Scripted b = new Scripted(second.feedKey(), second.title);
        SearchSession session = SearchSession.editions("water", scope, false, Collections.emptySet());
        Pane pane = search(session, Type.ARTICLES, a, b);
        run(session, pane, Action.INITIAL);
        check(!session.showEditionFilter() && session.editionChoice(first) && !session.editionChoice(second),
            "hide Filter with one answering edition and a successful zero");
        List<SearchSession.Match> sorted = session.mixed(0, SearchSession.Order.AZ);
        eq(3, sorted.size(), "first batch of sorted titles");
        eq(full.path + "/Aqua", sorted.get(0).row.id, "alphabetic first hit outside the relevance batch");
        eq(full.path + "/Bivalvia", sorted.get(1).row.id, "second alphabetic hit");
        eq(full.path + "/Water", session.mixed(0, SearchSession.Order.ZA).get(0).row.id, "reverse order");
        eq(full.path + "/Lake", session.mixed(0, SearchSession.Order.RELEVANCE).get(0).row.id,
            "sort does not mutate relevance");
        run(session, pane, Action.MORE);
        eq(6, session.mixed(0, SearchSession.Order.AZ).size(), "second sorted batch");
        session.checkEdition(first, true);
        eq(3, session.mixed(0, SearchSession.Order.AZ).size(), "filter resets visible batch");
        check(session.showEditionFilter(), "selected source stays clearable");
        session.checkEdition(second, true);
        check(session.editionChoice(second), "selected zero stays clearable");

        SearchSession repeated = SearchSession.editions("lake", scope, false, Collections.emptySet());
        b.page(0, SearchSession.articlePage(Collections.singletonList(
            new SearchSession.Hit("Lake", plain.path + "/Lake", plain.title)), 0, 1));
        Pane mixed = search(repeated, Type.ARTICLES, a, b);
        run(repeated, mixed, Action.INITIAL);
        List<SearchSession.Match> rows = repeated.mixed(0, SearchSession.Order.RELEVANCE);
        eq(rows.get(0).row.title, rows.get(1).row.title, "same title in both archives");
        check(!BrowseCatalog.containing(repeated.articleScope(), rows.get(0).row.id).editionName().equals(
            BrowseCatalog.containing(repeated.articleScope(), rows.get(1).row.id).editionName()), "same-title hits are distinct");
        run(repeated, mixed, Action.MORE);
        repeated.checkEdition(first, true);
        eq(3, repeated.showing(mixed).size(), "visible batch reset on actual multi-edition filter");
        eq(6, repeated.pane(Type.ARTICLES).rows.size(), "previously loaded titles retained");
        SearchSession offline = SearchSession.editions("lake", scope, false, Collections.emptySet());
        Pane partial = search(offline, Type.ARTICLES, a, b.fails(0));
        run(offline, partial, Action.INITIAL);
        check(offline.showEditionFilter() && offline.editionChoice(second), "unavailable edition remains filterable");
        ok("edition identity, sorted item IDs, batch reset, available choices and WikiMed actions");
    }

    private static void liveWikipedia(URI kiwix, List<Book> books) throws Exception {
        List<Book> scope = new ArrayList<>();
        List<Scripted> feeds = new ArrayList<>();
        List<String> expected = new ArrayList<>();
        for (Book book : books) {
            if (!book.name.matches("wikipedia_(en_all|cs_all|en_100)")) continue;
            Page page = livePage(kiwix, book, "water", 0, false);
            check(!page.rows.isEmpty(), "water matches " + book.title);
            for (Row row : page.rows) check(row.id.startsWith(book.path + "/"), "scoped archive path");
            expected.add(page.rows.get(0).id);
            scope.add(book);
            feeds.add(new Scripted(book.feedKey(), book.title).page(0, page));
            String term = book.name.contains("_cs_") ? "voda" : book.selection() ? "water" : "bottled water";
            String title = book.name.contains("_cs_") ? "Voda" : book.selection() ? "Precipitation" : "Bottled water";
            Page direct = livePage(kiwix, book, term, 0, false);
            Row hit = direct.rows.stream().filter(row -> row.title.equals(title)).findFirst().orElseThrow(AssertionError::new);
            HttpURLConnection reader = (HttpURLConnection) NomadAddress.endpoint(kiwix, hit.id).toURL().openConnection();
            try { eq(200, reader.getResponseCode(), "read " + hit.id); }
            finally { reader.disconnect(); }
        }
        if (scope.isEmpty()) return;
        SearchSession session = SearchSession.editions("water", scope, false, Collections.emptySet());
        Pane pane = search(session, Type.ARTICLES, feeds.toArray(new Scripted[0]));
        run(session, pane, Action.INITIAL);
        eq(expected, ids(session.showing(pane)).subList(0, expected.size()),
            "first mixed hits match the individual edition searches");
        List<String> allTitles = new ArrayList<>();
        for (Scripted feed : feeds) for (Row row : ((Page) feed.pages.get(0)).rows) allTitles.add(row.title);
        java.text.Collator names = java.text.Collator.getInstance(ReaderText.locale());
        names.setStrength(java.text.Collator.PRIMARY);
        allTitles.sort(names);
        eq(allTitles.get(0), session.mixed(0, SearchSession.Order.AZ).get(0).row.title, "live sort across all fetched titles");
        ok("live water across " + scope.size() + " installed reference editions and direct article links");
    }

    private static void retainedLocalTypes() {
        List<Book> books = Collections.singletonList(book("ted", "TED ted-ed", "", "mul", "/content/ted", "", false, true));
        List<Region> regions = Collections.singletonList(new Region("earth", "", new double[4], 0, true));
        for (Type type : Arrays.asList(Type.MAPS, Type.COLLECTIONS)) {
            int mask = 1 << type.ordinal();
            String query = type == Type.MAPS ? "World" : "TED-Ed";
            SearchSession first = new SearchSession(query);
            first.addLocalMatches(books, regions, 0);
            eq("(1)", first.countLabel(first.pane(type)), "local source initially matches");
            SearchSession next = new SearchSession("cockroach");
            next.add(Type.ARTICLES, Collections.emptyList(), page(1, false, "Cockroach").rows);
            next.addLocalMatches(books, regions, mask);
            eq(2, next.panes().size(), "only checked local type survives empty lookup");
            eq("(0)", next.countLabel(next.pane(type)), "local lookup completed with zero hits");
            eq("No matches. Try another search.", next.mixedStatus(mask), "checked local lookup is available");
            check(next.mixed(mask, SearchSession.Order.RELEVANCE).isEmpty(), "other hits stay hidden");
            eq(1, next.mixed(0, SearchSession.Order.RELEVANCE).size(), "clearing reveals other hits");
            SearchSession restored = SearchSession.restore(next.snapshot());
            eq("(0)", restored.countLabel(restored.pane(type)), "local count survives restore before reconnect");
            SearchSession again = new SearchSession(query);
            again.addLocalMatches(books, regions, mask);
            eq(1, again.mixed(mask, SearchSession.Order.RELEVANCE).size(), "next matching query works under the same mask");
        }
        SearchSession defaults = new SearchSession("cockroach");
        defaults.addLocalMatches(books, regions, 0);
        check(defaults.panes().isEmpty(), "default query has no empty local choices");
        ok("checked Maps and Collections survive a replacement query without widening search");
    }

    private static void suggestionPunctuation() {
        Book book = new Book("ted", "TED ted-ed", "", "ted_mul_ted-ed", "mul", "", "/content/ted", "", false, false, true);
        String raw = "&quot;Bridge Over Troubled Water&quot; — like you&apos;ve never heard it before";
        String title = "\"Bridge Over Troubled Water\" — like you've never heard it before";
        SearchSession.Hit bridge = SearchSession.videoSuggestion(book, "path", raw, "bridge&amp;water");
        eq("/content/ted/bridge&amp;water", bridge.link, "entity decoding does not touch the item path");
        SearchSession.Hit water = SearchSession.videoSuggestion(book, "path", "What if you didn&apos;t drink water?", "water");
        eq("What if you didn't drink water?", water.title, "apostrophe in suggestion");
        SearchSession.Hit literal = SearchSession.videoSuggestion(book, "path", "A <b> &amp; B &lt; C &gt; &amp;quot; &#39;", "plain");
        eq("A <b> & B < C > &quot; '", literal.title, "plain text, one decode pass");
        Page scoped = SearchSession.articlePage(Arrays.asList(bridge, water), 0, 2);
        eq(title, scoped.rows.get(0).title, "decoded direct collection title");
        Page global = SearchSession.partition(book, scoped, true);
        eq(title + ", TED-Ed", global.rows.get(0).description(), "decoded accessible title with unchanged source");
        SearchSession search = new SearchSession("water");
        search.add(Type.VIDEOS, Collections.emptyList(), global.rows);
        List<SearchSession.Match> sorted = search.mixed(0, SearchSession.Order.AZ);
        eq(title, sorted.get(0).row.title, "alphabetic sort uses the same decoded title");
        eq(bridge.link, sorted.get(0).row.id, "sort preserves item identity");
        ok("scoped and global suggestion titles are decoded once as plain text");
    }

    private static void queuedBeforePause() {
        for (boolean reconnect : new boolean[]{false, true}) {
            SearchSession search = new SearchSession("aspirin");
            Scripted labels = new Scripted("labels", "Medicine labels").page(0, page(1, false, "A"));
            Pane pane = search(search, Type.LABELS, labels);
            List<Runnable> tasks = new ArrayList<>();
            SearchLoader loader = new SearchLoader(tasks::add, Runnable::run);
            AtomicInteger ended = new AtomicInteger();
            SearchLoader.Done done = (s, p, a, r) -> ended.incrementAndGet();
            loader.load(search, pane, Action.INITIAL, done);
            search.pause();
            if (reconnect) search.reconnect(Collections.emptyList(), labels);
            loader.load(search, pane, Action.INITIAL, done);
            tasks.get(0).run();
            check(labels.asked.isEmpty(), "obsolete queued run makes no request");
            check(search.busy(pane), "obsolete task cannot end replacement load");
            tasks.get(1).run();
            eq(Collections.singletonList(0), labels.asked, "only resumed run reads offset zero");
            eq(Collections.singletonList("A"), ids(search.showing(pane)), "resumed read publishes once");
            eq(2, ended.get(), "both runs finish bookkeeping");
            check(search.beginRead(), "manufacturer reads stay independent of the pane run");
            search.endRead();
        }
        ok("discard queued page reads after pause and reconnect");
    }

    private static void mixedSearch() throws Exception {
        Book ted = new Book("1", "TED ted-ed", "", "ted_mul_ted-ed", "mul", "", "/content/ted", "", false, false, true);
        Book other = new Book("2", "TED ted conference", "", "ted_mul_ted-conference", "mul", "", "/content/talk", "", false, false, true);
        Book fix = new Book("3", "iFixit in English", "", "ifixit_en_all", "eng", "", "/content/fix", "", false, false, true);
        SearchSession.Hit clip = SearchSession.videoSuggestion(ted, "path", "The cockroach beatbox", "the-cockroach-beatbox");
        Page scoped = SearchSession.articlePage(Arrays.asList(clip, clip), 0, 2);
        Page first = SearchSession.partition(ted, new Page(scoped.rows, 2, false, true), true);
        eq(scoped.rows.get(0).id, first.rows.get(0).id, "direct TED and Library use the same path");
        eq("TED-Ed", first.rows.get(0).detail, "video shows collection name");
        eq(Icon.VIDEOS, first.rows.get(0).icon, "video medallion");
        Page raw = SearchSession.articlePage(Arrays.asList(
            new SearchSession.Hit("Hinge", "/content/fix/Guide/Hinge/123", "iFixit"),
            new SearchSession.Hit("Video", "/content/fix/index/repair", "iFixit"),
            new SearchSession.Hit("Other", "/content/fix-extra/index/repair", "Other")), 0, 3);
        Page guides = SearchSession.partition(fix, raw, false), films = SearchSession.partition(fix, raw, true);
        eq(Collections.singletonList("/content/fix/Guide/Hinge/123"), ids(guides.rows), "guide in a video-tagged collection stays an article");
        eq(Collections.singletonList("/content/fix/index/repair"), ids(films.rows), "only this archive's video item");
        eq(3, films.count, "filtering retains the raw offset");
        Scripted fallback = new Scripted("ted", "TED-Ed").page(0, first);
        Scripted temporarilyDown = new Scripted("talk", "TED Talks").fails(0);
        SearchSession search = new SearchSession("cockroach");
        Pane articles = search(search, Type.ARTICLES, new Scripted("fix", "iFixit").page(0, guides));
        Pane video = search(search, Type.VIDEOS, fallback, temporarilyDown);
        Pane medicine = search(search, Type.LABELS, new Scripted("labels", "Medicine labels").page(0, labels(1, false, 1, 1)));
        for (Pane pane : search.panes()) run(search, pane, Action.INITIAL);
        eq("(1+)", search.countLabel(video), "partial count cannot imply completeness");
        eq(Collections.singletonList("TED-Ed"), search.titlesOnly(video), "fallback coverage survives a partial failure");
        eq(1, search.showing(video).size(), "same item deduplicated");
        eq(Collections.singletonList("TED Talks"), search.failures(video), "failed video source named");
        SearchSession.Hit twin = SearchSession.videoSuggestion(other, "path", clip.title, "the-cockroach-beatbox");
        temporarilyDown.page(0, SearchSession.partition(other, SearchSession.articlePage(Collections.singletonList(twin), 0, 1), true));
        run(search, video, Action.RETRY);
        eq("(2)", search.countLabel(video), "same title in distinct archives remains distinct");
        eq(Collections.singletonList(0), fallback.asked, "successful source not retried");
        List<SearchSession.Match> all = search.mixed(0, SearchSession.Order.RELEVANCE);
        eq(4, all.size(), "no checks means all types");
        eq(articles, all.get(0).pane, "article first");
        eq(video, all.get(1).pane, "video interleaved");
        eq(medicine, all.get(2).pane, "medicine interleaved");
        int videos = 1 << Type.VIDEOS.ordinal();
        eq(2, search.mixed(videos, SearchSession.Order.AZ).size(), "only videos");
        eq(3, search.mixed(videos | (1 << Type.ARTICLES.ordinal()), SearchSession.Order.ZA).size(), "multiple types");
        eq("Hinge", search.mixed(0, SearchSession.Order.AZ).get(0).row.title, "alphabetic sort");
        eq("The cockroach beatbox", search.mixed(0, SearchSession.Order.ZA).get(0).row.title, "reverse sort");
        search.select(Type.VIDEOS, clip.link);
        SearchSession restored = SearchSession.restore(search.snapshot());
        restored.reconnect(Collections.emptyList(), Arrays.asList(fallback, temporarilyDown), null);
        eq(Type.VIDEOS, restored.selectedType(), "video selection restored");
        eq(clip.link, restored.selectedRow(), "same item after restoring");
        eq(Collections.singletonList("TED-Ed"), restored.titlesOnly(restored.pane(Type.VIDEOS)), "coverage restored");
        SearchSession broken = new SearchSession("nothing");
        Scripted failed = new Scripted("none", "Videos").fails(0);
        Pane empty = search(broken, Type.VIDEOS, failed);
        run(broken, empty, Action.INITIAL);
        eq("(—)", broken.countLabel(empty), "unavailable is not zero");
        failed.page(0, page(0, false));
        run(broken, empty, Action.RETRY);
        eq("(0)", broken.countLabel(empty), "checked empty");
        List<Runnable> queue = new ArrayList<>();
        SearchSession obsolete = new SearchSession("old");
        Scripted skipped = new Scripted("old", "Videos");
        Pane queued = search(obsolete, Type.VIDEOS, skipped);
        new SearchLoader(queue::add, Runnable::run).load(obsolete, queued, Action.INITIAL, (s, p, a, r) -> {});
        obsolete.abandon();
        queue.get(0).run();
        eq(Collections.emptyList(), skipped.asked, "cancel before issuing a queued request");
        ok("mixed search, titles, routing, retries, selection, counts and cancellation");
    }

    private static void mixedEmpty() {
        ReaderText.select("en");
        SearchSession search = new SearchSession("zzqnomadusnocontent937");
        Scripted restricted = new Scripted("mul", "Gutenberg");
        restricted.pages.put(0, new SearchSession.LanguageRestriction());
        Pane articles = search(search, Type.ARTICLES, restricted, new Scripted("eng", "Wikipedia"));
        Scripted ted = new Scripted("ted", "TED-Ed");
        Pane videos = search(search, Type.VIDEOS, ted);
        int videoMask = 1 << Type.VIDEOS.ordinal();
        eq("Searching…", search.mixedStatus(0), "unread feeds do not say empty");
        run(search, articles, Action.INITIAL);
        run(search, videos, Action.INITIAL);
        eq("No matches in the sources that responded.", search.mixedStatus(0), "partial empty with a skipped collection");
        eq(Collections.singletonList("Gutenberg"), search.articleFailures(articles).restricted, "restriction remains disclosed");
        eq("(—)", search.countLabel(articles), "incomplete zero is not a checked zero");
        eq("(0)", search.countLabel(videos), "fully checked empty video source");
        eq("No matches. Try another search.", search.mixedStatus(videoMask), "hidden restriction cannot mask video empty");
        ReaderText.select("cs");
        eq("Ve zdrojích, které odpověděly, nejsou žádné výsledky.", search.mixedStatus(0), "Czech partial empty");
        eq("Žádné výsledky. Zkuste jiné hledání.", search.mixedStatus(videoMask), "Czech checked empty");
        ReaderText.select("en");

        SearchSession outage = new SearchSession("cockroach");
        Scripted failed = new Scripted("ted", "TED-Ed").fails(0);
        Pane clips = search(outage, Type.VIDEOS, failed);
        run(outage, clips, Action.INITIAL);
        eq("", outage.mixedStatus(0), "no duplicate generic notice for video-only outage");
        eq("(—)", outage.countLabel(clips), "unavailable stays distinct from zero");
        eq("Couldn’t search videos.", outage.notice(clips), "video outage uses approved concise notice");
        List<Runnable> work = new ArrayList<>();
        new SearchLoader(work::add, Runnable::run).load(outage, clips, Action.RETRY, (s, p, a, r) -> {});
        eq("", outage.mixedStatus(0), "no stale empty or unavailable notice during retry");
        eq("Retrying…", outage.notice(clips), "retry progress replaces old error");
        work.get(0).run();
        eq("Still couldn’t search videos.", outage.notice(clips), "total outage persists after retry");
        ReaderText.select("cs");
        eq("Videa se stále nedaří vyhledat.", outage.notice(clips), "Czech video retry");
        ReaderText.select("en");
        failed.page(0, page(1, false, "found"));
        run(outage, clips, Action.RETRY);
        eq("", outage.mixedStatus(0), "successful retry removes empty summary");
        eq("", outage.notice(clips), "successful retry removes error");
        eq("(1)", outage.countLabel(clips), "successful retry restores count");
        SearchSession partial = new SearchSession("water");
        Scripted one = new Scripted("first", "Canadian prepper").fails(0);
        Scripted two = new Scripted("second", "Canadian prepper").fails(0);
        Pane panel = search(partial, Type.VIDEOS, one, two, new Scripted("working", "Other"));
        run(partial, panel, Action.INITIAL);
        eq("Couldn’t search Canadian prepper.", partial.notice(panel), "one displayed name per failed catalog title");
        eq(2, partial.failures(panel).size(), "both failed sources are still tracked");
        one.page(0, page(1, false, "item-one"));
        two.page(0, page(1, false, "item-two"));
        run(partial, panel, Action.RETRY);
        eq(Arrays.asList("item-one", "item-two"), ids(partial.showing(panel)), "each archive retries independently");

        SearchSession down = new SearchSession("water");
        run(down, search(down, Type.ARTICLES, new Scripted("wiki", "Wikipedia").fails(0)), Action.INITIAL);
        run(down, search(down, Type.VIDEOS, new Scripted("ted", "TED-Ed").fails(0)), Action.INITIAL);
        eq("No searchable sources are available.", down.mixedStatus(0), "mixed total outage");
        eq("", down.mixedStatus(videoMask), "isolated video outage uses one specific message");
        ok("mixed empty, restricted, unavailable and retry feedback");
    }

    // What a server page becomes.

    private static void pages() {
        eq("/content/a_en_all_2026-01/A_b", SearchSession.contentPath("/content/a_en_all_2026-01/A_b"), "root-relative link");
        eq("/content/a/A", SearchSession.contentPath("http://h:8080/prefix/content/a/A?x=1#y"), "link with a prefix, query and fragment");
        eq("/content/a/A", SearchSession.contentPath(" content/a/A "), "relative link");
        eq(null, SearchSession.contentPath("/search?pattern=/content/x"), "a link outside content");
        eq(null, SearchSession.contentPath(""), "empty link");
        eq(null, SearchSession.contentPath(null), "missing link");

        List<SearchSession.Hit> hits = Arrays.asList(
            new SearchSession.Hit("Aspirin", "/content/wikipedia_en_all_maxi_2026-02/Aspirin", "Wikipedia"),
            new SearchSession.Hit("", "/content/x/A", ""),
            new SearchSession.Hit("Other", "/catalog/v2/entries", "Books"));
        Page page = SearchSession.articlePage(hits, 0, 0);
        eq(2, page.rows.size(), "a hit without a content path is dropped");
        eq(3, page.count, "the raw count keeps every hit");
        check(!page.more, "a short page has no more");
        eq("Article", page.rows.get(1).title, "a hit without a title");
        eq("Library article", page.rows.get(1).detail, "a hit without a book");
        eq(Icon.WIKIPEDIA, page.rows.get(0).icon, "Wikipedia articles carry the W");
        eq(Icon.BOOK, page.rows.get(1).icon, "other articles carry a book");
        List<SearchSession.Hit> full = new ArrayList<>();
        for (int i = 0; i < SearchSession.PAGE; i++) full.add(new SearchSession.Hit("T" + i, "/content/x/A" + i, "X"));
        check(SearchSession.articlePage(full, 0, 0).more, "a full page may have more when there is no total");
        check(!SearchSession.articlePage(full, 12, 24).more, "a full page at the known end has no More");
        check(SearchSession.articlePage(full, 12, 25).more, "a full page below the known end has More");
        eq(2945L, SearchSession.articleTotal(" 2,945 "), "Kiwix groups thousands in the reported total");
        check(!SearchSession.articlePage(full, 1188, SearchSession.articleTotal("1,200")).more,
            "a grouped total stops at its full final page");
        eq(0L, SearchSession.articleTotal("1,20"), "an invalid total is unknown");
        check(SearchSession.articlePage(Collections.emptyList(), 0, 0).count == 0, "an empty page");

        List<SearchSession.Label> records = Arrays.asList(
            new SearchSession.Label("10", "Excedrin", "ACETAMINOPHEN,ASPIRIN,  AND CAFFEINE"),
            new SearchSession.Label("x1", "Skipped", ""),
            new SearchSession.Label("776", "", "ASPIRIN"),
            new SearchSession.Label("5", null, null));
        Page medicine = SearchSession.medicinePage(records);
        eq(3, medicine.rows.size(), "only numeric label IDs become rows");
        eq(4, medicine.count, "the cursor still moves by every record");
        check(!medicine.more, "a short medicine page has no more");
        eq("Excedrin", medicine.rows.get(0).title, "the brand names the row");
        eq("Generic name · ACETAMINOPHEN, ASPIRIN, AND CAFFEINE", medicine.rows.get(0).detail, "the generic name follows with even commas");
        eq("ASPIRIN", medicine.rows.get(1).title, "a record without a brand is named by its generic name");
        eq("Medicine label", medicine.rows.get(2).detail, "a record without a generic name");
        eq("Medicine label", medicine.rows.get(2).title, "a record with neither");
        eq(Icon.HEALTH, medicine.rows.get(0).icon, "labels carry the health motif");
        List<SearchSession.Label> dozen = new ArrayList<>();
        for (int i = 0; i < SearchSession.PAGE; i++) dozen.add(new SearchSession.Label(String.valueOf(i), "B" + i, "G"));
        check(SearchSession.medicinePage(dozen).more, "a full medicine page may have more");
        ok("article and medicine pages become rows");
    }

    private static void globalRelevance() throws IOException {
        SearchSession search = new SearchSession("water");
        List<SearchSession.Feed> feeds = new ArrayList<>();
        List<String> expected = new ArrayList<>();
        // Five archives returning twelve hits each used to bury the first Urban Prepper
        // result behind sixty other rows. Empty sources must not consume places.
        for (int i = 0; i < 5; i++) {
            String[] ids = new String[12];
            for (int j = 0; j < ids.length; j++) ids[j] = "archive-" + i + "/" + j;
            feeds.add(new Scripted("feed-" + i, "Archive").page(0, page(ids.length, false, ids)));
            expected.add(ids[0]);
        }
        feeds.add(new Scripted("empty", "Empty"));
        feeds.add(new Scripted("urban", "Urban Prepper").page(0, page(2, false, "Water Module", "Urban 2")));
        expected.add("Water Module");
        expected.add("archive-0/1");
        search.add(Type.VIDEOS, feeds, Collections.emptyList());
        Pane pane = search.pane(Type.VIDEOS);
        int run = search.begin(pane, Action.INITIAL);
        for (int i = feeds.size() - 1; i >= 0; i--) {
            SearchSession.Feed feed = feeds.get(i);
            search.delivered(pane, feed, run, feed.read(0));
        }
        search.end(pane, Action.INITIAL, run);
        eq(expected.subList(0, 4), ids(search.showing(pane)), "first hits use feed order, not arrival order");
        run(search, pane, Action.MORE);
        eq(expected, ids(search.showing(pane)), "Water Module appears before any second hit");
        search.select(Type.VIDEOS, "Water Module");
        SearchSession restored = SearchSession.restore(search.snapshot());
        restored.reconnect(Collections.emptyList(), feeds, null);
        Pane back = restored.pane(Type.VIDEOS);
        eq(expected, ids(restored.showing(back)), "reconnect keeps the displayed prefix");
        eq("Water Module", restored.selectedRow(), "same selected video on return");
        for (int i = 0; i < 24 && restored.moreVisible(back); i++) run(restored, back, Action.MORE);
        List<String> all = ids(restored.showing(back));
        eq(62, all.size(), "uneven feeds exhaust without lost results");
        for (int i = 0; i < 5; i++) {
            List<String> local = new ArrayList<>();
            for (String id : all) if (id.startsWith("archive-" + i + "/")) local.add(id);
            for (int j = 0; j < 12; j++) eq("archive-" + i + "/" + j, local.get(j), "source-local order retained");
        }
        eq("Urban 2", all.get(11), "shorter source keeps its second turn");
        eq(false, restored.moreVisible(back), "no more pages once every row is shown");

        SearchSession hinge = new SearchSession("hinge");
        Pane guides = search(hinge, Type.ARTICLES,
            new Scripted("eng", "Books").page(0, page(4, false, "A", "B", "C", "D")),
            new Scripted("fix", "iFixit").page(0, page(2, false, "Hinge", "Repair")));
        run(hinge, guides, Action.INITIAL);
        eq(Arrays.asList("A", "Hinge", "B"), ids(hinge.showing(guides)), "first iFixit guide in first Library batch");

        SearchSession cockroach = new SearchSession("cockroach");
        Pane videos = search(cockroach, Type.VIDEOS,
            new Scripted("ted-ed", "TED-Ed").page(0, page(3, false, "Beatbox", "Why", "Farm")),
            new Scripted("ted", "TED Talks").page(0, page(1, false, "Robots")));
        run(cockroach, videos, Action.INITIAL);
        eq(Arrays.asList("Beatbox", "Robots", "Why", "Farm"), ids(cockroach.showing(videos)),
            "TED-Ed starts the cockroach results, followed by the other source");
        ok("Library relevance rotates across feeds while keeping stable rows and source-local order");
    }

    // In a scoped search, a smaller source can answer first. Its rows must not push the main sources' results down.

    private static void sourceOrder() throws Exception {
        Scripted english = new Scripted("eng", "Wikipedia").page(0, page(12, true, "E1", "E2", "E3"));
        Scripted czech = new Scripted("ces", "Wikipedie").page(0, page(12, true, "C1", "C2", "C3", "C4"));
        SearchSession search = new SearchSession("aspirin", Collections.emptyList(), false);
        Pane pane = search(search, Type.ARTICLES, english, czech);
        int run = search.begin(pane, Action.INITIAL);
        search.delivered(pane, czech, run, czech.read(0));
        search.delivered(pane, english, run, english.read(0));
        eq(Arrays.asList("E1", "E2", "E3", "C1", "C2", "C3", "C4"), ids(pane.rows), "rows follow the sources' order, not the order they answer in");
        search.end(pane, Action.INITIAL, run);
        eq(Arrays.asList("E1", "E2", "E3"), ids(search.showing(pane)), "the first rows come from the main source");

        // The same through the real loader and threads, with the small source answering first.
        ExecutorService pool = Executors.newCachedThreadPool();
        try {
            CountDownLatch slow = new CountDownLatch(1), quick = new CountDownLatch(1);
            SearchSession raced = new SearchSession("aspirin", Collections.emptyList(), false);
            Pane racedPane = search(raced, Type.ARTICLES, delayed(new Scripted("eng", "Wikipedia").page(0, page(12, true, "E1", "E2", "E3")), slow),
                delayed(new Scripted("ces", "Wikipedie").page(0, page(12, true, "C1", "C2", "C3", "C4")), quick));
            AtomicInteger ended = new AtomicInteger();
            new SearchLoader(pool, Runnable::run).load(raced, racedPane, Action.INITIAL, (s, p, a, r) -> ended.incrementAndGet());
            quick.countDown();
            check(awaited(() -> racedPane.cursors.get("ces").started), "the small source answered first");
            slow.countDown();
            check(awaited(() -> ended.get() == 1), "the load ended");
            eq(Arrays.asList("E1", "E2", "E3", "C1", "C2", "C3", "C4"), ids(racedPane.rows), "and still follows the sources' order");
            eq(Arrays.asList("E1", "E2", "E3"), ids(raced.showing(racedPane)), "so the first rows are the main source's");

            SearchSession back = SearchSession.restore(raced.snapshot());
            back.reconnect(Arrays.asList(new Scripted("eng", "Wikipedia"), new Scripted("ces", "Wikipedie")), null);
            eq(ids(racedPane.rows), ids(back.pane(Type.ARTICLES).rows), "the order survives a saved state");
            back.reconnect(Collections.singletonList(new Scripted("eng", "Wikipedia")), null);
            eq(ids(racedPane.rows), ids(back.pane(Type.ARTICLES).rows), "and the rows of a source the library no longer has stay at the end");
        } finally {
            pool.shutdownNow();
        }
        ok("scoped rows keep their sources' order when sources answer out of order");
    }

    private static boolean awaited(java.util.function.BooleanSupplier condition) throws InterruptedException {
        long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (!condition.getAsBoolean() && System.nanoTime() < until) Thread.sleep(5);
        return condition.getAsBoolean();
    }

    private static void publishedRowsStayInPlace() {
        Scripted first = new Scripted("eng", "English")
            .page(0, page(12, true, "A1", "A2", "A3", "A4", "A5", "A6", "A7", "A8", "A9", "A10", "A11", "A12"))
            .page(12, page(12, true, "A13", "A14", "A15", "A16", "A17", "A18"));
        Scripted second = new Scripted("ces", "Czech").page(0, page(3, false, "B1", "B2", "B3"));
        SearchSession session = new SearchSession("water");
        Pane pane = search(session, Type.ARTICLES, first, second);
        run(session, pane, Action.INITIAL);
        for (int step = 0; step < 4; step++) run(session, pane, Action.MORE);
        List<String> published = ids(session.showing(pane));
        eq(Arrays.asList("A1", "B1", "A2", "B2", "A3", "B3"), published.subList(0, 6), "both sources alternate until one ends");
        run(session, pane, Action.MORE);
        List<String> more = ids(session.showing(pane));
        eq(published, more.subList(0, 15), "a later page preserves the displayed results");
        eq(Arrays.asList("A13", "A14", "A15"), more.subList(15, 18), "new rows follow the published prefix");
        SearchSession restored = SearchSession.restore(session.snapshot());
        restored.reconnect(Arrays.asList(first, second), null);
        eq(more, ids(restored.showing(restored.pane(Type.ARTICLES))), "the published order survives recovery");
        ok("later source pages preserve the published prefix");
    }

    // NOMAD repeats records across label pages: eleven IDs of the second page were on the first.

    private static void firstSeen() {
        Scripted feed = new Scripted("labels", "Medicine labels").page(0, labels(12, true, 0, 12));
        for (int offset = 12; offset <= 84; offset += 12) {
            Page repeats = labels(12, true, 0, 11);
            List<Row> rows = new ArrayList<>(repeats.rows);
            rows.add(new Row(String.valueOf(12 + (offset - 12) / 12), "New", "Medicine label", "", Icon.HEALTH));
            feed.page(offset, new Page(rows, 12, true));
        }
        SearchSession session = new SearchSession("aspirin");
        Pane pane = search(session, Type.LABELS, feed);
        eq("Searching…", session.status(pane), "before the first page");
        check(!session.moreVisible(pane), "no More before the first page");
        run(session, pane, Action.INITIAL);
        eq(Collections.singletonList(0), feed.asked, "one page for the first batch");
        eq(3, session.showing(pane).size(), "three results at first");
        eq("", session.status(pane), "nothing to say once results are shown");
        check(session.moreVisible(pane), "More is offered while rows are held back");
        for (int i = 0; i < 3; i++) run(session, pane, Action.MORE);
        eq(12, session.showing(pane).size(), "three More actions show the rows already loaded");
        eq(Collections.singletonList(0), feed.asked, "rows already loaded fill More without reading");
        run(session, pane, Action.MORE);
        eq(15, session.showing(pane).size(), "the fourth More reads ahead until three new results are in");
        eq(Arrays.asList(0, 12, 24, 36), feed.asked, "one More looks ahead through three server pages");
        eq("", session.status(pane), "rows arrived, so there is nothing to say");
        run(session, pane, Action.MORE);
        eq(18, session.showing(pane).size(), "the fifth More");
        eq(Arrays.asList(0, 12, 24, 36, 48, 60, 72), feed.asked, "it continues from the next offset");
        List<String> expected = new ArrayList<>();
        for (int i = 0; i < 18; i++) expected.add(String.valueOf(i));
        eq(expected, ids(session.showing(pane)), "first-seen order, each ID once");
        eq(84, pane.cursors.get("labels").offset, "the cursor counts raw records");
        ok("first-seen order and the raw-record cursor");
    }

    /** A page of raw count {@code count} holding one article for each ID. */
    private static Page page(int count, boolean more, String... ids) {
        List<Row> rows = new ArrayList<>();
        for (String id : ids) rows.add(new Row(id, id, "X", "", Icon.BOOK));
        return new Page(rows, count, more);
    }

    private static void lookAhead() {
        Scripted feed = new Scripted("eng", "Books").page(0, page(12, true, "A", "B"));
        for (int offset : new int[] {12, 24, 36}) feed.page(offset, page(12, true, "A", "B"));
        feed.page(48, page(12, true, "C", "D", "E")).page(60, page(1, false, "F"));
        SearchSession session = new SearchSession("q");
        Pane pane = search(session, Type.ARTICLES, feed);
        run(session, pane, Action.INITIAL);
        eq(Arrays.asList(0, 12, 24), feed.asked, "one load reads at most three pages");
        eq(Arrays.asList("A", "B"), ids(session.showing(pane)), "two results after repeat-only pages");
        check(session.moreVisible(pane), "More stays available after repeat-only pages");
        eq("", session.status(pane), "nothing to say while results are shown");
        run(session, pane, Action.MORE);
        eq(Arrays.asList(0, 12, 24, 36, 48), feed.asked, "the next More continues from the next offset");
        eq(Arrays.asList("A", "B", "C", "D", "E"), ids(session.showing(pane)), "five results");
        run(session, pane, Action.MORE);
        eq(Arrays.asList(0, 12, 24, 36, 48, 60), feed.asked, "a short final page ends the source");
        eq(Arrays.asList("A", "B", "C", "D", "E", "F"), ids(session.showing(pane)), "six results");
        check(!session.moreVisible(pane), "no More once no source has more");
        eq("", session.status(pane), "a More that found something says nothing");

        // The end of results: a repeat-only page, then a final page that is empty.
        Scripted ended = new Scripted("eng", "Books").page(0, page(12, true, "A", "B", "C"));
        ended.page(12, page(12, true, "A", "B", "C")).page(24, page(0, false));
        SearchSession last = new SearchSession("q");
        Pane list = search(last, Type.ARTICLES, ended);
        run(last, list, Action.INITIAL);
        run(last, list, Action.MORE);
        eq(Arrays.asList(0, 12, 24), ended.asked, "More reads until a page says there is no more");
        eq("You’ve reached the end of these results.", last.status(list), "an empty final page says the results ended");
        check(!last.moreVisible(list), "and takes More away");

        // A More that found nothing new while the sources can still be read.
        Scripted sparse = new Scripted("eng", "Books");
        for (int offset = 0; offset <= 60; offset += 12) sparse.page(offset, page(12, true, "A", "B"));
        SearchSession thin = new SearchSession("q");
        Pane few = search(thin, Type.ARTICLES, sparse);
        run(thin, few, Action.INITIAL);
        eq(Arrays.asList(0, 12, 24), sparse.asked, "the first load stops after three pages");
        run(thin, few, Action.MORE);
        eq(Arrays.asList(0, 12, 24, 36, 48, 60), sparse.asked, "More looks ahead through three more pages");
        eq("These pages contained no new results. Choose More to keep looking.", thin.status(few), "the reader is told how to continue");
        check(thin.moreVisible(few), "and can");
        int pendingMore = thin.begin(few, Action.MORE);
        check(pendingMore >= 0 && thin.moreVisible(few), "More keeps its button while looking for the first displayable row");
        thin.end(few, Action.MORE, pendingMore);
        ok("look-ahead and the end of results");
    }

    // Two multilingual TED collections refuse full-text search while the English sources answer.

    private static void failedPage() {
        Scripted english = new Scripted("eng", "Wikipedia").page(0, page(12, true, "A", "B", "C", "D"));
        Scripted ted = new Scripted("ted", "TED ted-ed").fails(0);
        SearchSession session = new SearchSession("aspirin");
        Pane pane = search(session, Type.ARTICLES, english, ted);
        run(session, pane, Action.INITIAL);
        eq(Arrays.asList("A", "B", "C"), ids(session.showing(pane)), "the sources that answered fill the list");
        eq(Collections.singletonList("TED ted-ed"), session.failures(pane), "the failed source is named");
        eq("", session.status(pane), "results stay usable while one source failed");
        check(session.moreVisible(pane), "More works for the sources that answered");
        Cursor cursor = pane.cursors.get("ted");
        check(cursor.failed && cursor.started, "the failed source is marked");
        eq(0, cursor.offset, "and keeps its offset");

        run(session, pane, Action.RETRY);
        eq(Arrays.asList(0, 0), ted.asked, "a retry reads the failed source at the same offset");
        eq(Collections.singletonList(0), english.asked, "and only the failed sources");
        eq("TED ted-ed is still unavailable.", session.retryNote(pane), "a retry that fails again says so under Retry");
        eq("", session.status(pane), "the list keeps its results and says nothing else");
        check(!pane.busy, "the retry has ended");

        ted.page(0, page(12, true, "T1", "T2"));
        run(session, pane, Action.RETRY);
        eq(Arrays.asList(0, 0, 0), ted.asked, "a third try at the same offset");
        eq(Collections.emptyList(), session.failures(pane), "a successful retry clears the failure");
        eq("", session.retryNote(pane), "and its note");
        eq(12, pane.cursors.get("ted").offset, "the source moves on");
        eq(Arrays.asList("A", "B", "C", "T1", "T2", "D"), ids(pane.rows), "recovered first hits follow the published prefix ahead of an unseen fourth hit");
        eq(3, session.showing(pane).size(), "the shown count waits for More");
        run(session, pane, Action.MORE);
        eq(6, session.showing(pane).size(), "More shows them");
        ok("a failed page keeps its offset for a retry");
    }

    private static void multilingualSearch() {
        Scripted english = new Scripted("eng", "Wikipedia").language("eng").page(0, page(12, true, "E1", "E2", "E3"));
        Scripted czech = new Scripted("ces", "Wikipedie").language("ces").fails(0);
        Scripted french = new Scripted("fra", "Wikipédia").language("fra");
        Scripted multilingual = new Scripted("ted", "TED ted-ed").language("eng,spa");
        multilingual.pages.put(0, new SearchSession.LanguageRestriction());
        SearchSession session = new SearchSession("aspirin");
        Pane pane = search(session, Type.ARTICLES, english, czech, french, multilingual);
        run(session, pane, Action.INITIAL);
        SearchSession.ArticleFailures warning = session.articleFailures(pane);
        String explanation = "Kiwix couldn’t search the collection listed here because it contains multiple languages.";
        eq("English collections returned results. " + explanation, warning.explanation, "only groups with matches are named");
        eq(Collections.singletonList("TED ted-ed"), warning.restricted, "the Kiwix restriction groups the right name");
        eq(Collections.singletonList("Wikipedie"), warning.unavailable, "an unrelated 400 stays retryable");
        eq("2 collections not searched", warning.summary(), "the count includes both kinds of omission");
        SearchSession restored = SearchSession.restore(session.snapshot());
        restored.reconnect(Arrays.asList(english, czech, french, multilingual), null);
        Pane restoredPane = restored.pane(Type.ARTICLES);
        eq(warning.explanation, restored.articleFailures(restoredPane).explanation, "the explanation survives restoring the search");
        run(restored, restoredPane, Action.RETRY);
        eq("Wikipedie is still unavailable.", restored.retryNote(restoredPane), "retry feedback is scoped to the unavailable group");
        czech.page(0, page(1, false, "C1"));
        run(restored, restoredPane, Action.RETRY);
        warning = restored.articleFailures(restoredPane);
        eq("English and Czech collections returned results. " + explanation, warning.explanation, "a recovered language is added");
        eq("1 multilingual collection skipped", warning.summary(), "the recovered collection leaves the warning");
        check(warning.unavailable.isEmpty(), "Retry is no longer offered");
        eq("", restored.retryNote(restoredPane), "no retry note counts the remaining language restriction");
        run(restored, restoredPane, Action.RETRY);
        eq(Collections.singletonList(0), multilingual.asked, "Retry never resends a rejected multilingual search");
        eq(Arrays.asList(0, 0, 0), czech.asked, "only the unavailable feed was retried until it recovered");
        SearchSession empty = new SearchSession("q");
        Pane emptyPane = search(empty, Type.ARTICLES, french, multilingual);
        run(empty, emptyPane, Action.INITIAL);
        eq(explanation, empty.articleFailures(emptyPane).explanation, "no language is named for empty results");
        ok("confirmed language restrictions explain skipped collections");
    }

    private static void restoredArticleWarnings() {
        Book en = book("en", "Wikipedia", "", "eng", "/content/en", "", true, false);
        Book cs = book("cs", "Wikipedie", "", "ces", "/content/cs", "", true, false);
        Book moreCs = book("cs-extra", "Wikipedie II", "", "ces", "/content/cs-extra", "", true, false);
        Book ted = book("ted", "TED", "", "eng,spa", "/content/ted", "", false, true);
        Scripted english = new Scripted(SearchSession.articleFeedKey(Collections.singletonList(en)), en.title)
            .language(en.language).page(0, page(1, false, "E1"));
        Scripted czech = new Scripted(SearchSession.articleFeedKey(Collections.singletonList(cs)), cs.title)
            .language(cs.language).page(0, page(1, false, "C1"));
        Scripted restricted = new Scripted(SearchSession.articleFeedKey(Collections.singletonList(ted)), ted.title)
            .language(ted.language);
        restricted.pages.put(0, new SearchSession.LanguageRestriction());
        List<Scripted> original = Arrays.asList(english, czech, restricted);
        SearchSession session = new SearchSession("aspirin");
        session.rememberArticleGroups(SearchSession.languageGroups(Arrays.asList(en, cs, ted)));
        Pane pane = search(session, Type.ARTICLES, english, czech, restricted);
        run(session, pane, Action.INITIAL);

        SearchSession interrupted = SearchSession.restore(session.snapshot());
        for (Scripted feed : original) feed.available = false;
        interrupted.reconnect(Arrays.asList(english, czech, restricted), null);
        Pane restored = interrupted.pane(Type.ARTICLES);
        eq(Collections.singletonList("TED"), interrupted.articleFailures(restored).restricted,
            "missing Kiwix preserves the confirmed restriction");
        eq(Arrays.asList("Wikipedia", "Wikipedie"), interrupted.articleFailures(restored).unavailable,
            "ordinary unavailable sources remain retryable");
        for (Scripted feed : original) feed.available = true;
        run(interrupted, restored, Action.RETRY);
        eq(Collections.singletonList(0), restricted.asked, "recovery does not resend a confirmed language rejection");

        pane.articleLanguages = null; // Field absent in the earlier Android APK's snapshot.
        SearchSession old = SearchSession.restore(session.snapshot());
        old.rememberArticleGroups(SearchSession.languageGroups(Arrays.asList(en, cs, moreCs, ted)));
        Scripted replacement = new Scripted(SearchSession.articleFeedKey(Arrays.asList(cs, moreCs)), cs.title)
            .language(cs.language).page(0, page(1, false, "C1"));
        old.reconnect(Arrays.asList(english, replacement, restricted), null);
        Pane oldPane = old.pane(Type.ARTICLES);
        run(old, oldPane, Action.INITIAL);
        eq(Collections.singletonList(0), replacement.asked, "the replacement group is searched");
        eq(Arrays.asList("E1", "C1"), ids(old.showing(oldPane)), "old matches remain and the repeated record is deduplicated");
        check(old.articleFailures(oldPane).explanation.startsWith("English and Czech collections returned results."),
            "retained former feeds still contribute their language to the warning");
        ok("warning preserves restrictions and recovers legacy language attribution");
    }

    private static void emptyAgainstUnavailable() {
        Scripted one = new Scripted("eng", "Wikipedia").fails(0), two = new Scripted("ces", "Wikipedie").fails(0);
        SearchSession down = new SearchSession("aspirin");
        Pane downPane = search(down, Type.ARTICLES, one, two);
        eq("Searching…", down.status(downPane), "before the sources answer");
        run(down, downPane, Action.INITIAL);
        eq("Articles couldn’t be searched.", down.status(downPane), "unavailable is not empty");
        eq(Arrays.asList("Wikipedia", "Wikipedie"), down.failures(downPane), "every failed source is named");
        check(!down.moreVisible(downPane), "no More when nothing could be read");

        // The installed server: one source holds the 63 English collections, four hold one each. All are refused.
        Scripted english = new Scripted("eng", "Wikipedia").holds("Wikipedia", "WikiMed Medical Encyclopedia", "MedlinePlus")
            .fails(0).fails(12);
        Scripted gutenberg = new Scripted("gutenberg", "Project Gutenberg Library").fails(0).page(12, page(12, true, "G1"));
        Scripted ted = new Scripted("ted", "TED ted-ed").fails(0);
        SearchSession refused = new SearchSession("water");
        Pane refusedPane = search(refused, Type.ARTICLES, english, gutenberg, ted);
        run(refused, refusedPane, Action.INITIAL);
        eq("Articles couldn’t be searched.", refused.status(refusedPane), "three sources with five collections between them all failed");
        eq(Arrays.asList("Wikipedia", "WikiMed Medical Encyclopedia", "MedlinePlus", "Project Gutenberg Library", "TED ted-ed"),
            refused.failures(refusedPane), "every collection of the failed sources is named");
        eq(5, refused.failures(refusedPane).size(), "the count of names is not the count of sources");
        check(!refused.moreVisible(refusedPane), "no More when nothing could be read");
        gutenberg.page(0, page(12, true, "G1", "G2", "G3"));
        run(refused, refusedPane, Action.RETRY);
        eq("", refused.status(refusedPane), "once one source answers, the list has results and says nothing");
        eq(3, refused.showing(refusedPane).size(), "from the source that answered");
        eq("4 collections are still unavailable.", refused.retryNote(refusedPane), "while the others are still named under Retry");
        eq(Arrays.asList("Wikipedia", "WikiMed Medical Encyclopedia", "MedlinePlus", "TED ted-ed"), refused.failures(refusedPane),
            "only the sources still refused");
        // A source the library no longer has must not keep More or "Searching…" alive.
        refused.reconnect(Collections.singletonList(new Scripted("gutenberg", "Project Gutenberg Library")), null);
        run(refused, refusedPane, Action.INITIAL);
        eq("", refused.status(refusedPane), "no source is waiting");
        gutenberg.page(12, new Page(Collections.emptyList(), 0, false));
        refused.reconnect(Collections.singletonList(new Scripted("gutenberg", "Project Gutenberg Library")), null);
        run(refused, refusedPane, Action.MORE);
        check(!refused.moreVisible(refusedPane), "More goes once no remaining source has more");
        eq("You’ve reached the end of these results.", refused.status(refusedPane), "and says so");

        SearchSession empty = new SearchSession("zznomadusnohit");
        Pane emptyPane = search(empty, Type.ARTICLES, new Scripted("eng", "Wikipedia"), new Scripted("ces", "Wikipedie"));
        run(empty, emptyPane, Action.INITIAL);
        eq("No articles found in the sources that responded.", empty.status(emptyPane), "sources that answer with nothing");
        eq(Collections.emptyList(), empty.failures(emptyPane), "and no failure is reported");

        Scripted labels = new Scripted("labels", "Medicine labels").fails(0);
        SearchSession medicine = new SearchSession("aspirin");
        Pane medicinePane = search(medicine, Type.LABELS, labels);
        run(medicine, medicinePane, Action.INITIAL);
        eq("Medicine labels couldn’t be searched.", medicine.status(medicinePane), "labels name themselves");
        run(medicine, medicinePane, Action.RETRY);
        eq("The source is still unavailable.", medicine.status(medicinePane), "a failed retry replaces the message");
        eq("", medicine.retryNote(medicinePane), "labels have no disclosure, so nothing waits under Retry");

        Scripted sparse = new Scripted("labels", "Medicine labels").page(0, page(12, true, "L1", "L2", "L3", "L4", "L5"));
        sparse.fails(12);
        SearchSession more = new SearchSession("aspirin");
        Pane morePane = search(more, Type.LABELS, sparse);
        run(more, morePane, Action.INITIAL);
        run(more, morePane, Action.MORE);
        eq(Arrays.asList(0, 12), sparse.asked, "More reads the next page");
        eq(5, more.showing(morePane).size(), "the rows already loaded are shown");
        eq("More medicine labels couldn’t be loaded.", more.status(morePane), "a More that fails says so");
        eq(Collections.singletonList("Medicine labels"), more.failures(morePane), "and the source can be retried");
        ok("empty results stay distinct from unavailable sources");
    }

    /** A source that answers only once a latch opens, like a page still in flight. */
    private static SearchSession.Feed delayed(Scripted scripted, CountDownLatch release) {
        return latch(scripted, release, null);
    }

    private static SearchSession.Feed latch(Scripted scripted, CountDownLatch release, CountDownLatch started) {
        return new SearchSession.Feed() {
            public String key() { return scripted.key(); }
            public List<String> names() { return scripted.names(); }

            public Page read(int offset) throws IOException {
                try {
                    if (started != null) started.countDown();
                    release.await();
                } catch (InterruptedException stopped) {
                    throw new IOException(stopped);
                }
                return scripted.read(offset);
            }
        };
    }

    private static void await(AtomicInteger counter, int expected) throws InterruptedException {
        long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (counter.get() < expected && System.nanoTime() < until) Thread.sleep(5);
        check(counter.get() >= expected, "the loads reported that they ended");
    }

    // Sources are read in parallel here, on real threads, through the real loader.

    private static void staleResponse() throws Exception {
        ExecutorService pool = Executors.newCachedThreadPool();
        try {
            AtomicInteger ended = new AtomicInteger();
            SearchLoader.Done done = (s, p, a, run) -> ended.incrementAndGet();
            SearchLoader loader = new SearchLoader(pool, Runnable::run);
            CountDownLatch release = new CountDownLatch(1);
            SearchSession old = new SearchSession("aspirin");
            Pane oldPane = search(old, Type.ARTICLES,
                delayed(new Scripted("eng", "Wikipedia").page(0, page(12, true, "Late")), release));
            loader.load(old, oldPane, Action.INITIAL, done);
            check(old.busy(oldPane), "the load is in flight");
            eq("Searching…", old.status(oldPane), "and says so");

            // A newer query wins over a load that is still in flight.
            SearchSession fresh = new SearchSession("water");
            run(fresh, search(fresh, Type.LABELS, new Scripted("labels", "Medicine labels").page(0, page(12, true, "W1", "W2", "W3"))),
                Action.INITIAL);
            eq(Arrays.asList("W1", "W2", "W3"), ids(fresh.showing(fresh.pane(Type.LABELS))), "the new search shows its results at once");
            old.abandon();
            eq(-1, old.begin(oldPane, Action.MORE), "a left search starts no load");
            release.countDown();
            await(ended, 1);
            eq(Collections.emptyList(), ids(old.showing(oldPane)), "a page for a search that was left is dropped");
            check(!oldPane.cursors.get("eng").started, "and does not move the source");

            // Rotation: the load in flight is paused. Its late page neither adds rows nor ends a newer load.
            CountDownLatch turn = new CountDownLatch(1);
            SearchSession rotated = new SearchSession("aspirin");
            Pane pane = search(rotated, Type.ARTICLES,
                delayed(new Scripted("eng", "Wikipedia").page(0, page(12, true, "A", "B", "C")), turn));
            loader.load(rotated, pane, Action.INITIAL, done);
            rotated.pause();
            check(!rotated.busy(pane), "the paused load is no longer running");
            eq(1, rotated.unstarted().size(), "and its source counts as unread");
            eq("Searching…", rotated.status(pane), "the recreated screen says it is searching");
            loader.load(rotated, pane, Action.INITIAL, done);
            turn.countDown();
            await(ended, 3);
            eq(Arrays.asList("A", "B", "C"), ids(rotated.showing(pane)), "the newer load shows its page once");
            check(!rotated.busy(pane), "the late page of the paused load did not end the newer one");
            eq(Collections.emptyList(), rotated.unstarted(), "and nothing is left to read");

            // A page that arrives after a pause is not applied. The source is read again from its offset.
            CountDownLatch gate = new CountDownLatch(1);
            Scripted source = new Scripted("eng", "Wikipedia").page(0, page(12, true, "A", "B", "C"));
            SearchSession resumed = new SearchSession("aspirin");
            CountDownLatch started = new CountDownLatch(1);
            Pane resumedPane = search(resumed, Type.ARTICLES, latch(source, gate, started));
            loader.load(resumed, resumedPane, Action.INITIAL, done);
            check(started.await(5, TimeUnit.SECONDS), "pause after the read starts, not while queued");
            resumed.pause();
            gate.countDown();
            await(ended, 4);
            eq(Collections.emptyList(), ids(resumed.showing(resumedPane)), "the paused load's page is not applied");
            check(!resumedPane.cursors.get("eng").started, "the source still counts as unread");
            run(resumed, resumedPane, Action.INITIAL);
            eq(Arrays.asList(0, 0), source.asked, "it is read again from the start");
            eq(Arrays.asList("A", "B", "C"), ids(resumed.showing(resumedPane)), "and then shows its page");
        } finally {
            pool.shutdownNow();
        }
        ok("a newer query wins over a load still in flight, and rotation resumes");
    }

    private static void visibleList() {
        Scripted articles = new Scripted("eng", "Wikipedia"), labels = new Scripted("labels", "Medicine labels");
        SearchSession session = new SearchSession("aspirin");
        Pane articlePane = search(session, Type.ARTICLES, articles), labelPane = search(session, Type.LABELS, labels);
        eq(Type.ARTICLES, session.visible().type, "the first list is shown while its sources are unread");
        articles.page(0, page(0, false));
        labels.page(0, page(12, true, "L1", "L2", "L3"));
        run(session, labelPane, Action.INITIAL);
        eq(Type.ARTICLES, session.visible().type, "the first list stays on screen while it is still searching");
        run(session, articlePane, Action.INITIAL);
        eq(Type.LABELS, session.visible().type, "the first list with results is shown when the preferred one came back empty");
        eq("No articles found in the sources that responded.", session.status(articlePane), "the empty list keeps its own message");
        session.choose(Type.ARTICLES);
        eq(Type.ARTICLES, session.visible().type, "a list the reader chose stays on screen, empty or not");
        session.choose(Type.LABELS);
        eq(Type.LABELS, session.visible().type, "so does another");

        Scripted full = new Scripted("eng", "Wikipedia").page(0, page(12, true, "A1", "A2", "A3"));
        SearchSession both = new SearchSession("aspirin");
        Pane bothArticles = search(both, Type.ARTICLES, full);
        run(both, bothArticles, Action.INITIAL);
        run(both, search(both, Type.LABELS, new Scripted("labels", "Medicine labels").page(0, page(12, true, "L1"))), Action.INITIAL);
        eq(Type.ARTICLES, both.visible().type, "articles come first when both lists have results");
        ok("the list on screen follows the reader's choice and the first with results");
    }

    private static void pendingPaging() throws IOException {
        Scripted first = new Scripted("eng", "English").page(0, page(12, true, "A", "B", "C"))
            .page(12, page(12, true, "D"));
        Scripted second = new Scripted("ces", "Czech").page(0, page(12, true)).page(12, page(12, true, "E", "F"));
        SearchSession original = new SearchSession("water");
        Pane pane = search(original, Type.ARTICLES, first, second);
        run(original, pane, Action.INITIAL);
        int interrupted = original.begin(pane, Action.MORE);
        eq(Arrays.asList(first, second), original.targets(pane, Action.MORE), "More reads both sources");
        original.delivered(pane, first, interrupted, first.read(12));
        original.pause();
        eq(Action.MORE, original.pending(pane), "More remains pending on rotation");
        eq(Arrays.asList("A", "B", "C"), ids(original.showing(pane)), "partial deliveries do not publish unfinished More results");

        SearchSession resumed = SearchSession.restore(original.snapshot());
        resumed.reconnect(Arrays.asList(first, second), null);
        Pane back = resumed.pane(Type.ARTICLES);
        eq(Action.MORE, resumed.pending(back), "the pending action survives process recreation");
        run(resumed, back, Action.MORE);
        eq(Arrays.asList(0, 12), first.asked, "a completed source is not reread");
        eq(Arrays.asList(0, 12), second.asked, "the interrupted source resumes at its position");
        eq(Arrays.asList("A", "B", "C", "E", "F", "D"), ids(resumed.showing(back)), "More completes one batch with first hits before the unseen fourth hit");

        Scripted missing = new Scripted("labels", "Medicine labels").fails(0);
        SearchSession labels = new SearchSession("water");
        Pane labelPane = search(labels, Type.LABELS, missing);
        run(labels, labelPane, Action.INITIAL);
        labels.begin(labelPane, Action.RETRY);
        labels.targets(labelPane, Action.RETRY);
        labels.pause();
        missing.page(0, labels(3, false, 1, 3));
        run(labels, labelPane, Action.RETRY);
        eq(Arrays.asList(0, 0), missing.asked, "an interrupted Retry resumes at the failed offset");
        eq(3, labels.showing(labelPane).size(), "Retry publishes the recovered rows");
        ok("interrupted More and Retry resume without an extra batch");
    }

    private static void restrictedCollectionRetry() {
        Book ted = book("ted", "TED-Ed", "", "eng,spa", "/content/ted_mul_ted-ed_2026-09", "", false, true);
        Scripted feed = new Scripted("ted", "TED-Ed").language("eng,spa");
        feed.pages.put(0, new SearchSession.LanguageRestriction());
        SearchSession collection = new SearchSession("water", Collections.singletonList(ted), true);
        Pane pane = search(collection, Type.ARTICLES, feed);
        run(collection, pane, Action.INITIAL);
        check(collection.hasRetryableFailure(pane), "an explicitly selected restricted archive keeps Retry");
        check(collection.articleFailures(pane).restricted.contains("TED-Ed"), "the restriction stays classified");
        run(collection, pane, Action.RETRY);
        eq(Arrays.asList(0, 0), feed.asked, "Retry reissues the exact requested page");
        eq("TED-Ed is still unavailable.", collection.retryNote(pane), "a repeated restriction reports failed Retry");
        SearchSession restored = SearchSession.restore(collection.snapshot());
        restored.reconnect(Collections.singletonList(feed), null);
        Pane restoredPane = restored.pane(Type.ARTICLES);
        check(restored.hasRetryableFailure(restoredPane), "Retry remains available after task restoration");
        feed.page(0, page(1, false, "T1"));
        run(restored, restoredPane, Action.RETRY);
        eq(Collections.singletonList("T1"), ids(restored.showing(restoredPane)), "Retry can recover if the archive answers");
        check(!restored.hasRetryableFailure(restoredPane), "recovery clears Retry");

        Scripted subjectFeed = new Scripted("ted", "TED-Ed").language("eng,spa");
        subjectFeed.pages.put(0, new SearchSession.LanguageRestriction());
        SearchSession subject = new SearchSession("water", Collections.singletonList(ted), false);
        Pane subjectPane = search(subject, Type.ARTICLES, subjectFeed);
        run(subject, subjectPane, Action.INITIAL);
        check(!subject.hasRetryableFailure(subjectPane), "a subject skips restricted feeds even with a single archive");
        run(subject, subjectPane, Action.RETRY);
        eq(Collections.singletonList(0), subjectFeed.asked, "subject Retry does not repeat restricted sources");
        ok("explicit collection Retry keeps restricted results separate from broader Search");
    }

    private static void browseScope() {
        Book fix = new Book("ifixit", "iFixit in English", "", "ifixit_en_all", "eng", "",
            "/content/ifixit_en_all_2025-12", "2025-12", false, false, false);
        Book guides = book("diy", "Home Improvement Q&A", "", "eng", "/content/diy", "", false, false);
        Book wiki = book("wiki", "Wikipedia Home repair", "", "eng", "/content/wiki", "", true, false);
        Book unknown = book("reference", "Reference collection", "", "eng", "/content/reference", "", false, false);
        List<Book> catalog = Arrays.asList(fix, guides, wiki, unknown);
        List<Book> repair = BrowseCatalog.books(catalog, BrowseCatalog.Shelf.REPAIR);
        eq(Arrays.asList(fix, guides), repair, "Home repair excludes out-of-scope catalog books");
        eq(Collections.singletonList(unknown), BrowseCatalog.books(catalog, BrowseCatalog.Shelf.OTHER),
            "unclassified books remain discoverable");
        eq(catalog, BrowseCatalog.books(catalog, BrowseCatalog.Shelf.ALL), "All collections includes Wikipedia");
        check(BrowseCatalog.matches(fix, "everyday devices"), "search sees the approved iFixit description");
        Book terminal = new Book("terminal", "Terminal Setup", "", "terminal-setup", "eng", "linux;_videos:yes",
            "/content/terminal-setup", "", false, false, true);
        List<Book> taggedLibrary = Collections.singletonList(terminal);
        check(BrowseCatalog.hasGuide(terminal), "a guide recognized only by archive tags keeps the Home entry");
        eq(taggedLibrary, BrowseCatalog.books(taggedLibrary, BrowseCatalog.Shelf.TECHNOLOGY),
            "a tag-only technology guide can be browsed by subject");
        List<Book> references = Arrays.asList(
            new Book("rabbits", "Hundred Rabbits", "", "100r.co_en_all", "eng", "_category:other;_ftindex:yes;preppers",
                "/content/100r.co_en_all", "", false, false, false),
            new Book("cd3wd", "CD3WD Project", "", "cd3wdproject.org_en_all", "eng", "_ftindex:yes;preppers;_category:other",
                "/content/cd3wdproject.org_en_all", "", false, false, false),
            new Book("disaster", "Post Disaster Resource Library", "", "zimgit-post-disaster_en", "eng", "preppers",
                "/content/zimgit-post-disaster_en", "", false, false, false));
        eq(references, BrowseCatalog.books(references, BrowseCatalog.Shelf.OTHER),
            "existing reference books retain their shelf and subject search scope when tags mention preppers");
        check(BrowseCatalog.books(references, BrowseCatalog.Shelf.OUTDOORS).isEmpty(),
            "preppers tags do not add existing reference books to the Water & outdoors search scope");
        Book taggedRepair = new Book("repair", "Home repair basics", "", "repair-basics", "eng", "linux;_videos:yes",
            "/content/repair-basics", "", false, false, true);
        eq(Collections.singletonList(taggedRepair),
            BrowseCatalog.books(Collections.singletonList(taggedRepair), BrowseCatalog.Shelf.REPAIR),
            "a known title retains its subject when tags mention another topic");
        Book ted = book("ted", "TED-Ed", "", "eng,spa", "/content/ted_mul_ted-ed_2026-09", "", false, true);
        check(!BrowseCatalog.hasGuide(ted), "a video-only archive without guide terms stays outside Books & guides");
        Book wikiversity = book("wikiversity", "Wikiversity", "", "eng", "/content/wikiversity_en_all", "", false, false);
        for (BrowseCatalog.Shelf entry : Arrays.asList(BrowseCatalog.Shelf.GUIDES, BrowseCatalog.Shelf.ALL)) {
            eq("Try hinge", BrowseCatalog.searchHint(entry, fix), "the iFixit hint follows the archive");
            eq("Try water", BrowseCatalog.searchHint(entry, ted), "the TED-Ed hint follows the archive");
            eq("Try water", BrowseCatalog.searchHint(entry, wikiversity), "the Wikiversity hint follows the archive");
        }
        eq("Try water", BrowseCatalog.searchHint(BrowseCatalog.Shelf.LEARNING, null), "the Learning subject suggests water");
        eq(fix, BrowseCatalog.containing(repair, "/content/ifixit_en_all_2025-12/Guide/Hinge/123"),
            "an article resolves to the selected catalog entry");
        eq(null, BrowseCatalog.containing(repair, wiki.path + "/Hinge"), "an out-of-scope article cannot resolve");

        SearchSession broader = new SearchSession("hinge", repair, false);
        broader.rememberArticleGroups(SearchSession.languageGroups(repair));
        SearchSession narrowed = new SearchSession(broader.query(), Collections.singletonList(fix), true);
        narrowed.rememberArticleGroups(SearchSession.languageGroups(narrowed.articleScope()));
        SearchSession restored = SearchSession.restore(narrowed.snapshot());
        check(restored.scoped(), "a saved narrowed search keeps its scope");
        eq("hinge", restored.query(), "narrowing keeps the query");
        eq("ifixit", restored.articleScope().get(0).id, "the archived scope survives restoration");
        check(restored.collectionScoped(), "a saved collection search keeps its collection identity");
        eq(1, restored.articleScope().size(), "restoration cannot widen a narrowed search");
        SearchSession oneArchiveSubject = new SearchSession("hinge", Collections.singletonList(fix), false);
        check(!SearchSession.restore(oneArchiveSubject.snapshot()).collectionScoped(),
            "a subject with one archive keeps its subject identity");
        eq("", BrowseCatalog.scopeEdition(fix, catalog), "a unique collection search does not show redundant edition metadata");
        Book older = book("old", "iFixit in English", "", "eng", "/content/ifixit_older", "2024-12", false, false);
        eq(fix.edition(), BrowseCatalog.scopeEdition(fix, Arrays.asList(fix, older)), "same-title results retain edition metadata");
        String narrowQuery = SearchSession.articleQuery(restored.articleGroups().get(0), restored.query(), 0);
        check(narrowQuery.contains("books.id=ifixit") && !narrowQuery.contains("books.id=diy"),
            "the restored Kiwix request uses only the chosen archive");
        String subjectQuery = SearchSession.articleQuery(broader.articleGroups().get(0), broader.query(), 0);
        check(subjectQuery.contains("books.id=ifixit") && subjectQuery.contains("books.id=diy"),
            "the broader search keeps both subject archives");
        check(!SearchSession.restore(new SearchSession("hinge").snapshot()).scoped(),
            "a library-wide search stays wide across a restart");
        ok("Books & guides classification and scoped search persistence");
    }

    private static Book book(String id, String title, String summary, String language, String path, String updated,
                             boolean wiki, boolean video) {
        return new Book(id, title, summary, "name", language, "tags", path, updated, wiki, false, video);
    }

    private static List<String> titles(List<Row> rows) {
        List<String> titles = new ArrayList<>();
        for (Row row : rows) titles.add(row.title);
        return titles;
    }

    private static void localMatches() throws Exception {
        Book water = book("id1", "Water Treatment Library", "Resources about water collection and purification", "eng",
            "/content/zimgit-water_en_2024-08", "2024-08-29T00:00:00Z", false, false);
        Book ted = book("id2", "TED ted-ed", "A collection of TED videos about ted-ed", "eng,ara,zho",
            "/content/ted_mul_ted-ed_2026-09", "2026-09-10T00:00:00Z", false, true);
        Book wiki = book("id3", "Wikipedia", "The free encyclopedia", "eng", "/content/wikipedia_en_all_maxi_2026-02",
            "2026-02-15T00:00:00Z", true, true);
        Book czech = book("id4", "Wikipedie", "Volná encyklopedie", "ces", "/content/wikipedia_cs_all_nopic_2026-01",
            "2026-01-02T00:00:00Z", true, false);
        Book undated = book("id5", "Undated", "", "eng", "/content/undated_en_all", "", false, false);
        List<Book> books = Arrays.asList(water, ted, wiki, czech, undated);
        eq("English · Aug 2024", water.edition(), "language and month");
        eq("Multiple languages · Sep 2026", ted.edition(), "a multilingual collection");
        eq("English · Full edition · Feb 2026", wiki.edition(), "the picture variant");
        check(czech.edition().endsWith("· Without pictures · Jan 2026"), "a collection without pictures: " + czech.edition());
        eq("English", undated.edition(), "no picture variant and no date");

        eq(Collections.singletonList("id1"), ids(SearchSession.collectionRows(books, "water treatment")), "a title match");
        eq(Collections.singletonList("id1"), ids(SearchSession.collectionRows(books, "water treatment library")),
            "the catalog's own title is matched");
        eq(Collections.emptyList(), ids(SearchSession.collectionRows(books, "purification plant")), "the whole term must occur");
        eq(Collections.singletonList("id3"), ids(SearchSession.collectionRows(books, "encyclopedia")), "a summary match");
        eq(Arrays.asList("id1", "id3", "id5"), ids(SearchSession.collectionRows(books, "english")),
            "an edition match lists every English collection");
        eq(Collections.singletonList("id3"), ids(SearchSession.collectionRows(books, "feb 2026")), "the edition's month");
        eq(Collections.emptyList(), ids(SearchSession.collectionRows(books, "maxi")), "the archive name is not searched");
        Row row = SearchSession.collectionRows(books, "ted-ed").get(0);
        eq("TED ted-ed", row.title, "the row's title");
        eq("A collection of TED videos about ted-ed", row.detail, "and the catalog's summary");
        eq("", row.note, "a matching collection shows two lines as in the approved design");
        eq(Icon.VIDEOS, row.icon, "a video collection carries the film");
        eq(Icon.WIKIPEDIA, SearchSession.collectionRows(books, "wikipedia").get(0).icon, "a Wikipedia edition carries the W");
        Row bare = SearchSession.collectionRows(books, "undated").get(0);
        eq("", bare.detail, "a collection without a summary shows its title");
        eq("", bare.note, "and nothing more");

        Region world = new Region("20261130", "http://h/pmtiles/20261130.pmtiles", new double[] {-180, -85, 180, 85}, 15, true);
        Region czechia = new Region("cz_20261130_z15", "http://h/pmtiles/cz.pmtiles", new double[] {12, 48.5, 18.9, 51.1}, 15, false);
        List<Region> regions = Arrays.asList(world, czechia);
        eq("World overview", Region.name("20261130", true), "world coverage");
        eq("World overview", Region.name("world", true), "whichever source holds it");
        eq("Czechia", Region.name("cz_20261130_z15", false), "a country code becomes the country");
        eq("20261130", Region.name("20261130", false), "an id without a country code");
        eq("XX", Region.name("xx_region", false), "an unknown country code is shown as its code, as the prototype does");
        eq("ab region", Region.name("ab-region", false), "an id that does not start with a country code keeps its words");
        eq(Collections.singletonList("Czechia"), titles(SearchSession.mapRows(regions, "czechia")), "a region by name");
        eq(Arrays.asList("World overview", "Czechia"), titles(SearchSession.mapRows(regions, "maps")), "maps names every region");
        eq(Collections.singletonList("World overview"), titles(SearchSession.mapRows(regions, "world")), "the world overview");
        eq(Collections.emptyList(), titles(SearchSession.mapRows(regions, "prague")), "nothing matches a place the coverage does not name");
        eq("World map coverage", SearchSession.mapRows(regions, "world").get(0).detail, "the world row's line");
        eq("Offline regional map", SearchSession.mapRows(regions, "czechia").get(0).detail, "a region row's line");
        eq(Icon.MAP, SearchSession.mapRows(regions, "czechia").get(0).icon, "maps carry the atlas");

        List<List<Book>> groups = SearchSession.languageGroups(books);
        List<Integer> sizes = new ArrayList<>();
        for (List<Book> group : groups) sizes.add(group.size());
        eq(Arrays.asList(3, 1, 1), sizes, "one group per catalog language, in first-seen order");
        eq("/search?pattern=water+treatment&format=xml&userlang=en&pageLength=12&start=12&books.id=id1&books.id=id3&books.id=id5",
            SearchSession.articleQuery(groups.get(0), "water treatment", 12), "the Kiwix search of one language group");
        eq("/search?pattern=a%26b%3Fc&format=xml&userlang=en&pageLength=12&start=0&books.id=id2",
            SearchSession.articleQuery(groups.get(1), "a&b?c", 0), "the query is encoded");
        eq("http://h:8090/search?pattern=aspirin&format=xml&userlang=en&pageLength=12&start=0&books.id=id2",
            NomadAddress.endpoint(URI.create("http://h:8090"), SearchSession.articleQuery(groups.get(1), "aspirin", 0)).toString(),
            "resolved against the Kiwix service");
        eq("/api/drug-reference/search?q=low-dose+aspirin&limit=12&offset=24", SearchSession.medicineQuery("low-dose aspirin", 24),
            "the medicine search of one page");

        List<Book> sorted = new ArrayList<>(Arrays.asList(wiki, water, book("b", "Ápple", "", "eng", "/content/b", "", false, false),
            book("a", "apple", "", "eng", "/content/a", "", false, false)));
        SearchSession.sortByTitle(sorted);
        eq(Arrays.asList("a", "b", "id1", "id3"), ids(SearchSession.collectionRows(sorted, "")), "collections sort by title, case-insensitively");
        ok("collection and map matching, language groups and request paths");
    }

    private static void editionLine() {
        SearchSession session = new SearchSession("aspirin");
        session.add(Type.ARTICLES, Collections.<SearchSession.Feed>emptyList(), Arrays.asList(
            new Row("/content/wikipedia_en_all_maxi_2026-02/Aspirin", "Aspirin", "Wikipedia", "", Icon.WIKIPEDIA),
            new Row("/content/wikibooks_en_all_nopic_2026-10/Structural_Biochemistry/Aspirin", "Structural Biochemistry/Aspirin", "Wikibooks", "", Icon.BOOK),
            new Row("/content/wikibooks_en_all_maxi_2026-10/Structural_Biochemistry/Aspirin", "Structural Biochemistry/Aspirin", "Wikibooks", "", Icon.BOOK),
            new Row("/content/medlineplus.gov_en_all_2025-01/a", "Aspirin: MedlinePlus Drug Information", "MedlinePlus", "", Icon.BOOK)));
        Pane pane = session.pane(Type.ARTICLES);
        run(session, pane, Action.MORE);
        List<Row> rows = session.showing(pane);
        eq("Wikipedia", rows.get(0).detail, "an article with a unique title and source shows only its source");
        eq("Wikibooks · without pictures, 2026-10", rows.get(1).detail, "same-title articles name their edition");
        eq("Wikibooks · full edition, 2026-10", rows.get(2).detail, "each its own");
        eq("", rows.get(2).note, "the edition is the second line, as in the approved design");
        eq("Structural Biochemistry/Aspirin, Wikibooks · full edition, 2026-10", rows.get(2).description(), "one line for a screen reader");
        eq("Aspirin: MedlinePlus Drug Information, MedlinePlus", rows.get(3).description(), "a unique article reads title and source");
        eq("without pictures, 2026-10", SearchSession.editionName("/content/wikipedia_en_medicine_nopic_2026-10/A"), "without pictures");
        eq("full edition, 2026-01", SearchSession.editionName("/content/wikipedia_cs_all_maxi_2026-01/A"), "full edition");
        eq("wikibooks_en_all", SearchSession.editionName("/content/wikibooks_en_all/A"), "no variant and no date gives the archive");
        eq("a", SearchSession.editionName("/content/a/2026-01"), "a date is read from the archive name only");
        eq("short", SearchSession.editionName("short"), "a path without an archive");
        eq("2026-01", SearchSession.editionName("/content/wikipedia_en_all_MAXI_2026-01/A"), "the variant is case-sensitive, the date is not lost");
        ok("same-title articles show their edition");
    }

    private static void savedState() {
        Scripted feed = new Scripted("labels", "Medicine labels").page(0, labels(12, true, 0, 9)).fails(12);
        SearchSession session = new SearchSession("aspirin");
        Pane pane = search(session, Type.LABELS, feed);
        run(session, pane, Action.INITIAL);
        run(session, pane, Action.MORE);
        eq(6, session.showing(pane).size(), "six after one More");
        run(session, pane, Action.MORE);
        eq(9, session.showing(pane).size(), "nine after two");
        eq(Collections.singletonList(0), feed.asked, "More shows rows already loaded without reading");
        run(session, pane, Action.MORE);
        eq(Arrays.asList(0, 12), feed.asked, "the third More reads the next page");
        eq(9, session.showing(pane).size(), "which fails, so nothing is added");
        eq("More medicine labels couldn’t be loaded.", session.status(pane), "and says so");
        pane.expanded = true;
        session.choose(Type.LABELS);
        session.select(Type.LABELS, "2");

        byte[] snapshot = session.snapshot();
        check(snapshot.length < 4096, "the saved state is small: " + snapshot.length + " bytes");
        SearchSession back = SearchSession.restore(snapshot);
        check(back != null && back != session, "the saved state restores to a copy");
        Scripted again = new Scripted("labels", "Medicine labels").page(12, labels(12, true, 9, 3));
        back.reconnect(Collections.<SearchSession.Feed>emptyList(), again);
        Pane restored = back.pane(Type.LABELS);
        eq(ids(session.showing(pane)), ids(back.showing(restored)), "the same rows in the same order");
        eq(12, restored.limit, "the shown count");
        check(restored.expanded, "the open disclosure");
        eq(Type.LABELS, back.visible().type, "the chosen list");
        eq(Type.LABELS, back.selectedType(), "and the list of the opened result");
        eq("2", back.selectedRow(), "the opened result");
        eq("More medicine labels couldn’t be loaded.", back.status(restored), "the message");
        Cursor cursor = restored.cursors.get("labels");
        eq(12, cursor.offset, "the source's position");
        check(cursor.failed && cursor.started && cursor.more, "and its state");
        check(!back.busy(restored), "a restored list is not loading");
        eq(Collections.emptyList(), back.unstarted(), "sources already read are not read again");
        run(back, restored, Action.RETRY);
        eq(Collections.singletonList(12), again.asked, "a retry after restoring continues from the failed offset");
        eq(12, back.showing(restored).size(), "the rows arrive");
        eq(Collections.emptyList(), back.failures(restored), "and the failure is cleared");

        // Reconnecting to a library with other sources keeps the known ones' positions and starts the new ones.
        SearchSession mixed = new SearchSession("aspirin");
        Pane mixedPane = search(mixed, Type.ARTICLES, new Scripted("eng", "Wikipedia").page(0, page(12, true, "A", "B", "C")),
            new Scripted("ces", "Wikipedie").fails(0));
        run(mixed, mixedPane, Action.INITIAL);
        Scripted ces = new Scripted("ces", "Wikipedie").page(0, page(12, true, "C1"));
        Scripted spa = new Scripted("spa", "Wikipedia en español").page(0, page(12, true, "S1"));
        mixed.reconnect(Arrays.asList(new Scripted("eng", "Wikipedia"), spa, ces), null);
        eq(12, mixedPane.cursors.get("eng").offset, "a source that is still there keeps its position");
        check(!mixedPane.cursors.get("spa").started, "a new source starts unread");
        eq(Arrays.asList("eng", "spa", "ces"), new ArrayList<>(mixedPane.cursors.keySet()), "sources in their new order");
        eq(1, mixed.unstarted().size(), "only the new source is unread");
        eq(Collections.singletonList("Wikipedie"), mixed.failures(mixedPane), "a source that failed stays failed");
        run(mixed, mixedPane, Action.INITIAL);
        run(mixed, mixedPane, Action.RETRY);
        eq(Collections.singletonList(0), ces.asked, "the failed source is retried at its offset");
        eq(Arrays.asList("A", "B", "C", "S1", "C1"), ids(mixedPane.rows), "the late pages join in the order they arrive");
        check(SearchSession.restore(null) == null && SearchSession.restore(new byte[] {1, 2, 3}) == null,
            "an unreadable snapshot restores nothing");
        check(back.wired(), "a restored copy has its sources attached by reconnect");
        SearchSession bare = SearchSession.restore(snapshot);
        check(!bare.wired(), "before that it has none");
        eq(ids(session.showing(pane)), ids(bare.showing(bare.pane(Type.LABELS))), "and can still be drawn from its saved rows");
        eq("", bare.status(bare.pane(Type.LABELS)), "without reading anything");
        check(bare.unstarted().isEmpty(), "and starts no load on its own");
        int asked = feed.asked.size();
        run(bare, bare.pane(Type.LABELS), Action.MORE);
        eq(asked, feed.asked.size(), "a More on a copy without sources reads nothing");
        ok("saved results restore with their rows, positions and choice");
    }

    /** One read-only pass over the installed server: its catalog, a search per language group and one medicine page. */
    private static void live(URI server) throws Exception {
        Matcher service = Pattern.compile("\"service_name\":\"nomad_kiwix_server\"[^}]*").matcher(
            text(NomadAddress.endpoint(server, "/api/system/services").toURL().openConnection().getInputStream()));
        check(service.find(), "the server lists its Kiwix service");
        // The service gives its port either as custom_url or, when that is null, as ui_location.
        Matcher port = Pattern.compile("\"(custom_url|ui_location)\":\"([0-9]+)\"").matcher(service.group());
        check(port.find(), "with a port");
        System.out.println("     Kiwix port from " + port.group(1));
        URI kiwix = NomadAddress.service(server, port.group(2));
        check(kiwix != null, "the Kiwix service address resolves");
        String catalog = text(NomadAddress.endpoint(kiwix, "/catalog/v2/entries?count=100&start=0").toURL().openConnection().getInputStream());
        List<Book> books = new ArrayList<>();
        Matcher entry = Pattern.compile("<entry>(.*?)</entry>", Pattern.DOTALL).matcher(catalog);
        while (entry.find()) {
            String block = entry.group(1);
            Matcher link = Pattern.compile("href=\"([^\"]*?/content/[^\"]*)\"").matcher(block);
            if (!link.find()) continue;
            books.add(new Book(field(block, "id").replaceFirst("^urn:uuid:", ""), field(block, "title"), field(block, "summary"),
                field(block, "name"), field(block, "language"), field(block, "tags"), link.group(1), "", false, false,
                field(block, "tags").contains("_videos:yes")));
        }
        check(books.size() > 0, "the catalog lists collections");
        SearchSession.sortByTitle(books);
        liveDiscovery(kiwix, books);
        liveWikipedia(kiwix, books);
        List<List<Book>> languages = SearchSession.languageGroups(books);
        int answered = 0, refused = 0, largest = 0;
        List<String> report = new ArrayList<>();
        for (List<Book> group : languages) {
            HttpURLConnection search = (HttpURLConnection)
                NomadAddress.endpoint(kiwix, SearchSession.articleQuery(group, "aspirin", 0)).toURL().openConnection();
            int code = search.getResponseCode();
            String body = text(code == 200 ? search.getInputStream() : search.getErrorStream());
            search.disconnect();
            check(code == 200 && body.contains("<channel>") || code == 400,
                "language group " + group.get(0).language + " answers a search with " + code);
            if (code == 200) {
                answered++;
                if (group.size() > largest) {
                    largest = group.size();
                    check(body.contains("<item>"), "the largest language group has hits for aspirin");
                }
            } else refused++;
            String[] codes = group.get(0).language.split(",");
            report.add(codes[0] + (codes.length > 1 ? "+" + (codes.length - 1) : "") + " " + group.size() + "→" + code);
        }
        check(answered >= 1, "at least one language group answers a search");
        HttpURLConnection medicine = (HttpURLConnection)
            NomadAddress.endpoint(server, SearchSession.medicineQuery("aspirin", 0)).toURL().openConnection();
        String results = text(medicine.getInputStream());
        medicine.disconnect();
        check(results.contains("\"results\""), "the medicine search returns its results");
        groups++;
        System.out.println("ok   live read of " + server + ": " + books.size() + " collections in " + languages.size()
            + " language groups (" + report + "), medicine search answered");
    }

    private static void liveDiscovery(URI kiwix, List<Book> books) throws Exception {
        Book ted = installed(books, "ted_mul_ted-ed");
        Book urban = installed(books, "urban-prepper_en_all");
        Book wiki = installed(books, "wikipedia_en_all");
        Book fix = installed(books, "ifixit_en_all");
        if (ted != null) {
            HttpURLConnection request = (HttpURLConnection) NomadAddress.endpoint(kiwix,
                SearchSession.articleQuery(Collections.singletonList(ted), "cockroach", 0)).toURL().openConnection();
            try {
                if (request.getResponseCode() == 400) {
                    String body = text(request.getErrorStream());
                    check(body.contains("Two or more books in different languages"), "TED title fallback is triggered by language conflict");
                    String suggestions = text(NomadAddress.endpoint(kiwix,
                        SearchSession.videoSuggestionQuery(ted, "cockroach")).toURL().openStream());
                    Matcher item = Pattern.compile("\\\"path\\\"\\s*:\\s*\\\"(the-cockroach-beatbox)\\\"").matcher(suggestions);
                    check(item.find(), "TED title lookup returned a playable item");
                    SearchSession.Hit hit = SearchSession.videoSuggestion(ted, "path", "The cockroach beatbox", item.group(1));
                    Page direct = SearchSession.articlePage(Collections.singletonList(hit), 0, 1);
                    Page global = SearchSession.partition(ted, direct, true);
                    eq(direct.rows.get(0).id, global.rows.get(0).id, "direct TED and Library resolve the same archive and path");
                    String page = text(NomadAddress.endpoint(kiwix, global.rows.get(0).id).toURL().openStream());
                    check(page.contains("<video") && page.contains("<source"), "the item declares media");
                }
            } finally { request.disconnect(); }
        }
        if (urban != null) {
            Page clips = livePage(kiwix, urban, "water", 0, true);
            check(!clips.rows.isEmpty(), "Urban Prepper video items");
            check(BrowseCatalog.books(books, BrowseCatalog.Shelf.GUIDES).contains(urban)
                && BrowseCatalog.books(books, BrowseCatalog.Shelf.VIDEOS).contains(urban), "video also accessible through guides");
            check(clips.rows.stream().allMatch(row -> SearchSession.videoItem(urban, row.id)), "all clips belong to the requested archive");
        }
        Book med = installed(books, "wikipedia_en_medicine");
        if (med != null) {
            Page aspirin = livePage(kiwix, med, "aspirin", 0, false);
            check(!aspirin.rows.isEmpty() && aspirin.rows.stream().allMatch(row -> row.id.startsWith(med.path + "/")),
                "Health search includes a WikiMed article on aspirin");
        }
        if (wiki != null) {
            Page first = livePage(kiwix, wiki, "water", 0, false);
            check(first.more, "Wikipedia water has another page");
            check(livePage(kiwix, wiki, "water", first.count, false).rows.size() > 0, "next Wikipedia page");
        }
        if (fix != null) {
            Page repairs = livePage(kiwix, fix, "hinge", 0, false);
            check(repairs.rows.stream().anyMatch(row -> row.id.contains("/Guide/")), "iFixit guides stay articles");
        }
    }

    private static Book installed(List<Book> books, String name) {
        for (Book book : books) if (name.equals(book.name)) return book;
        return null;
    }

    private static Page livePage(URI base, Book book, String q, int offset, boolean video) throws IOException {
        String path = SearchSession.articleQuery(Collections.singletonList(book), q, offset);
        String xml = text(NomadAddress.endpoint(base, path).toURL().openStream());
        Matcher items = Pattern.compile("<item>(.*?)</item>", Pattern.DOTALL).matcher(xml);
        List<SearchSession.Hit> hits = new ArrayList<>();
        while (items.find()) hits.add(new SearchSession.Hit(field(items.group(1), "title"),
            field(items.group(1), "link"), book.title));
        return SearchSession.partition(book, SearchSession.articlePage(hits, offset,
            SearchSession.articleTotal(field(xml, "opensearch:totalResults"))), video);
    }

    private static String field(String block, String tag) {
        Matcher found = Pattern.compile("<" + tag + ">(.*?)</" + tag + ">", Pattern.DOTALL).matcher(block);
        return found.find() ? found.group(1) : "";
    }

    private static String text(InputStream in) throws IOException {
        try (InputStream input = in) {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            for (int count; (count = input.read(buffer)) != -1; ) out.write(buffer, 0, count);
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }
}
