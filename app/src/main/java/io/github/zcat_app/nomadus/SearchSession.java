package io.github.zcat_app.nomadus;

import static io.github.zcat_app.nomadus.ReaderText.tr;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.OutputStream;
import java.io.Serializable;
import java.io.UncheckedIOException;
import java.text.Collator;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.MissingResourceException;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * One search: its result lists, where each source is in its paging, and the rules for
 * loading more. It has no Android classes, so the host checks in checks/SearchChecks.java run it.
 *
 * <p>The rules follow the WebView prototype's search.js. A list shows the first occurrence of each
 * result identity. A source's position counts the raw records it returned, because NOMAD repeats
 * records across medicine-label pages. A failed page keeps its position for a retry. One More may
 * look ahead through three server pages when a page holds only repeats.
 */
final class SearchSession implements Serializable {
    /** Results a list shows at first, and adds with each More. */
    static final int BATCH = 3;
    /** Records requested in one server page. */
    static final int PAGE = 12;
    /** Server pages one More may read when earlier ones hold only repeats. */
    static final int LOOKAHEAD = 3;

    private static final long serialVersionUID = 1L;
    private static final Map<String, String> ISO_LANGUAGE_TAGS = isoLanguageTags();
    private static final Pattern DATE = Pattern.compile("[0-9]{4}-[0-9]{2}$");
    private static final Pattern GROUPED_TOTAL = Pattern.compile("[0-9]{1,3}(,[0-9]{3})+");

    enum Type {
        ARTICLES("Articles", "Article"), VIDEOS("Videos", "Video"), LABELS("Medicine labels", "Medicine label"),
        COLLECTIONS("Collections", "Collection"), MAPS("Maps", "Map");

        final String label, one;
        Type(String label, String one) { this.label = label; this.one = one; }
        String message(String template) {
            // A leading category is a heading. German nouns also retain capitals mid-sentence.
            String category = tr(label);
            if (!tr(template).startsWith("%1$s") && ReaderText.selected() != ReaderLanguage.GERMAN)
                category = category.toLowerCase(ReaderText.locale());
            return ReaderText.format(template, category);
        }
        boolean local() { return this == COLLECTIONS || this == MAPS; }
    }

    enum Action { INITIAL, MORE, RETRY }

    static final class LanguageRestriction extends IOException {
        private static final long serialVersionUID = 1L;
    }

    static final class EditionRemoved extends IOException {
        private static final long serialVersionUID = 1L;
    }

    /** The medallion a result row shows. */
    enum Icon { BOOK, WIKIPEDIA, HEALTH, MAP, VIDEOS }

    /** One result as the reader sees it. */
    static final class Row implements Serializable {
        private static final long serialVersionUID = 1L;
        /** What makes this result the same result as another one from the same source. */
        final String id;
        final String title, detail;
        /** A third line, such as an edition. Empty when there is none. */
        final String note;
        final Icon icon;

        Row(String id, String title, String detail, String note, Icon icon) {
            this.id = id;
            this.title = title == null ? "" : title;
            this.detail = detail == null ? "" : detail;
            this.note = note == null ? "" : note;
            this.icon = icon;
        }

        // Preserve the distinction between reader-supplied labels and arbitrary source text
        // when an already loaded search is redisplayed in another language.
        private boolean fallbackTitle, fallbackSource, mapRegion, global;
        private String generic;
        Label medicine; // Original grouped identity, before localization and comma spacing.

        private static Row map(String id, boolean global) {
            Row row = new Row(id, Region.name(id, global), global ? tr("World map coverage") : tr("Offline regional map"),
                "", Icon.MAP);
            row.mapRegion = true;
            row.global = global;
            return row;
        }

        Row localized() {
            if (mapRegion) return map(id, global);
            if (generic != null) {
                Row localized = new Row(id, fallbackTitle ? tr("Medicine label") : title,
                    generic.isEmpty() ? tr("Medicine label") : ReaderText.format("Generic name · %1$s", generic), note, icon);
                localized.medicine = medicine;
                return localized;
            }
            if (fallbackTitle || fallbackSource) return new Row(id, fallbackTitle ? tr("Article") : title,
                fallbackSource ? tr("Library article") : detail, note, icon);
            return this;
        }

        /** The same result with its second line replaced. */
        private Row detailed(String detail) { return new Row(id, title, detail, note, icon); }

        /** The row in one line, for a screen reader. */
        String description() {
            if (detail.isEmpty() && note.isEmpty()) return title;
            if (detail.isEmpty() || note.isEmpty())
                return ReaderText.format("%1$s, %2$s", title, detail.isEmpty() ? note : detail);
            return ReaderText.format("%1$s, %2$s, %3$s", title, detail, note);
        }
    }

    /** One paged source of a list. */
    interface Feed {
        /** Names this source's saved position across reconnects. */
        String key();
        /** The collections it searches, named when it cannot be searched. */
        List<String> names();
        /** The catalog language of an article feed, when known. */
        default String language() { return ""; }
        /** Whether discovery has a usable endpoint for this source. Retry can look for it again. */
        default boolean available() { return true; }
        /** Reads one server page of raw records, starting at the given offset. */
        Page read(int offset) throws IOException;
    }

    /** One server page. {@code count} is its raw record count, including records the list drops. */
    static final class Page {
        final List<Row> rows;
        final int count;
        final boolean more, titlesOnly;
        Page(List<Row> rows, int count, boolean more) {
            this(rows, count, more, false);
        }
        Page(List<Row> rows, int count, boolean more, boolean titlesOnly) {
            this.titlesOnly = titlesOnly;
            this.rows = rows;
            this.count = count;
            this.more = more;
        }
    }

    /** Where a source is in its paging. */
    static final class Cursor implements Serializable {
        private static final long serialVersionUID = 1L;
        /** Raw records this source has returned so far. */
        int offset;
        boolean more = true, failed, started, languageRestricted, titlesOnly, removed;

    }

    /** One result list, with its rows, its sources' positions and how many rows it shows. */
    static final class Pane implements Serializable {
        private static final long serialVersionUID = 1L;
        /** The key a list without sources keeps its rows under. */
        private static final String LOCAL = "";
        final Type type;
        /**
         * What each source has returned, in the order the source gave it and keyed by feed. A list's
         * rows follow this order whatever order the sources answer in, so the reader's own language
         * is not pushed down by a smaller one that answers first.
         */
        final LinkedHashMap<String, ArrayList<Row>> pages = new LinkedHashMap<>();
        /** Language of each article feed, including feeds with retained rows after rediscovery. */
        LinkedHashMap<String, String> articleLanguages;
        /** Each source's position, keyed by feed. */
        final LinkedHashMap<String, Cursor> cursors = new LinkedHashMap<>();
        /** Every row of the list, each identity once. Rebuilt whenever a page arrives. */
        transient ArrayList<Row> rows = new ArrayList<>();
        /** The rows the reader has seen, in display order. Later pages cannot displace them. */
        ArrayList<String> published = new ArrayList<>();
        /** Rows shown so far. */
        int limit = BATCH;
        /** Whether the "couldn't be searched" disclosure is open. */
        boolean expanded;
        transient List<Feed> feeds = new ArrayList<>();
        transient Set<String> seen = new LinkedHashSet<>();
        transient boolean busy, inside;
        transient String note = "";
        transient String notePrefix;

