package io.github.zcat_app.nomadus;

import static io.github.zcat_app.nomadus.ReaderText.tr;

import android.util.Xml;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserException;

import java.io.IOException;
import java.io.StringReader;
import java.net.URI;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** A library-wide search on a connected library, with the server sources its result lists read. */
final class NomadSearch {
    private NomadSearch() {}

    /** A new search. Its lists start reading once the screen asks for the sources not read yet. */
    static SearchSession open(NomadLibrary library, String query, int selectedTypes) {
        SearchSession search = new SearchSession(query);
        List<List<Book>> groups = SearchSession.languageGroups(library.books);
        search.rememberArticleGroups(groups);
        Sources sources = new Sources(library, query, groups);
        if (!sources.articles.isEmpty())
            search.add(SearchSession.Type.ARTICLES, sources.articles, Collections.emptyList());
        if (!sources.videos.isEmpty())
            search.add(SearchSession.Type.VIDEOS, sources.videos, Collections.emptyList());
        // Labels get a list when they are installed, or when the check failed, so the reader can retry.
        if (library.labels || library.labelsUnchecked)
            search.add(SearchSession.Type.LABELS, Collections.<SearchSession.Feed>singletonList(medicine(library, query)),
                Collections.<SearchSession.Row>emptyList());
        search.addLocalMatches(library.books, library.regions, selectedTypes);
        return search;
    }

    static SearchSession openEditions(NomadLibrary library, String query, List<Book> books,
                                       boolean direct, java.util.Set<String> selected) {
        SearchSession search = SearchSession.editions(query, books, direct, selected);
        search.add(SearchSession.Type.ARTICLES, articles(library, query, search.articleGroups(), true), Collections.emptyList());
        return search;
    }

    static SearchSession openSection(NomadLibrary library, String query, List<Book> books, boolean direct,
                                     java.util.Set<String> selected, BrowseCatalog.Shelf shelf, boolean labels) {
        List<Book> ordered = new ArrayList<>(books);
        if (shelf != null) ordered.sort(java.util.Comparator.comparingInt((Book b) -> rank(b, shelf))
            .thenComparing(b -> BrowseCatalog.title(b).replace('-', ' '), String.CASE_INSENSITIVE_ORDER));
        SearchSession search = SearchSession.editions(query, ordered, direct, selected);
        search.shelf = shelf;
        search.sectionLabels = labels;
        search.add(SearchSession.Type.ARTICLES, sectionFeeds(library, search), Collections.emptyList());
        return search;
    }

    private static int rank(Book book, BrowseCatalog.Shelf shelf) {
        if (shelf == BrowseCatalog.Shelf.ALL) {
            if (book.generalWikipedia() && !book.selection() && book.language.startsWith("en")) return 0;
            if (book.wikiMed()) return 2;
        }
        if (shelf == BrowseCatalog.Shelf.GUIDES && book.name.startsWith("wikiversity_")) return 0;
        if (shelf == BrowseCatalog.Shelf.GUIDES && book.name.startsWith("wikibooks_")) return 2;
        if (shelf == BrowseCatalog.Shelf.REPAIR && book.name.startsWith("ifixit_")) return 0;
        if (book.name.startsWith("ted_mul_ted-ed")) return 3;
        if (book.name.startsWith("ted_mul_ted-conference")) return 4;
        if (book.name.startsWith("urban-prepper_")) return shelf == BrowseCatalog.Shelf.VIDEOS ? 5 : 1;
        return 6;
    }

    private static List<SearchSession.Feed> sectionFeeds(NomadLibrary library, SearchSession search) {
        List<SearchSession.Feed> feeds = new ArrayList<>();
        for (List<Book> group : search.articleGroups()) {
            Articles feed = new Articles(library, group, search.query(), true);
            feed.videosOnly = search.shelf == BrowseCatalog.Shelf.VIDEOS;
            feeds.add(feed);
        }
        if (search.sectionLabels) {
            List<Book> scope = search.articleScope();
            int position = !scope.isEmpty() && scope.get(0).wikiMed() ? 1 : 0;
            feeds.add(position, new Medicine(library.server, search.query(), 6));
        }
        return feeds;
    }

    /** A subject or archive search uses only the selected books and exposes its article pane. */
    static SearchSession openScoped(NomadLibrary library, String query, List<Book> scope, boolean collectionScope) {
        SearchSession search = new SearchSession(query, scope, collectionScope);
        List<List<Book>> groups = SearchSession.languageGroups(scope);
        search.rememberArticleGroups(groups);
        search.add(SearchSession.Type.ARTICLES, articles(library, query, groups, search.scoped()), Collections.emptyList());
        return search;
    }

