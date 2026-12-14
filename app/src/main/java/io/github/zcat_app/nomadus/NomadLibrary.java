package io.github.zcat_app.nomadus;

import android.util.Xml;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserException;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.io.StringReader;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.text.Collator;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.regex.Pattern;

final class NomadLibrary {
    private static final Pattern WIKI_TITLE = Pattern.compile("^wikipedia(?:\\s|$)");
    private static final Pattern WIKI_NAME = Pattern.compile("^wikipedia_[a-z-]+_(?:all|100)$");
    private static final Pattern HEALTH = Pattern.compile("medic|health|patholog|wikimed|nhs|anatom");
    static final String LABELS_UNAVAILABLE = "Medicine label search is unavailable.";
    private static final String CATALOG_UNAVAILABLE = "The collection catalog is unavailable.";

    final boolean wikipedia, maps, guides, videos, health, labels;
    /** Whether medicine-label search could not be checked. Search then offers the labels with a retry. */
    final boolean labelsUnchecked;
    final boolean catalogUnavailable;
    final List<String> problems;
    /** Collections with a content link, in title order. */
    final List<Book> books;
    /** Installed map coverage: the world overview first, then regions by name. */
    final List<Region> regions;
    /** The connected NOMAD server, and its Kiwix service or null when it has none. */
    final URI server, kiwix;
    private volatile URI articleBase;

    private NomadLibrary(URI server, URI kiwix, Catalog catalog, Coverage coverage, boolean labels, List<String> problems) {
        this.server = server;
        this.kiwix = kiwix;
        this.articleBase = kiwix;
        this.wikipedia = catalog.wikipedia;
        this.maps = !coverage.regions.isEmpty();
        this.guides = catalog.guides;
        this.videos = catalog.videos;
        this.labels = labels;
        this.health = labels || catalog.health;
        this.labelsUnchecked = problems.contains(LABELS_UNAVAILABLE);
        this.catalogUnavailable = problems.contains(CATALOG_UNAVAILABLE);
        this.problems = problems;
        this.books = catalog.books;
        this.regions = coverage.regions;
    }

    /** The endpoint discovered for this library, including one recovered by Search Retry. */
    URI articleBase() {
        return articleBase;
    }

    synchronized URI resolveArticleBase() throws IOException {
        if (articleBase != null) return articleBase;
        try {
            URI found = kiwixService(server);
            if (found == null) throw new IOException("Kiwix service is unavailable");
            articleBase = found;
            return found;
        } catch (JSONException invalid) {
            throw new IOException("Invalid service discovery response", invalid);
        }
    }

    static URI kiwixService(URI server) throws IOException, JSONException {
        JSONArray services = new JSONArray(text(NomadAddress.endpoint(server, "/api/system/services")));
        for (int i = 0; i < services.length(); i++) {
            JSONObject service = services.optJSONObject(i);
            if (service != null && "nomad_kiwix_server".equals(service.optString("service_name"))) {
                String address = service.isNull("custom_url") ? "" : service.optString("custom_url", "");
                if (address.isEmpty()) address = service.optString("ui_location", "");
                return NomadAddress.service(server, address);
            }
        }
        return null;
    }

    static NomadLibrary offline(URI server) {
        return new NomadLibrary(server, null, new Catalog(), new Coverage(), false, new ArrayList<>());
    }

    static boolean hasEdition(URI service, Book selected) throws IOException {
        try {
            for (Book book : catalog(service).books)
                if (book.id.equals(selected.id) && selected.path.equals(book.path)) return true;
            return false;
        } catch (XmlPullParserException invalid) {
            throw new IOException("Invalid catalog", invalid);
        }
    }

    static String latestArticlePath(URI service, String path) throws IOException {
        List<String> archives = new ArrayList<>();
        try {
            for (Book book : catalog(service).books) if (book.path != null) archives.add(book.path);
        } catch (XmlPullParserException invalid) {
            throw new IOException("Invalid catalog", invalid);
        }
        return WikiArchive.newerPath(path, archives);
    }

    static NomadLibrary discover(URI server) throws IOException, JSONException, InterruptedException {
        URI service = kiwixService(server);
        ExecutorService checks = Executors.newFixedThreadPool(3);
        List<String> problems = new ArrayList<>();
        try {
            Future<Catalog> catalog = checks.submit(() -> service == null ? new Catalog() : catalog(service));
            Future<Boolean> labels = checks.submit(() ->
                new JSONObject(text(NomadAddress.endpoint(server, "/api/drug-reference/status"))).optInt("rowCount") > 0);
            Future<Coverage> maps = checks.submit(() -> coverage(server));
            Catalog found = result(catalog, new Catalog(), problems, CATALOG_UNAVAILABLE);
            Coverage coverage = result(maps, new Coverage(), problems, "Maps are unavailable.");
            if (coverage.partial) problems.add("Some maps are unavailable.");
            return new NomadLibrary(server, service, found, coverage,
                result(labels, false, problems, LABELS_UNAVAILABLE), problems);
        } finally {
            checks.shutdownNow();
        }
    }