        String message() {
            if ("unavailableCount".equals(note))
                return ReaderText.quantity(ReaderText.Count.STILL_UNAVAILABLE, Integer.parseInt(notePrefix));
            return notePrefix == null ? tr(note) : ReaderText.format(note, notePrefix);
        }
        transient int run;
        int attempts, before;
        Action pending;
        ArrayList<String> attemptKeys, waitingKeys;

        Pane(Type type) {
            this.type = type;
            if (type == Type.VIDEOS) limit = 4;
        }
    }

    /** Mixed search uses the same published pages as scoped search. Index stays local to the pane. */
    static final class Match {
        final Pane pane;
        final int index;
        final Row row;
        Match(Pane pane, int index, Row row) {
            this.pane = pane;
            this.index = index;
            this.row = row;
        }
        String key() { return pane.type.name() + "\n" + row.id; }
    }

    enum Order { RELEVANCE, AZ, ZA }

    synchronized List<Match> mixed(int mask, Order order) {
        List<List<Match>> lists = new ArrayList<>();
        int longest = 0;
        for (Pane pane : panes) {
            if (mask != 0 && (mask & (1 << pane.type.ordinal())) == 0) continue;
            List<Match> matches = new ArrayList<>();
            // Scoped editions sort every fetched title before taking the visible batch.
            boolean allTitles = editions() && order != Order.RELEVANCE;
            for (Row row : allTitles ? pane.rows : showing(pane))
                matches.add(new Match(pane, matches.size(), allTitles ? row.localized() : row));
            longest = Math.max(longest, matches.size());
            lists.add(matches);
        }
        List<Match> result = new ArrayList<>();
        for (int i = 0; i < longest; i++)
            for (List<Match> list : lists) if (i < list.size()) result.add(list.get(i));
        if (order != Order.RELEVANCE) {
            Collator names = Collator.getInstance(ReaderText.locale());
            names.setStrength(Collator.PRIMARY);
            result.sort((a, b) -> order == Order.AZ ? names.compare(a.row.title, b.row.title)
                : names.compare(b.row.title, a.row.title));
            if (editions()) {
                int limit = shown(pane(Type.ARTICLES));
                if (result.size() > limit) result.subList(limit, result.size()).clear();
            }
        }
        return result;
    }

    /** Empty describes only the selected sources that actually answered. Failed sources
     * retain their named disclosure or retry control, even when other sources returned rows. */
    synchronized String mixedStatus(int mask) {
        boolean answered = false, failed = false, results = false, retrying = false;
        int selectedTypes = 0;
        for (Pane pane : panes) {
            if (mask != 0 && (mask & (1 << pane.type.ordinal())) == 0) continue;
            selectedTypes |= 1 << pane.type.ordinal();
            if (pane.pending == Action.RETRY) retrying = true;
            else if (pane.busy || unstarted(pane)) return tr("Searching…");
            results |= shown(pane) > 0 || moreVisible(pane);
            answered |= pane.type.local() || any(pane, cursor -> cursor.started && !cursor.failed);
            failed |= failedSources(pane) > 0;
        }
        // Per-source notices announce a retry. Don't also announce empty or unavailable.
        if (retrying || results) return "";
        // The video pane already names the total outage beside its retry button.
        if (!answered) return failed && selectedTypes == (1 << Type.VIDEOS.ordinal())
            ? "" : tr("No searchable sources are available.");
        return failed ? tr("No matches in the sources that responded.") : tr("No matches. Try another search.");
    }

    synchronized String notice(Pane pane) {
        if (pane.inside) return "";
        if (pane.type != Type.ARTICLES && pane.pending != Action.RETRY && failedSources(pane) > 0) {
            boolean repeated = "The source is still unavailable.".equals(pane.note);
            if (pane.type == Type.VIDEOS && shown(pane) == 0 && failedSources(pane) == pane.feeds.size())
                return tr(repeated ? "Still couldn’t search videos." : "Couldn’t search videos.");
            // Several archives can share a catalog title. Keep all cursor keys for retry.
            String names = String.join(", ", new LinkedHashSet<>(failures(pane)));
            return ReaderText.format(repeated ? "Still couldn’t search %1$s." : "Couldn’t search %1$s.", names);
        }
        return pane.message();
    }

    synchronized String countLabel(Pane pane) {
        int count = shown(pane);
        boolean incomplete = !pane.type.local()
            && (failedSources(pane) > 0 || busy(pane) || unstarted(pane) || !attached);
        if (count == 0 && incomplete) return "(—)";
        return "(" + ReaderText.number(count) + (incomplete || moreVisible(pane) ? "+" : "") + ")";
    }

    synchronized List<String> titlesOnly(Pane pane) {
        List<String> names = new ArrayList<>();
        for (Feed feed : pane.feeds)
            if (included(feed.key()) && pane.cursors.get(feed.key()).titlesOnly) {
                if (editions()) names.add(choiceName(feed.key()));
                else names.addAll(feed.names());
            }
        return names;
    }

    private final String query;
    private final ArrayList<Pane> panes = new ArrayList<>();
    private ArrayList<ArrayList<Book>> articleGroups;
    private final ArrayList<Book> articleScope;
    private final boolean collectionScope;
    // Null for non-edition searches. An empty set searches all editions in this session's snapshot.
    private LinkedHashSet<String> editionKeys;

    static SearchSession editions(String query, List<Book> books, boolean direct, Set<String> selected) {
        SearchSession search = new SearchSession(query, books, direct);
        search.editionKeys = new LinkedHashSet<>(selected);
        search.committed = new LinkedHashSet<>(selected);
        List<List<Book>> groups = new ArrayList<>();
        for (Book book : books) groups.add(java.util.Collections.singletonList(book));
        search.rememberArticleGroups(groups);
        return search;
    }

    // A section has one cursor per archive, even when the visible choices group them by subject.
    BrowseCatalog.Shelf shelf;
    boolean sectionLabels;
    byte[] previousSearch;
    private LinkedHashSet<String> committed;
    private int originalLimit;
    private Order originalOrder;