    /** A catalog outage does not remove known sources or their Retry action from a restored search. */
    static void reconnect(NomadLibrary library, SearchSession search) {
        boolean keepGroups = search.scoped() || library.kiwix == null || library.catalogUnavailable;
        List<List<Book>> groups = keepGroups ? search.articleGroups() : SearchSession.languageGroups(library.books);
        if (!keepGroups) search.rememberArticleGroups(groups);
        if (search.scoped()) {
            search.reconnect(search.editions() ? sectionFeeds(library, search)
                : articles(library, search.query(), groups, true), medicine(library, search.query()));
        } else {
            Sources sources = new Sources(library, search.query(), groups);
            search.reconnect(sources.articles, sources.videos, medicine(library, search.query()));
        }
    }

    /** Group ordinary books by language. Video archives need independent fallback and retry. */
    private static final class Sources {
        final List<SearchSession.Feed> articles = new ArrayList<>(), videos = new ArrayList<>();

        Sources(NomadLibrary library, String query, List<List<Book>> groups) {
            List<Book> videoBooks = new ArrayList<>();
            for (List<Book> group : groups) {
                List<Book> texts = new ArrayList<>();
                for (Book book : group) {
                    if (book.video) videoBooks.add(book);
                    else texts.add(book);
                }
                if (!texts.isEmpty()) articles.add(new Articles(library, texts, query, false));
            }
            // Keep TED-Ed and other titled collections in the reader's displayed name order.
            videoBooks.sort((a, b) -> BrowseCatalog.title(a).replace('-', ' ').compareToIgnoreCase(
                BrowseCatalog.title(b).replace('-', ' ')));
            for (Book book : videoBooks) {
                VideoArchive archive = new VideoArchive(library, book, query);
                if (archive.mixed) articles.add(archive.feed(false));
                videos.add(archive.feed(true));
            }
        }
    }

    /** A mixed archive has two independent cursors over one index. Share its first raw page.
     * Each cursor advances by the raw result count, even when the page contains only the other kind. */
    private static final class VideoArchive {
        final Book book;
        final Articles source;
        final boolean mixed;
        private SearchSession.Page first;

        VideoArchive(NomadLibrary library, Book book, String query) {
            this.book = book;
            source = new Articles(library, Collections.singletonList(book), query, true);
            mixed = !book.name.startsWith("ted_");
        }

        private synchronized SearchSession.Page initial() throws IOException {
            if (Thread.currentThread().isInterrupted()) throw new java.io.InterruptedIOException();
            if (first == null) first = source.read(0);
            return first;
        }

        SearchSession.Feed feed(boolean videos) {
            return new SearchSession.Feed() {
                public String key() { return source.key(); }
                public String language() { return source.language(); }
                public boolean available() { return source.available(); }
                public List<String> names() { return Collections.singletonList(BrowseCatalog.title(book)); }
                public SearchSession.Page read(int offset) throws IOException {
                    SearchSession.Page raw = offset == 0 ? initial() : source.read(offset);
                    return SearchSession.partition(book, raw, videos);
                }
            };
        }
    }

    /** One source per catalog language: Kiwix refuses a search that mixes languages. */
    private static List<SearchSession.Feed> articles(NomadLibrary library, String query, List<List<Book>> groups, boolean scoped) {
        List<SearchSession.Feed> feeds = new ArrayList<>();
        for (List<Book> group : groups) feeds.add(new Articles(library, group, query, scoped));
        return feeds;
    }

    static SearchSession.Feed medicine(NomadLibrary library, String query) {
        return medicine(library.server, query);
    }

    static SearchSession.Feed medicine(URI server, String query) {
        return new Medicine(server, query, SearchSession.PAGE);
    }

    static SearchSession.Feed comparisonPicker(URI server, String query) {
        return new Medicine(server, query, MedicineComparison.PICKER_PAGE);
    }

    /** Full-text search of the collections of one language, on the Kiwix service. */
    private static final class Articles implements SearchSession.Feed {
        private final NomadLibrary library;
        private final List<Book> books;
        private final String key, query;

        private final boolean scoped;
        private boolean videosOnly;

        Articles(NomadLibrary library, List<Book> books, String query, boolean scoped) {
            this.scoped = scoped;
            this.library = library;
            this.books = books;
            this.query = query;
            key = SearchSession.articleFeedKey(books);
        }

        private void verifyEdition() throws IOException {
            if (!scoped || books.size() != 1) return;
            Book book = books.get(0);
            if ((book.generalWikipedia() || book.health)
                    && !NomadLibrary.hasEdition(library.resolveArticleBase(), book))
                throw new SearchSession.EditionRemoved();
        }

        public String key() { return key; }

        public boolean available() { return library.articleBase() != null; }

        public String language() { return books.get(0).language; }

        public List<String> names() {
            List<String> names = new ArrayList<>();
            for (Book book : books) names.add(book.title);
            return names;
        }