    private static <T> T result(Future<T> future, T fallback, List<String> problems, String message)
        throws InterruptedException {
        try {
            return future.get();
        } catch (ExecutionException unavailable) {
            problems.add(message);
            return fallback;
        }
    }

    /** Map coverage read from the server's style, and whether a tile file could not be read. */
    private static final class Coverage {
        final List<Region> regions = new ArrayList<>();
        boolean partial;
    }

    static List<Region> mapRegions(URI server) throws IOException, JSONException {
        return coverage(server).regions;
    }

    private static Coverage coverage(URI server) throws IOException, JSONException {
        JSONObject style = new JSONObject(text(NomadAddress.endpoint(server, "/api/maps/styles")));
        if (style.optInt("version") != 8 || style.optJSONArray("layers") == null)
            throw new IOException("Invalid map style");
        JSONObject sources = style.optJSONObject("sources");
        Coverage coverage = new Coverage();
        if (sources == null) return coverage;
        IOException failure = null;
        Region world = null;
        List<Region> local = new ArrayList<>();
        for (Iterator<String> keys = sources.keys(); keys.hasNext();) {
            String key = keys.next();
            JSONObject source = sources.optJSONObject(key);
            if (source == null || !"vector".equals(source.optString("type"))) continue;
            String value = source.optString("url");
            if (!value.startsWith("pmtiles://")) continue;
            URI archive;
            try {
                archive = server.resolve(value.substring("pmtiles://".length()));
            } catch (IllegalArgumentException invalid) {
                continue;
            }
            if (!NomadAddress.sameOrigin(archive, server) || !archive.getPath().matches(".*/pmtiles/[^/]+\\.pmtiles")) continue;
            try {
                byte[] header = read(archive, "bytes=0-126", 127);
                if (header == null || header.length != 127 || header[7] != 3 || header[99] != 1
                    || !"PMTiles".equals(new String(header, 0, 7, StandardCharsets.US_ASCII))) continue;
                ByteBuffer bytes = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN);
                double west = bytes.getInt(102) / 1e7, south = bytes.getInt(106) / 1e7;
                double east = bytes.getInt(110) / 1e7, north = bytes.getInt(114) / 1e7;
                if (west >= east || south >= north) continue;
                Region region = new Region(key, archive.toString(), new double[] {west, south, east, north},
                    header[101] & 0xff, west <= -179 && east >= 179);
                // Of the world coverages, the one with the finer tiles is the overview the reader sees.
                if (region.global) {
                    if (world == null || region.maxZoom > world.maxZoom) world = region;
                } else local.add(region);
            } catch (IOException unavailable) {
                failure = unavailable;
            }
        }
        if (failure != null && world == null && local.isEmpty()) throw failure;
        coverage.partial = failure != null;
        if (world != null) coverage.regions.add(world);
        local.sort((a, b) -> Collator.getInstance(ReaderText.locale()).compare(a.name, b.name));
        coverage.regions.addAll(local);
        return coverage;
    }

    private static Catalog catalog(URI kiwix) throws IOException, XmlPullParserException {
        Catalog catalog = new Catalog();
        Set<String> pageStarts = new HashSet<>();
        for (int offset = 0;;) {
            if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException();
            XmlPullParser parser = Xml.newPullParser();
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true);
            parser.setInput(new StringReader(text(NomadAddress.endpoint(
                kiwix, "/catalog/v2/entries?count=100&start=" + offset))));
            if (parser.nextTag() != XmlPullParser.START_TAG || !"feed".equals(parser.getName()))
                throw new IOException("Invalid Kiwix catalog");
            Entry entry = null;
            int entries = 0;
            int total = -1;
            for (int event = parser.next(); event != XmlPullParser.END_DOCUMENT; event = parser.next()) {
                String name = parser.getName();
                if (event == XmlPullParser.START_TAG && parser.getDepth() == 2) {
                    if ("entry".equals(name)) entry = new Entry();
                    if ("totalResults".equals(name)) {
                        try { total = Integer.parseInt(parser.nextText().trim()); }
                        catch (NumberFormatException ignored) { total = -1; }
                    }
                } else if (event == XmlPullParser.START_TAG && parser.getDepth() == 3 && entry != null) {
                    switch (name) {
                        case "id": entry.id = parser.nextText().trim(); break;
                        case "title": entry.title = parser.nextText().trim(); break;
                        case "name": entry.name = parser.nextText().trim(); break;
                        case "summary": entry.summary = parser.nextText().trim(); break;
                        case "language": entry.language = parser.nextText().trim(); break;
                        case "tags": entry.tags = parser.nextText().trim(); break;
                        case "updated": entry.updated = parser.nextText().trim(); break;
                        case "link":
                            String href = parser.getAttributeValue(null, "href");
                            if ("text/html".equals(parser.getAttributeValue(null, "type"))
                                && href != null && href.contains("/content/")) entry.content = href;
                            break;
                    }
                } else if (event == XmlPullParser.END_TAG && parser.getDepth() == 2 && entry != null) {
                    if (entries == 0 && entry.content != null && !pageStarts.add(entry.content))
                        throw new IOException("Repeated Kiwix catalog page");
                    entries++;
                    catalog.add(entry);
                    entry = null;
                }
            }
            offset += entries;
            if (entries == 0 || (total >= 0 ? offset >= total : entries < 100)) break;
        }
        SearchSession.sortByTitle(catalog.books);
        return catalog;
    }

    static String text(URI uri) throws IOException {
        return new String(read(uri, null, 4 * 1024 * 1024), StandardCharsets.UTF_8);
    }

    static final class Redirect extends IOException {
        private static final long serialVersionUID = 1L;
        final String location;

        Redirect(int code, String location) {
            super("Unexpected HTTP " + code);
            this.location = location;
        }
    }

    static final class ResponseTooLarge extends IOException {
        private static final long serialVersionUID = 1L;

        ResponseTooLarge() {
            super("Response too large");
        }
    }

    static String articleSearchText(URI uri) throws IOException {
        return new String(read(uri, null, 4 * 1024 * 1024, true, false), StandardCharsets.UTF_8);
    }

    static String medicineLabelText(URI uri) throws IOException {
        return new String(read(uri, null, 4 * 1024 * 1024, false, true), StandardCharsets.UTF_8);
    }

    static byte[] read(URI uri, String range, int limit) throws IOException {
        return read(uri, range, limit, false, false);
    }

    static final class HttpStatus extends IOException {
        private static final long serialVersionUID = 1L;
        final int code;
        final String body;

        HttpStatus(int code, String body) {
            super("Unexpected HTTP " + code);
            this.code = code;
            this.body = body;
        }
    }

    private static byte[] read(URI uri, String range, int limit, boolean articleSearch, boolean labelDetail)
        throws IOException {
        HttpURLConnection connection = (HttpURLConnection) uri.toURL().openConnection();
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(4000);
        connection.setReadTimeout(6000);
        if (range != null) {
            connection.setRequestProperty("Range", range);
            connection.setRequestProperty("Accept-Encoding", "identity");
        }
        try {
            int code = connection.getResponseCode();
            if (range != null && (code == 404 || code == 410)) return null;
            if (articleSearch && code == 400 && mixedLanguageSearch(connection.getErrorStream())) {
                throw new SearchSession.LanguageRestriction();
            }
            if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                throw new Redirect(code, connection.getHeaderField("Location"));
            }
            if (code != (range == null ? 200 : 206)) {
                String body = labelDetail && code == 404 ? labelError(connection.getErrorStream()) : "";
                throw new HttpStatus(code, body);
            }
            try (InputStream input = connection.getInputStream()) {
                return readBody(input, limit);
            }
        } finally {
            connection.disconnect();
        }
    }

    /** NOMAD's detail controller identifies a missing label in a small JSON error body. */
    private static String labelError(InputStream error) throws IOException {
        if (error == null) return "";
        try (InputStream input = error) {
            return new String(readBody(input, 4096), StandardCharsets.UTF_8);
        }
    }

    private static boolean mixedLanguageSearch(InputStream error) throws IOException {
        if (error == null) return false;
        try (InputStream input = error) {
            String body = new String(readBody(input, 16 * 1024), StandardCharsets.UTF_8);
            return body.contains("Two or more books in different languages would participate in search, "
                + "which may lead to confusing results.");
        }
    }

    private static byte[] readBody(InputStream input, int limit) throws IOException {
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        for (int count; (count = input.read(buffer)) != -1;) {
            if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException();
            if (body.size() + count > limit) throw new ResponseTooLarge();
            body.write(buffer, 0, count);
        }
        return body.toByteArray();
    }

    private static final class Entry {
        String id = "", title = "", name = "", tags = "", summary = "", language = "", updated = "", content;
    }

    private static final class Catalog {
        boolean wikipedia, guides, videos, health;
        final List<Book> books = new ArrayList<>();

        void add(Entry entry) {
            if (entry.content == null) return;
            String title = entry.title.toLowerCase(Locale.ROOT);
            String name = entry.name.toLowerCase(Locale.ROOT);
            String all = name + " " + title + " " + entry.tags.toLowerCase(Locale.ROOT);
            boolean wiki = WIKI_TITLE.matcher(title).find() || WIKI_NAME.matcher(name).matches();
            boolean medical = HEALTH.matcher(all).find();
            boolean video = all.contains("_videos:yes") || all.contains("youtube") || all.contains("ted talks");

            health |= medical;
            videos |= video;
            Book book = new Book(entry.id.replaceFirst("^urn:uuid:", ""), entry.title, entry.summary, entry.name,
                entry.language, entry.tags, SearchSession.contentPath(entry.content),
                entry.updated.substring(0, Math.min(7, entry.updated.length())), wiki, medical, video);
            wikipedia |= book.generalWikipedia();
            guides |= BrowseCatalog.hasGuide(book);
            books.add(book);
        }
    }
}