    synchronized Order broaderOrder() { return originalOrder == null ? Order.RELEVANCE : originalOrder; }

    synchronized boolean selectionChanged() {
        return editions() && !editionKeys.equals(committed == null ? java.util.Collections.emptySet() : committed);
    }

    synchronized void revertSelection() {
        editionKeys = committed == null ? new LinkedHashSet<>() : new LinkedHashSet<>(committed);
        updateSelection(Math.max(originalLimit, BATCH));
    }

    private String group(String key) {
        if (shelf == BrowseCatalog.Shelf.GUIDES && !collectionScope)
            for (Book book : articleScope) if (book.feedKey().equals(key)) return BrowseCatalog.subject(book).name();
        return key;
    }

    List<String> choices() {
        Set<String> keys = new LinkedHashSet<>();
        if (shelf == BrowseCatalog.Shelf.GUIDES && !collectionScope) {
            for (BrowseCatalog.Shelf subject : BrowseCatalog.Shelf.values())
                if (subject.isSubject() && !BrowseCatalog.books(articleScope, subject).isEmpty()) keys.add(subject.name());
        } else {
            for (Book book : articleScope) {
                keys.add(book.feedKey());
                if (sectionLabels && book.wikiMed()) keys.add("labels");
            }
            if (sectionLabels) keys.add("labels");
        }
        List<String> result = new ArrayList<>(keys);
        if (shelf != null && shelf != BrowseCatalog.Shelf.GUIDES)
            result.sort((a,b) -> choiceName(a).compareToIgnoreCase(choiceName(b)));
        return result;
    }

    String sourceName(Book book) {
        if (shelf == null) return book.editionName();
        String name = BrowseCatalog.sourceTitle(book, articleScope);
        return book.generalWikipedia() || book.wikiMed() ? name + " · " + book.sourceLanguage() : name;
    }

    /** Display-ready filter text. A source title can itself be a reader catalog key. */
    String filterLabel(Object choice) {
        return choice instanceof Type ? tr(((Type) choice).label) : choiceName((String) choice);
    }

    String choiceName(String key) {
        if ("labels".equals(key)) return tr("Medicine labels");
        for (Book book : articleScope) if (book.feedKey().equals(key)) {
            if (book.health) return BrowseCatalog.sourceTitle(book, articleScope);
            return sourceName(book);
        }
        return tr(BrowseCatalog.Shelf.valueOf(key).title);
    }

    boolean editions() { return editionKeys != null; }

    synchronized Set<String> editionSelection() { return new LinkedHashSet<>(editionKeys); }

    private boolean included(String key) {
        return !editions() || editionKeys.isEmpty() || editionKeys.contains(group(key));
    }

    synchronized void checkEdition(Book book, boolean checked) {
        checkEdition(book.feedKey(), checked);
    }

    synchronized void checkEdition(String key, boolean checked) {
        checkEdition(key, checked, Order.RELEVANCE);
    }

    synchronized void checkEdition(String key, boolean checked, Order order) {
        if (!selectionChanged()) {
            originalLimit = pane(Type.ARTICLES).limit;
            originalOrder = order;
        }
        if (checked) editionKeys.add(key);
        else editionKeys.remove(key);
        updateSelection(BATCH);
    }

    private void updateSelection(int limit) {
        Pane pane = pane(Type.ARTICLES);
        pane.published.clear();
        pane.limit = limit;
        collect(pane);
        if (!pane.busy) publish(pane);
    }

    synchronized boolean editionChoice(Book book) { return editionChoice(book.feedKey()); }

    synchronized boolean editionChoice(String key) {
        if (editionKeys.contains(key)) return true;
        Pane pane = pane(Type.ARTICLES);
        for (String id : pane.cursors.keySet())
            if (key.equals(group(id)) && (pane.cursors.get(id).failed || !pane.pages.get(id).isEmpty())) return true;
        return false;
    }

    synchronized boolean showEditionFilter() {
        if (collectionScope) return false;
        if (!editionKeys.isEmpty()) return true;
        int available = 0;
        for (String key : choices()) if (editionChoice(key) && ++available > 1) return true;
        return false;
    }

    synchronized String editionCount(Book book) { return editionCount(book.feedKey()); }

    synchronized String editionCount(String key) {
        Pane pane = pane(Type.ARTICLES);
        int count = 0;
        boolean unknown = false, more = false;
        for (String id : pane.cursors.keySet()) {
            if (!key.equals(group(id))) continue;
            Cursor cursor = pane.cursors.get(id);
            count += pane.pages.get(id).size();
            unknown |= !cursor.started || cursor.failed;
            more |= cursor.more;
        }
        if (count == 0 && (unknown || more)) return "(—)";
        return "(" + ReaderText.number(count) + (more || unknown ? "+" : "") + ")";
    }

    synchronized boolean removed(Book book) {
        Cursor cursor = pane(Type.ARTICLES).cursors.get(book.feedKey());
        return cursor != null && cursor.removed;
    }

    synchronized List<String> editionFailures() {
        List<String> failed = new ArrayList<>();
        Pane pane = pane(Type.ARTICLES);
        for (Book book : articleScope) {
            Cursor cursor = pane.cursors.get(book.feedKey());
            if (included(book.feedKey()) && cursor.failed && !unsupported(cursor)) failed.add(sourceName(book));
        }
        if (sectionLabels && included("labels") && pane.cursors.get("labels").failed) failed.add(tr("Medicine labels"));
        return failed;
    }

    private boolean unsupported(Cursor cursor) {
        return shelf != null && !collectionScope && cursor.languageRestricted;
    }

    synchronized List<String> unsupportedSources() {
        List<String> names = new ArrayList<>();
        Pane pane = pane(Type.ARTICLES);
        for (Book book : articleScope)
            if (included(book.feedKey()) && unsupported(pane.cursors.get(book.feedKey()))) names.add(sourceName(book));
        return names;
    }

    synchronized String editionStatus() {
        Pane pane = pane(Type.ARTICLES);
        if (pane.pending == Action.RETRY) return tr("Retrying…");
        if (pane.busy || unstarted(pane)) return tr("Searching…");
        List<String> failed = editionFailures();
        if (!failed.isEmpty()) {
            if (collectionScope) return tr(removed(articleScope.get(0)) ? "This edition is no longer available."
                : "Couldn’t search this edition.");
            int total = 0;
            for (String id : pane.cursors.keySet()) if (included(id)) total++;
            if ((sectionLabels || shelf != null) && failed.size() == total && shown(pane) == 0)
                return tr("Couldn’t search this section.");
            return ReaderText.format("Unavailable: %1$s", String.join(", ", failed));
        }
        if (shown(pane) == 0 && !moreVisible(pane)) {
            if (!unsupportedSources().isEmpty()) return tr("No matches in the sources that responded.");
            return tr("No matches. Try another search.");
        }
        return pane.message();
    }