        public SearchSession.Page read(int offset) throws IOException {
            URI request = NomadAddress.endpoint(library.resolveArticleBase(), SearchSession.articleQuery(books, query, offset));
            String xml;
            try {
                xml = NomadLibrary.articleSearchText(request);
            } catch (NomadLibrary.HttpStatus status) {
                if (status.code == 400 || status.code == 404 || status.code == 410) verifyEdition();
                throw status;
            } catch (SearchSession.LanguageRestriction conflict) {
                verifyEdition();
                if (!scoped || books.size() != 1 || offset != 0) throw conflict;
                Book book = books.get(0);
                if (Thread.currentThread().isInterrupted()) throw new java.io.InterruptedIOException();
                String path = SearchSession.videoSuggestionQuery(book, query);
                if (path == null) throw conflict;
                List<SearchSession.Hit> suggestions = new ArrayList<>();
                try {
                    JSONArray rows = new JSONArray(NomadLibrary.text(NomadAddress.endpoint(library.resolveArticleBase(), path)));
                    for (int i = 0; i < rows.length(); i++) {
                        JSONObject row = rows.optJSONObject(i);
                        if (row == null) continue;
                        SearchSession.Hit hit = SearchSession.videoSuggestion(book, row.optString("kind"),
                            row.optString("value"), row.optString("path"));
                        if (hit != null) suggestions.add(hit);
                    }
                } catch (JSONException invalid) { throw new IOException("Invalid title results", invalid); }
                SearchSession.Page page = SearchSession.articlePage(suggestions, 0, suggestions.size());
                page = new SearchSession.Page(page.rows, page.count, false, true);
                return videosOnly ? SearchSession.partition(book, page, true) : page;
            }
            List<SearchSession.Hit> hits = new ArrayList<>();
            boolean channel = false, inChannel = false, inItem = false, inBook = false;
            long total = 0;
            try {
                XmlPullParser parser = Xml.newPullParser();
                parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true);
                parser.setInput(new StringReader(xml));
                String title = null, link = null, book = null;
                // rss > channel > item > title, link, description, book > title
                for (int event = parser.next(); event != XmlPullParser.END_DOCUMENT; event = parser.next()) {
                    int depth = parser.getDepth();
                    String name = parser.getName();
                    if (event == XmlPullParser.START_TAG) {
                        if (depth == 2 && "channel".equals(name)) {
                            channel = inChannel = true;
                        } else if (inChannel && depth == 3 && "totalResults".equals(name)) {
                            total = SearchSession.articleTotal(parser.nextText());
                        } else if (inChannel && depth == 3 && "item".equals(name)) {
                            inItem = true;
                            title = link = book = null;
                        } else if (inItem && depth == 4) {
                            if ("title".equals(name)) title = parser.nextText();
                            else if ("link".equals(name)) link = parser.nextText();
                            else if ("book".equals(name)) inBook = true;
                        } else if (inBook && depth == 5 && "title".equals(name)) {
                            book = parser.nextText();
                        }
                    } else if (event == XmlPullParser.END_TAG) {
                        if (depth == 2) inChannel = false;
                        if (depth == 4 && "book".equals(name)) inBook = false;
                        if (inItem && depth == 3 && "item".equals(name)) {
                            hits.add(new SearchSession.Hit(title, link, book));
                            inItem = false;
                        }
                    }
                }
            } catch (XmlPullParserException invalid) {
                throw new IOException("Invalid search response", invalid);
            }
            if (!channel) throw new IOException("Invalid search response");
            SearchSession.Page page = SearchSession.articlePage(hits, offset, total);
            if (scoped && books.size() == 1) {
                for (SearchSession.Row row : page.rows) {
                    if (!row.id.startsWith(books.get(0).path + "/")) {
                        verifyEdition();
                        throw new IOException("Unexpected article source");
                    }
                }
            }
            return videosOnly ? SearchSession.partition(books.get(0), page, true) : page;
        }
    }

    /** Medicine-label name search on the NOMAD server. */
    private static final class Medicine implements SearchSession.Feed {
        private final URI server;
        private final String query;

        private final int limit;

        Medicine(URI server, String query, int limit) {
            this.limit = limit;
            this.server = server;
            this.query = query;
        }

        public String key() { return "labels"; }

        public List<String> names() { return Collections.singletonList(tr("Medicine labels")); }

        public SearchSession.Page read(int offset) throws IOException {
            JSONArray results;
            try {
                results = new JSONObject(NomadLibrary.text(
                    NomadAddress.endpoint(server, SearchSession.medicineQuery(query, offset, limit)))).optJSONArray("results");
            } catch (JSONException invalid) {
                throw new IOException("Invalid medicine response", invalid);
            }
            if (results == null) throw new IOException("Invalid medicine response");
            List<SearchSession.Label> labels = new ArrayList<>();
            for (int i = 0; i < results.length(); i++) {
                JSONObject row = results.optJSONObject(i);
                Object id = row == null ? null : row.opt("id");
                labels.add(new SearchSession.Label(id == null ? "" : String.valueOf(id), string(row, "brand_name"),
                    string(row, "generic_name")));
            }
            return SearchSession.medicinePage(labels, limit);
        }

        private static String string(JSONObject row, String name) {
            Object value = row == null ? null : row.opt(name);
            return value instanceof String ? (String) value : "";
        }
    }
}