    /** The list the reader chose, by type name. Empty until they choose one. */
    private String chosen = "", selected = "";
    private transient boolean abandoned, attached = true;

    SearchSession(String query) { this(query, null, false); }

    SearchSession(String query, List<Book> articleScope, boolean collectionScope) {
        this.query = query;
        this.articleScope = articleScope == null ? null : new ArrayList<>(articleScope);
        this.collectionScope = collectionScope;
    }

    List<Book> articleScope() {
        return articleScope == null ? null : new ArrayList<>(articleScope);
    }

    boolean scoped() { return articleScope != null; }

    boolean collectionScoped() { return collectionScope; }

    String query() { return query; }

    synchronized void rememberArticleGroups(List<List<Book>> groups) {
        articleGroups = new ArrayList<>();
        for (List<Book> group : groups) articleGroups.add(new ArrayList<>(group));
    }

    synchronized List<List<Book>> articleGroups() {
        List<List<Book>> groups = new ArrayList<>();
        if (articleGroups != null)
            for (List<Book> group : articleGroups) groups.add(new ArrayList<>(group));
        return groups;
    }

    /** Local lookups are complete immediately. Keep a checked type available for the
     * next search even when it has no matches, without adding empty choices by default. */
    void addLocalMatches(List<Book> books, List<Region> regions, int selectedTypes) {
        String term = query.toLowerCase(Locale.ROOT);
        List<Row> collections = collectionRows(books, term);
        if (!collections.isEmpty() || (selectedTypes & (1 << Type.COLLECTIONS.ordinal())) != 0)
            add(Type.COLLECTIONS, new ArrayList<>(), collections);
        List<Row> maps = mapRows(regions, term);
        if (!maps.isEmpty() || (selectedTypes & (1 << Type.MAPS.ordinal())) != 0)
            add(Type.MAPS, new ArrayList<>(), maps);
    }

    /** Adds one result list. A list with sources pages through them; one without shows its local rows. */
    synchronized void add(Type type, List<Feed> feeds, List<Row> local) {
        Pane pane = new Pane(type);
        pane.feeds = new ArrayList<>(feeds);
        pane.pages.put(Pane.LOCAL, new ArrayList<>(local));
        wire(pane);
        publish(pane);
        panes.add(pane);
    }

    /** Connects saved results to a library that was discovered again. Each source keeps its rows and position. */
    synchronized void reconnect(List<Feed> articles, Feed medicine) {
        reconnect(articles, new ArrayList<>(), medicine);
    }

    synchronized void reconnect(List<Feed> articles, List<Feed> videos, Feed medicine) {
        for (Pane pane : panes) {
            pane.feeds = new ArrayList<>();
            if (pane.type == Type.ARTICLES) pane.feeds.addAll(articles);
            else if (pane.type == Type.VIDEOS) pane.feeds.addAll(videos);
            else if (pane.type == Type.LABELS && medicine != null) pane.feeds.add(medicine);
            wire(pane);
        }
        attached = true;
    }

    /** Connects a list to its sources. Each known source keeps its rows and position; a new one starts empty. */
    private void wire(Pane pane) {
        LinkedHashMap<String, Cursor> cursors = new LinkedHashMap<>();
        LinkedHashMap<String, ArrayList<Row>> pages = new LinkedHashMap<>();
        for (Feed feed : pane.feeds) {
            if (pane.type == Type.ARTICLES) {
                if (pane.articleLanguages == null) pane.articleLanguages = new LinkedHashMap<>();
                pane.articleLanguages.put(feed.key(), feed.language());
            }
            Cursor saved = pane.cursors.get(feed.key());
            Cursor cursor = saved == null ? new Cursor() : saved;
            if (!feed.available()) cursor.started = cursor.failed = true;
            cursors.put(feed.key(), cursor);
            pages.put(feed.key(), pane.pages.get(feed.key()) == null ? new ArrayList<>() : pane.pages.get(feed.key()));
        }
        // Rows of a source the library no longer has stay at the end of the list.
        for (Map.Entry<String, ArrayList<Row>> left : pane.pages.entrySet())
            if (!pages.containsKey(left.getKey())) pages.put(left.getKey(), left.getValue());
        pane.cursors.clear();
        pane.cursors.putAll(cursors);
        pane.pages.clear();
        pane.pages.putAll(pages);
        collect(pane);
        pane.busy = pane.inside = false;
        pane.notePrefix = null;
        pane.note = "";
    }

    /** Library relevance gives each feed one turn per rank. The feed map fixes tie order
     * independently of response timing. Published rows stay pinned across paging and retries. */
    private void collect(Pane pane) {
        Map<String, Row> ordered = new LinkedHashMap<>();
        if ((!scoped() || editions()) && (pane.type == Type.ARTICLES || pane.type == Type.VIDEOS)) {
            List<Iterator<Row>> feeds = new ArrayList<>();
            for (Map.Entry<String, ArrayList<Row>> page : pane.pages.entrySet())
                if (included(page.getKey()) && !page.getValue().isEmpty()) feeds.add(page.getValue().iterator());
            while (!feeds.isEmpty()) {
                for (Iterator<Row> feed : feeds) {
                    Row row = feed.next();
                    ordered.putIfAbsent(row.id, row);
                }
                feeds.removeIf(feed -> !feed.hasNext());
            }
        } else {
            for (List<Row> page : pane.pages.values())
                for (Row row : page) ordered.putIfAbsent(row.id, row);
        }
        pane.seen = new LinkedHashSet<>(ordered.keySet());
        pane.rows = new ArrayList<>(ordered.size());
        if (pane.published != null) {
            for (String id : pane.published) {
                Row row = ordered.remove(id);
                if (row != null) pane.rows.add(row);
            }
        }
        pane.rows.addAll(ordered.values());
    }

    private static void publish(Pane pane) {
        if (pane.published == null) pane.published = new ArrayList<>();
        for (int i = pane.published.size(); i < Math.min(pane.rows.size(), pane.limit); i++)
            pane.published.add(pane.rows.get(i).id);
    }

    synchronized List<Pane> panes() { return new ArrayList<>(panes); }

    /** Whether sources are attached. A restored copy shows its saved rows but has none until {@link #reconnect}. */
    synchronized boolean wired() { return attached; }

    synchronized Pane pane(Type type) {
        for (Pane pane : panes) if (pane.type == type) return pane;
        return null;
    }

    /** The list on screen: the one the reader chose, else the first with results or still searching. */
    synchronized Pane visible() {
        Pane choice = null;
        if (!chosen.isEmpty()) try { choice = pane(Type.valueOf(chosen)); }
        catch (IllegalArgumentException gone) { chosen = ""; }
        if (choice != null) return choice;
        for (Pane pane : panes) if (!pane.rows.isEmpty() || unstarted(pane)) return pane;
        return panes.isEmpty() ? null : panes.get(0);
    }

    /** Whether any of the list's sources is in the given state. Sources the library no longer has do not count. */
    private static boolean any(Pane pane, java.util.function.Predicate<Cursor> state) {
        for (Feed feed : pane.feeds) if (state.test(pane.cursors.get(feed.key()))) return true;
        return false;
    }

    private static boolean unstarted(Pane pane) { return any(pane, cursor -> !cursor.started); }

    synchronized boolean needsInitial(Pane pane) { return !pane.busy && unstarted(pane); }

    /** The reader chose a list. It stays on screen even when it has no results. */
    synchronized void choose(Type type) { chosen = type.name(); }

    /** Lists whose sources have not been read yet, for example after the screen was recreated. */
    synchronized List<Pane> unstarted() {
        List<Pane> waiting = new ArrayList<>();
        for (Pane pane : panes) if (unstarted(pane)) waiting.add(pane);
        return waiting;
    }

    /** Opens or closes a list's "couldn't be searched" disclosure. It stays as the reader left it. */
    synchronized void expand(Pane pane, boolean open) { pane.expanded = open; }

    /** Remembers the result the reader opened, so the screen can return to it. */
    synchronized void select(Type type, String rowId) { selected = type.name() + "\n" + rowId; }

    /** The type of the list holding the result the reader opened. */
    synchronized Type selectedType() { return selected.isEmpty() ? null : Type.valueOf(selected.substring(0, selected.indexOf('\n'))); }

    /** The identity of the result the reader opened last. */
    synchronized String selectedRow() { return selected.isEmpty() ? "" : selected.substring(selected.indexOf('\n') + 1); }

    // The load protocol. SearchLoader drives it; every method is a no-op once the search is left.

    /** Starts a load. Returns its number, or -1 when a load is already running. */
    synchronized int begin(Pane pane, Action action) {
        if (abandoned || pane.busy || (pane.pending != null && pane.pending != action)) return -1;
        if (pane.pending == null) {
            pane.pending = action;
            pane.attempts = 0;
            pane.before = shown(pane);
            if (action == Action.MORE) pane.limit = pane.before + BATCH;
        }
        pane.busy = true;
        pane.notePrefix = null;
        pane.note = action == Action.RETRY ? "Retrying…" : "";
        pane.inside = action == Action.RETRY && pane.type == Type.ARTICLES;
        return ++pane.run;
    }

    synchronized Action pending(Pane pane) { return pane.pending; }

    /** Only an explicitly selected collection offers Retry for Kiwix's language restriction. */
    private boolean retryable(Cursor cursor) {
        return cursor.failed && !unsupported(cursor) && (editions() || collectionScope || !cursor.languageRestricted);
    }

    synchronized boolean hasRetryableFailure(Pane pane) { return any(pane, this::retryable); }

    /** The sources a load reads next. */
    synchronized List<Feed> targets(Pane pane, Action action) {
        List<Feed> targets = new ArrayList<>();
        if (abandoned) return targets;
        if (pane.waitingKeys != null) {
            for (Feed feed : pane.feeds) {
                if (pane.waitingKeys.contains(feed.key())
                    && (action != Action.RETRY || retryable(pane.cursors.get(feed.key())))) targets.add(feed);
            }
            return targets;
        }
        // Rows loaded earlier can already fill a More; then nothing is read.
        if (action == Action.MORE && pane.rows.size() >= pane.limit) return targets;
        for (Feed feed : pane.feeds) {
            Cursor cursor = pane.cursors.get(feed.key());
            boolean take = action == Action.RETRY ? retryable(cursor)
                : action == Action.INITIAL ? !cursor.started : cursor.more && !cursor.failed;
            if (take && (action == Action.INITIAL || included(feed.key()))) targets.add(feed);
        }
        trackAttempt(pane, targets);
        return targets;
    }

    private static void trackAttempt(Pane pane, List<Feed> feeds) {
        pane.attemptKeys = new ArrayList<>();
        for (Feed feed : feeds) pane.attemptKeys.add(feed.key());
        pane.waitingKeys = new ArrayList<>(pane.attemptKeys);
    }

    synchronized int offset(Pane pane, Feed feed) { return pane.cursors.get(feed.key()).offset; }

    /** Applies one page that was read. */
    synchronized void delivered(Pane pane, Feed feed, int run, Page page) {
        if (!current(pane, run)) return;
        ArrayList<Row> fresh = new ArrayList<>();
        for (Row row : page.rows) if (pane.seen.add(row.id)) fresh.add(row);
        pane.pages.get(feed.key()).addAll(fresh);
        collect(pane);
        Cursor cursor = pane.cursors.get(feed.key());
        cursor.titlesOnly |= page.titlesOnly;
        cursor.offset += page.count;
        cursor.more = page.more && page.count > 0;
        cursor.failed = cursor.removed = false;
        cursor.languageRestricted = false;
        cursor.started = true;
        if (pane.waitingKeys != null) pane.waitingKeys.remove(feed.key());
    }

    /** Records that a page could not be read. The source keeps its position for a retry. */
    synchronized void failed(Pane pane, Feed feed, int run, Exception cause) {
        if (!current(pane, run)) return;
        Cursor cursor = pane.cursors.get(feed.key());
        cursor.failed = true;
        cursor.removed = cause instanceof EditionRemoved;
        cursor.languageRestricted = cause instanceof LanguageRestriction;
        cursor.started = true;
        if (pane.waitingKeys != null) pane.waitingKeys.remove(feed.key());
    }

    /**
     * Called once every source of an attempt has reported. Returns the sources of the next attempt,
     * or none when the load has ended or was left. The caller then ends it with {@link #end}.
     */
    synchronized List<Feed> settled(Pane pane, Action action, int run, List<Feed> attempt) {
        List<Feed> next = new ArrayList<>();
        if (!current(pane, run)) return next;
        pane.attempts++;
        if (pane.rows.size() < pane.limit && pane.attempts < LOOKAHEAD) {
            for (Feed feed : pane.feeds) {
                Cursor cursor = pane.cursors.get(feed.key());
                boolean attempted = pane.attemptKeys == null ? attempt.contains(feed) : pane.attemptKeys.contains(feed.key());
                if (attempted && included(feed.key()) && cursor.more && !cursor.failed) next.add(feed);
            }
        }
        trackAttempt(pane, next);
        return next;
    }

    /** Ends a load that has nothing left to read, and sets what it tells the reader. */
    synchronized void end(Pane pane, Action action, int run) {
        if (!current(pane, run)) return;
        publish(pane);
        pane.pending = null;
        pane.attemptKeys = pane.waitingKeys = null;
        pane.busy = pane.inside = false;
        pane.notePrefix = null;
        pane.note = "";
        boolean anyFailed = failedSources(pane) > 0, canRead = any(pane, cursor -> cursor.more && !cursor.failed);
        if (action == Action.MORE && pane.rows.size() == pane.before) {
            if (canRead) pane.note = "These pages contained no new results. Choose More to keep looking.";
            else if (!anyFailed) pane.note = "You’ve reached the end of these results.";
        }
        if (action == Action.RETRY && anyFailed && !editions()) {
            if (pane.type == Type.ARTICLES) {
                List<String> unavailable = collectionScope ? failures(pane) : articleFailures(pane).unavailable;
                int count = unavailable.size();
                if (count == 1) {
                    pane.notePrefix = unavailable.get(0);
                    pane.note = "%1$s is still unavailable.";
                }
                else if (count == 2) pane.note = "Both collections are still unavailable.";
                else if (count > 2) {
                    pane.notePrefix = Integer.toString(count);
                    pane.note = "unavailableCount";
                }
                pane.inside = true;
            } else {
                pane.note = "The source is still unavailable.";
            }
        }
    }

    /** Whether a load is still the list's current one. */
    synchronized boolean current(Pane pane, int run) { return !abandoned && pane.run == run; }

    /** Drops the search. Pages that arrive later are ignored. */
    synchronized void abandon() {
        abandoned = true;
        interruptReads();
    }

    private transient Set<Thread> readers;

    /** A queued page belongs to one run. Check and register in the same critical section. */
    synchronized boolean beginRead(Pane pane, int run) {
        return current(pane, run) && beginRead();
    }

    /** Manufacturer lookups are tied to the search, not a particular page load. */
    synchronized boolean beginRead() {
        if (abandoned) return false;
        if (readers == null) readers = new LinkedHashSet<>();
        readers.add(Thread.currentThread());
        return true;
    }

    synchronized void endRead() {
        if (readers != null) readers.remove(Thread.currentThread());
    }

    private void interruptReads() {
        if (readers != null) for (Thread reader : readers) reader.interrupt();
    }

    /** Stops the loads in flight, for a screen that is recreated. Sources not read yet start again. */
    synchronized void pause() {
        for (Pane pane : panes) if (pane.busy) {
            pane.busy = pane.inside = false;
            pane.notePrefix = null;
            pane.note = "";
            pane.run++;
        }
    }

    // What the screen shows.

    /** Rows shown before the current or last load began. */
    synchronized int before(Pane pane) { return pane.before; }

    synchronized boolean busy(Pane pane) { return pane.busy; }

    private static int shown(Pane pane) { return pane.published.size(); }

    /** The rows on screen now. Articles that share a title and a source say which edition they are. */
    synchronized List<Row> showing(Pane pane) {
        Map<String, Integer> titles = new HashMap<>();
        if (pane.type == Type.ARTICLES)
            for (Row row : pane.rows) titles.merge(row.title + "\n" + row.detail, 1, Integer::sum);
        List<Row> out = new ArrayList<>();
        for (int i = 0; i < shown(pane); i++) {
            Row row = pane.rows.get(i);
            boolean repeated = pane.type == Type.ARTICLES && titles.get(row.title + "\n" + row.detail) > 1;
            row = row.localized();
            out.add(repeated && row.medicine == null ? row.detailed(row.detail + " · " + editionName(row.id)) : row);
        }
        return out;
    }

    /** How many of the list's sources could not be searched. A source may hold many collections. */
    private static int failedSources(Pane pane) {
        int failed = 0;
        for (Feed feed : pane.feeds) if (pane.cursors.get(feed.key()).failed) failed++;
        return failed;
    }

    /** Names of the collections whose source could not be searched. */
    synchronized List<String> failures(Pane pane) {
        List<String> names = new ArrayList<>();
        for (Feed feed : pane.feeds) if (pane.cursors.get(feed.key()).failed) names.addAll(feed.names());
        return names;
    }

    static final class ArticleFailures {
        final List<String> restricted = new ArrayList<>(), unavailable = new ArrayList<>();
        String explanation = "";

        String summary() {
            int count = restricted.size() + unavailable.size();
            if (unavailable.isEmpty())
                return ReaderText.quantity(ReaderText.Count.SKIPPED, count);
            if (restricted.isEmpty())
                return ReaderText.quantity(ReaderText.Count.UNAVAILABLE, count);
            return ReaderText.quantity(ReaderText.Count.NOT_SEARCHED, count);
        }

        boolean empty() { return restricted.isEmpty() && unavailable.isEmpty(); }
    }

    /** A snapshot of the warning, including only languages that contributed matches. */
    synchronized ArticleFailures articleFailures(Pane pane) {
        ArticleFailures failures = new ArticleFailures();
        for (Feed feed : pane.feeds) {
            Cursor cursor = pane.cursors.get(feed.key());
            if (cursor.failed) (cursor.languageRestricted ? failures.restricted : failures.unavailable).addAll(feed.names());
        }
        if (failures.restricted.isEmpty()) return failures;
        List<String> languages = resultLanguages(pane);
        if (!languages.isEmpty()) {
            String names = languages.get(0);
            if (languages.size() == 2) names = ReaderText.format("%1$s and %2$s", names, languages.get(1));
            if (languages.size() > 2) {
                int last = languages.size() - 1;
                names = ReaderText.format("%1$s, and %2$s", String.join(", ", languages.subList(0, last)), languages.get(last));
            }
            failures.explanation = ReaderText.format("%1$s collections returned results.", names);
        }
        if (!failures.explanation.isEmpty()) failures.explanation += " ";
        failures.explanation += failures.restricted.size() == 1
            ? tr("Kiwix couldn’t search the collection listed here because it contains multiple languages.")
            : ReaderText.format("Kiwix couldn’t search the %1$d collections listed here because each contains multiple languages.", failures.restricted.size());
        return failures;
    }

    private static List<String> resultLanguages(Pane pane) {
        Set<String> names = new LinkedHashSet<>();
        if (pane.articleLanguages != null) {
            for (Map.Entry<String, ArrayList<Row>> page : pane.pages.entrySet()) {
                String tag = pane.articleLanguages.get(page.getKey());
                if (page.getValue().isEmpty() || tag == null || tag.contains(",")
                    || "mul".equals(tag) || "und".equals(tag) || "zxx".equals(tag)) continue;
                String localeTag = ISO_LANGUAGE_TAGS.getOrDefault(tag, tag);
                String display = Locale.forLanguageTag(localeTag).getDisplayLanguage(ReaderText.locale());
                if (!display.isEmpty() && !display.equalsIgnoreCase(tag)) names.add(display);
            }
        }
        return new ArrayList<>(names);
    }

    private static Map<String, String> isoLanguageTags() {
        Map<String, String> tags = new HashMap<>();
        for (String code : Locale.getISOLanguages()) {
            try {
                tags.put(Locale.forLanguageTag(code).getISO3Language(), code);
            } catch (MissingResourceException unknown) {
                // This locale has no ISO 639-2 code.
            }
        }
        return tags;
    }

    /** The line under the list. Empty when there is nothing to say. */
    synchronized String status(Pane pane) {
        if (!pane.inside && !pane.note.isEmpty()) return pane.message();
        if (shown(pane) > 0)
            return pane.type == Type.LABELS && failedSources(pane) > 0 ? tr("More medicine labels couldn’t be loaded.") : "";
        if (pane.busy || unstarted(pane)) return tr("Searching…");
        // A list could not be searched when every one of its sources failed. One source may hold many collections.
        int failed = failedSources(pane);
        if (failed > 0 && failed == pane.feeds.size()) return ReaderText.format("%1$s couldn’t be searched.", tr(pane.type.label));
        return pane.type.message("No %1$s found in the sources that responded.");
    }

    /** What a retry of the articles sources says, shown under its Retry button. */
    synchronized String retryNote(Pane pane) { return pane.inside ? pane.message() : ""; }

    /** Whether the list's More button is on screen. A list that has no result yet and is still searching offers none. */
    synchronized boolean moreVisible(Pane pane) {
        if (pane.pending == Action.MORE) return true;
        if (shown(pane) == 0 && (pane.busy || unstarted(pane))) return false;
        if (pane.rows.size() > shown(pane)) return true;
        for (Feed feed : pane.feeds) {
            Cursor cursor = pane.cursors.get(feed.key());
            if (included(feed.key()) && cursor.more && !cursor.failed) return true;
        }
        return false;
    }

    /** A copy that survives a process restart. Sources are not saved; {@link #reconnect} attaches them again. */
    synchronized byte[] snapshot() {
        try (ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
            writeTo(bytes);
            return bytes.toByteArray();
        } catch (IOException impossible) {
            throw new UncheckedIOException(impossible);
        }
    }

    synchronized void writeTo(OutputStream destination) throws IOException {
        ObjectOutputStream out = new ObjectOutputStream(destination);
        out.writeObject(this);
        out.flush();
    }

    /** Restores a {@link #snapshot}, or returns null when it cannot be read. */
    static SearchSession restore(byte[] snapshot) {
        return snapshot == null ? null : readFrom(new ByteArrayInputStream(snapshot));
    }

    static SearchSession readFrom(InputStream source) {
        try (ObjectInputStream in = new ObjectInputStream(source)) {
            SearchSession search = (SearchSession) in.readObject();
            // A saved copy keeps its rows and can be drawn, but reads nothing until its sources are attached.
            for (Pane pane : search.panes) {
                pane.feeds = new ArrayList<>();
                if (pane.type == Type.ARTICLES && pane.articleLanguages == null && search.articleGroups != null) {
                    // Older snapshots stored the groups and pages but no language map. Recover it
                    // before rediscovery can replace a group whose results are still on screen.
                    pane.articleLanguages = new LinkedHashMap<>();
                    for (List<Book> group : search.articleGroups) {
                        if (!group.isEmpty()) pane.articleLanguages.put(articleFeedKey(group), group.get(0).language);
                    }
                }
                boolean legacyOrder = pane.published == null;
                search.collect(pane);
                if (legacyOrder) publish(pane);
                pane.busy = pane.inside = false;
                pane.notePrefix = null;
                pane.note = "";
                pane.run = 0;
            }
            search.attached = false;
            return search;
        } catch (IOException | ClassNotFoundException | ClassCastException unreadable) {
            return null;
        }
    }

    // Turning what the server returns into rows. These have no Android classes either.

    /** One article hit as Kiwix reports it. */
    static final class Hit {
        final String title, link, book;
        Hit(String title, String link, String book) { this.title = title; this.link = link; this.book = book; }
    }

    /** One medicine-label record as NOMAD reports it. */
    static final class Label implements Serializable {
        private static final long serialVersionUID = 1L;
        final String id, brand, generic;
        Label(String id, String brand, String generic) { this.id = id; this.brand = brand; this.generic = generic; }
    }

    /** Builds the page a search hit list makes. Only a full page may have more. */
    static Page articlePage(List<Hit> hits, int offset, long total) {
        List<Row> rows = new ArrayList<>();
        for (Hit hit : hits) {
            String path = contentPath(hit.link);
            if (path == null) continue;
            String title = hit.title == null ? "" : hit.title, book = hit.book == null ? "" : hit.book;
            Row row = new Row(path, title.isEmpty() ? tr("Article") : title, book.isEmpty() ? tr("Library article") : book,
                "", "Wikipedia".equals(book) ? Icon.WIKIPEDIA : Icon.BOOK);
            row.fallbackTitle = title.isEmpty();
            row.fallbackSource = book.isEmpty();
            rows.add(row);
        }
        return new Page(rows, hits.size(), hits.size() == PAGE && (total <= 0 || (long) offset + hits.size() < total));
    }

    /** Kiwix can include thousands separators in the OpenSearch total. */
    static long articleTotal(String text) {
        String total = text.trim();
        if (GROUPED_TOTAL.matcher(total).matches()) total = total.replace(",", "");
        try { return Long.parseLong(total); }
        catch (NumberFormatException unknown) { return 0; }
    }

    /**
     * Builds the page a medicine search makes. The list keeps only records with a numeric label ID,
     * but the source's position moves by every record the page returned.
     */
    static Page medicinePage(List<Label> labels) {
        return medicinePage(labels, PAGE);
    }

    static Page medicinePage(List<Label> labels, int limit) {
        List<Row> rows = new ArrayList<>();
        for (Label label : labels) {
            if (label.id == null || !label.id.matches("[0-9]+")) continue;
            String brand = label.brand == null ? "" : label.brand, generic = label.generic == null ? "" : label.generic;
            Row row = new Row(label.id, !brand.isEmpty() ? brand : !generic.isEmpty() ? generic : tr("Medicine label"),
                generic.isEmpty() ? tr("Medicine label") : ReaderText.format("Generic name · %1$s", generic.replaceAll(",\\s*", ", ")),
                "", Icon.HEALTH);
            row.medicine = new Label(label.id, brand, generic);
            row.fallbackTitle = brand.isEmpty() && generic.isEmpty();
            row.generic = generic.replaceAll(",\\s*", ", ");
            rows.add(row);
        }
        return new Page(rows, labels.size(), labels.size() == limit);
    }

    /**
     * The path of an article inside its collection. Kiwix returns root-relative links, sometimes
     * with a reverse-proxy prefix; a link that leads somewhere else gives null.
     */
    static String contentPath(String link) {
        if (link == null) return null;
        String value = link.trim();
        int scheme = value.indexOf("://");
        if (scheme >= 0) {
            int host = value.indexOf('/', scheme + 3);
            value = host < 0 ? "" : value.substring(host);
        } else if (!value.startsWith("/")) value = "/" + value;
        int end = value.indexOf('?');
        if (end >= 0) value = value.substring(0, end);
        end = value.indexOf('#');
        if (end >= 0) value = value.substring(0, end);
        int content = value.indexOf("/content/");
        return content < 0 ? null : value.substring(content);
    }

    /**
     * Which edition of a collection an article is from: its picture variant and month when the
     * archive name has them, else the archive name.
     */
    static String editionName(String path) {
        String[] parts = path.split("/");
        String archive = parts.length > 2 ? parts[2] : path;
        String variant = archive.contains("_maxi_") ? tr("full edition") : archive.contains("_nopic_") ? tr("without pictures") : "";
        Matcher date = DATE.matcher(archive);
        String edition = (variant.isEmpty() ? "" : variant + ", ") + (date.find() ? date.group() : "");
        return edition.isEmpty() ? archive : edition;
    }

    /** Identify the particular item, not just the catalog flag. Guide pages can embed clips. */
    static boolean videoItem(Book book, String path) {
        if (!book.video || !path.startsWith(book.path + "/")) return false;
        String item = path.substring(book.path.length() + 1);
        if (item.isEmpty()) return false;
        if (book.name.startsWith("ted_")) return !item.contains("/");
        return item.startsWith("index/") || item.startsWith("watch/") || item.startsWith("videos/");
    }

    static Page partition(Book book, Page source, boolean videos) {
        List<Row> matches = new ArrayList<>();
        for (Row row : source.rows) {
            if (!row.id.startsWith(book.path + "/") || videoItem(book, row.id) != videos) continue;
            matches.add(new Row(row.id, row.title, BrowseCatalog.title(book), "",
                videos ? Icon.VIDEOS : Icon.BOOK));
        }
        return new Page(matches, source.count, source.more, source.titlesOnly);
    }

    /** Groups collections by their catalog language, in first-seen order. Kiwix searches one language per request. */
    static List<List<Book>> languageGroups(List<Book> books) {
        Map<String, List<Book>> groups = new LinkedHashMap<>();
        for (Book book : books) groups.computeIfAbsent(book.language, key -> new ArrayList<>()).add(book);
        return new ArrayList<>(groups.values());
    }

    /** Identifies an article feed by the ordered collection IDs used in saved searches. */
    static String articleFeedKey(List<Book> books) {
        StringBuilder ids = new StringBuilder();
        for (Book book : books) ids.append(ids.length() == 0 ? "" : "&").append("books.id=").append(book.id);
        return ids.toString();
    }

    /** The Kiwix search of one language group. Kiwix answers HTTP 400 when a group mixes languages. */
    static String articleQuery(List<Book> group, String query, int offset) {
        StringBuilder suffix = new StringBuilder("/search?pattern=").append(encode(query))
            .append("&format=xml&userlang=en&pageLength=").append(PAGE).append("&start=").append(offset);
        for (Book book : group) suffix.append("&books.id=").append(book.id);
        return suffix.toString();
    }

    /** The NOMAD medicine search of one page. */
    static String medicineQuery(String query, int offset) {
        return medicineQuery(query, offset, PAGE);
    }

    static String medicineQuery(String query, int offset, int limit) {
        return "/api/drug-reference/search?q=" + encode(query) + "&limit=" + limit + "&offset=" + offset;
    }

    static String videoSuggestionQuery(Book book, String term) {
        if (!book.video || book.path == null || !book.path.matches("/content/[A-Za-z0-9_.-]+")) return null;
        return "/suggest?content=" + encode(book.path.substring(9)) + "&term=" + encode(term);
    }

    static Hit videoSuggestion(Book book, String kind, String title, String path) {
        if (!"path".equals(kind) || title.trim().isEmpty() || path.isEmpty() || path.startsWith("/")) return null;
        try {
            java.net.URI relative = java.net.URI.create(path.replace(" ", "%20"));
            if (relative.isAbsolute() || relative.getRawQuery() != null || relative.getRawFragment() != null
                    || relative.getPath().contains("\\") || relative.getPath().startsWith("/")) return null;
            for (String segment : relative.getPath().split("/"))
                if (segment.equals(".") || segment.equals("..")) return null;
            return new Hit(suggestionTitle(title), book.path + "/" + relative.toASCIIString(), book.title);
        } catch (IllegalArgumentException malformed) { return null; }
    }

    /** Kiwix XML-escapes the value in its suggestion JSON. This is plain text, so
     * preserve literal tags and decode ampersands last to avoid a second pass. */
    private static String suggestionTitle(String title) {
        return title.replace("&quot;", "\"").replace("&apos;", "'").replace("&#39;", "'")
            .replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&");
    }

    private static String encode(String value) {
        try {
            return java.net.URLEncoder.encode(value, "UTF-8");
        } catch (java.io.UnsupportedEncodingException alwaysSupported) {
            throw new IllegalArgumentException(alwaysSupported);
        }
    }

    /** Collections whose title, summary or edition contains the lowercase term. */
    static List<Row> collectionRows(List<Book> books, String term) {
        List<Row> rows = new ArrayList<>();
        for (Book book : books) if (book.matches(term))
            rows.add(new Row(book.id, book.title, book.summary, "", book.icon()));
        return rows;
    }

    /** Map regions whose name contains the lowercase term, with "maps" naming all of them. */
    static List<Row> mapRows(List<Region> regions, String term) {
        List<Row> rows = new ArrayList<>();
        for (Region region : regions) if ((ReaderText.format("maps %1$s", region.displayName())).toLowerCase(Locale.ROOT).contains(term))
            rows.add(Row.map(region.id, region.global));
        return rows;
    }

    /** Puts collections in title order, as the catalog lists them for the reader. */
    static void sortByTitle(List<Book> books) {
        Collator order = Collator.getInstance(ReaderText.locale());
        books.sort((a, b) -> order.compare(a.title, b.title));
    }
}
