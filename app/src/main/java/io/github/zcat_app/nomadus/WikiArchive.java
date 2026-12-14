package io.github.zcat_app.nomadus;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;
import java.util.regex.*;
import java.util.zip.*;

/** A private, self-contained Kiwix document. A rename publishes the entire revision at once. */
final class WikiArchive {
    private static final Pattern EDITION = Pattern.compile("^(/content/wikipedia_[^/]+)_([0-9]{4}-[0-9]{2})(/.*)$");
    private static final Pattern TAG = Pattern.compile("(?is)<!--.*?-->|<(link|img|script|video|audio|source|track|a|div|style)\\b((?:[^>\"']|\"[^\"]*\"|'[^']*')*+)>");
    private static final Pattern ATTRIBUTE = Pattern.compile("([\\w:-]+)\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s>]+))");
    private static final Pattern CSS = Pattern.compile("(?is)/\\*.*?\\*/|(?:url\\(\\s*|@import\\s+(?:url\\(\\s*)?)(?:\"([^\"]+)\"|'([^']+)'|([^\\s)]+))");
    private static final int LIMIT = 64 * 1024 * 1024;
    private final File folder;
    // A killed process may leave a temporary file. Sweep each library once, before this
    // process starts a transfer for it. Never consider staging files in the published index.
    private static final Set<File> initialized = new HashSet<>();

    WikiArchive(File root, String server) {
        folder = new File(new File(root, "wiki"), hash(server));
        synchronized (initialized) {
            if (initialized.add(folder)) {
                File[] stale = folder.listFiles((dir, name) -> name.endsWith(".part"));
                if (stale != null) for (File file : stale) file.delete();
            }
        }
    }

    static String dismissalKey(String server, String path, String notice) {
        return hash(server + "|" + key(path) + "|" + notice);
    }

    private static String hash(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return new java.math.BigInteger(1, digest).toString(16);
        } catch (NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }

    static String key(String path) {
        Matcher match = EDITION.matcher(path);
        String stable = match.matches() ? match.group(1) + match.group(3) : path;
        try { return URI.create(stable).getPath(); }
        catch (IllegalArgumentException malformed) { return path; }
    }

    static String newerPath(String path, List<String> archives) {
        Matcher old = EDITION.matcher(path);
        if (!old.matches()) return path;
        String newest = old.group(2);
        for (String archive : archives) {
            Matcher next = EDITION.matcher(archive + "/");
            if (next.matches() && next.group(1).equals(old.group(1)) && next.group(2).compareTo(newest) > 0)
                newest = next.group(2);
        }
        return old.group(1) + "_" + newest + old.group(3);
    }

    private File file(String path) { return new File(folder, hash(key(path)) + ".zip"); }

    Copy find(String path) {
        try { return new Copy(file(path)); }
        catch (IOException | IllegalArgumentException absent) { return null; }
    }

    List<Copy> list() {
        List<Copy> copies = new ArrayList<>();
        File[] files = folder.listFiles((dir, name) -> name.endsWith(".zip"));
        if (files != null) for (File file : files) {
            try { copies.add(new Copy(file)); }
            catch (IOException | IllegalArgumentException invalid) { /* Never offer a broken index. */ }
        }
        return copies;
    }

    private File positionFile(String path) {
        return new File(folder, hash(key(path)) + ".position");
    }

    // Only a new, unanchored visit resumes a download. History and recreation have their own anchors.
    int resumeAt(String path) {
        if (path.indexOf('#') >= 0) return 0;
        synchronized (WikiArchive.class) {
            Copy current = find(path);
            if (current == null) return 0;
            try (DataInputStream in = new DataInputStream(new FileInputStream(positionFile(path)))) {
                if (in.readLong() != current.savedAt || in.readLong() != current.revision
                        || !current.path.equals(in.readUTF())) return 0;
                return Math.max(0, in.readInt());
            } catch (IOException absent) {
                return 0;
            }
        }
    }

    void remember(Copy copy, int scroll) {
        synchronized (WikiArchive.class) {
            // A reader left open during removal or replacement cannot recreate an obsolete position.
            if (!file(copy.path).equals(copy.file)) return;
            Copy current = find(copy.path);
            if (current == null || current.savedAt != copy.savedAt || current.revision != copy.revision
                    || !current.path.equals(copy.path)) return;
            File position = positionFile(copy.path);
            if (scroll <= 0) {
                position.delete();
                return;
            }
            File temp = null;
            try {
                temp = File.createTempFile("position", ".part", folder);
                try (DataOutputStream out = new DataOutputStream(new FileOutputStream(temp))) {
                    out.writeLong(copy.savedAt);
                    out.writeLong(copy.revision);
                    out.writeUTF(copy.path);
                    out.writeInt(scroll);
                }
                Files.move(temp.toPath(), position.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException unavailable) {
                // A failed progress write must never invalidate a readable offline document.
            } finally {
                if (temp != null) temp.delete();
            }
        }
    }

    boolean remove(String path) {
        synchronized (WikiArchive.class) {
            if (!file(path).delete()) return false;
            positionFile(path).delete();
            return true;
        }
    }

    static final class Copy {
        final File file;
        final String path, title, canonical, source;
        final URI base;
        final long revision, savedAt;

        Copy(File file) throws IOException {
            this.file = file;
            try (ZipFile zip = new ZipFile(file)) {
                ZipEntry index = zip.getEntry("index");
                if (index == null) throw new IOException("Missing article index");
                DataInputStream in = new DataInputStream(zip.getInputStream(index));
                base = URI.create(in.readUTF());
                path = in.readUTF();
                title = in.readUTF();
                canonical = in.readUTF();
                revision = in.readLong();
                savedAt = in.readLong();
                // Older downloads ended at the timestamp. Recover the known edition from its path.
                String stored;
                try { stored = in.readUTF(); }
                catch (EOFException legacy) { stored = legacySource(path); }
                source = stored;
            }
        }

        static String legacySource(String path) {
            if (path.startsWith("/content/wikipedia_cs_all_")) return "Wikipedie";
            if (path.startsWith("/content/wikipedia_en_100_")) return "Wikipedia 100";
            if (path.startsWith("/content/wikipedia_en_medicine_")) return "WikiMed";
            return "Wikipedia";
        }

        Resource open(URI url, String prefix) throws IOException {
            String name = relative(url, prefix);
            ZipFile zip = new ZipFile(file);
            try {
                ZipEntry entry = zip.getEntry(hash(name));
                if (entry == null) throw new IOException("Not part of this download");
                DataInputStream stream = new DataInputStream(zip.getInputStream(entry));
                String type = stream.readUTF();
                return new Resource(type, new FilterInputStream(stream) {
                    @Override public void close() throws IOException { zip.close(); }
                });
            } catch (IOException error) { zip.close(); throw error; }
        }
    }

    static final class Resource {
        final String mime;
        final InputStream stream;
        Resource(String mime, InputStream stream) { this.mime = mime; this.stream = stream; }
    }

    static final class Page {
        final String path, canonical;
        final long revision;
        final byte[] bytes;
        final Map<URI, Role> assets = new LinkedHashMap<>();

        Page(URI base, String path, byte[] bytes) throws IOException {
            this.path = path;
            this.bytes = bytes;
            URI url = URI.create(base + path);
            String html = new String(bytes, StandardCharsets.UTF_8);
            if (!html.toLowerCase(Locale.ROOT).contains("</html>")) throw new IOException("Incomplete article");
            String identity = "";
            long id = 0;
            boolean footer = false;
            Matcher tags = TAG.matcher(html);
            while (tags.find()) {
                if (tags.group(1) == null) continue;
                String tag = tags.group(1).toLowerCase(Locale.ROOT);
                Map<String, String> attributes = attributes(tags.group(2));
                String href = attributes.get("href");
                if ("link".equals(tag)) {
                    String rel = attributes.get("rel");
                    if ("canonical".equalsIgnoreCase(rel) && href != null) identity = canonical(href, path);
                    if ("stylesheet".equalsIgnoreCase(rel)) add(assets, url, href, Role.STYLE);
                } else if ("div".equals(tag)) {
                    if ("zim-footer".equals(attributes.get("class"))) footer = true;
                } else if ("a".equals(tag)) {
                    if (footer && href != null && !identity.isEmpty() && id == 0) id = revision(href, identity);
                } else if (!"style".equals(tag)) {
                    Role role = "img".equals(tag) ? Role.IMAGE : "script".equals(tag) ? Role.SCRIPT : Role.MEDIA;
                    add(assets, url, attributes.get("src"), role);
                    add(assets, url, attributes.get("data-src"), role);
                    add(assets, url, attributes.get("poster"), Role.IMAGE);
                    String set = attributes.get("srcset");
                    if (set != null && !set.startsWith("data:")) {
                        for (String variant : set.split(",\\s+")) add(assets, url, variant.trim().split("\\s+")[0], Role.IMAGE);
                    }
                }
            }
            Matcher styles = Pattern.compile("(?is)<style\\b[^>]*>(.*?)</style>").matcher(html);
            while (styles.find()) css(assets, url, styles.group(1));
            Matcher inline = Pattern.compile("(?i)\\sstyle=(?:\"([^\"]*)\"|'([^']*)')").matcher(html);
            while (inline.find()) css(assets, url, unescape(value(inline, 1)));
            canonical = identity;
            revision = id;
        }

        boolean newerThan(Copy old) {
            return old.revision > 0 && revision > old.revision && key(old.path).equals(key(path))
                && !canonical.isEmpty() && canonical.equals(old.canonical);
        }

        String notice(Copy old) {
            if (newerThan(old)) return "revision-" + revision;
            String archive = path.substring(0, path.indexOf('/', "/content/".length()));
            return !old.path.equals(path) && path.equals(newerPath(old.path, Collections.singletonList(archive)))
                ? "edition-" + path : "";
        }
    }

    private static String canonical(String href, String path) {
        try {
            URI uri = URI.create(href);
            String title = URI.create(path).getPath().split("/", 4)[3];
            if (NomadAddress.isHttp(uri) && uri.getHost().endsWith(".wikipedia.org")
                    && uri.getPath().equals("/wiki/" + title)) return uri.getHost() + "/" + title;
        } catch (IllegalArgumentException | IndexOutOfBoundsException ignored) {}
        return "";
    }

    private static long revision(String href, String canonical) {
        try {
            URI uri = URI.create(href);
            if (!NomadAddress.isHttp(uri) || uri.getRawQuery() == null
                    || !("/wiki/".equals(uri.getPath()) || "/w/index.php".equals(uri.getPath()))) return 0;
            String title = null;
            long id = 0;
            for (String param : uri.getRawQuery().split("&")) {
                if (param.startsWith("title=")) title = URLDecoder.decode(param.substring(6), "UTF-8").replace(' ', '_');
                if (param.matches("oldid=[0-9]+")) id = Long.parseLong(param.substring(6));
            }
            if (title != null && canonical.equals(uri.getHost() + "/" + title)) return id;
        } catch (IllegalArgumentException | UnsupportedEncodingException ignored) {}
        return 0;
    }

    private static String unescape(String text) {
        return text.replace("&quot;", "\"").replace("&#39;", "'").replace("&amp;", "&");
    }

    private static String value(Matcher match, int start) {
        for (int i = start; i <= match.groupCount(); i++) if (match.group(i) != null) return match.group(i);
        return "";
    }

    private static Map<String, String> attributes(String tag) {
        Map<String, String> map = new HashMap<>();
        Matcher attr = ATTRIBUTE.matcher(tag);
        while (attr.find()) map.put(attr.group(1).toLowerCase(Locale.ROOT), unescape(value(attr, 2)));
        return map;
    }

    private enum Role {
        IMAGE, STYLE, SCRIPT, MEDIA, CSS_RESOURCE;

        void validate(String mime, byte[] bytes) throws IOException {
            if (bytes.length == 0) throw new IOException("Empty resource");
            boolean image = mime.startsWith("image/");
            boolean valid;
            switch (this) {
                case IMAGE: valid = image; break;
                case STYLE: valid = "text/css".equals(mime); break;
                case SCRIPT: valid = mime.endsWith("/javascript") || mime.endsWith("/ecmascript"); break;
                case MEDIA: valid = image || mime.startsWith("audio/") || mime.startsWith("video/")
                        || "text/vtt".equals(mime); break;
                default: valid = image || mime.startsWith("font/") || mime.startsWith("application/font-")
                        || "application/vnd.ms-fontobject".equals(mime);
            }
            if (!valid) throw new IOException("Unexpected " + mime + " for " + this);
            // Reject common server error bodies even when a proxy retained the original content type.
            if (image || this == STYLE) {
                String start = new String(bytes, 0, Math.min(bytes.length, 256), StandardCharsets.UTF_8)
                    .replace("\uFEFF", "").trim().toLowerCase(Locale.ROOT);
                if (start.startsWith("{") || start.startsWith("<html") || start.startsWith("<!doctype html"))
                    throw new IOException("Unexpected error document");
            }
        }
    }

    // Some ZIM stylesheets keep a missing legacy bullet URL immediately before its inline
    // replacement. The browser uses the later declaration. Preserve the stylesheet unchanged.
    private static final Pattern SUPERSEDED_BULLET = Pattern.compile(
        "(?i)list-style-image\\s*:\\s*url\\([^)]*\\)\\s*;\\s*(?=list-style-image\\s*:\\s*url\\(data:image/png;base64,[a-z0-9+/=]+\\))");

    private static void css(Map<URI, Role> assets, URI parent, String source) throws IOException {
        source = SUPERSEDED_BULLET.matcher(source).replaceAll("");
        Matcher urls = CSS.matcher(source);
        while (urls.find()) {
            String ref = value(urls, 1);
            boolean imported = source.regionMatches(true, urls.start(), "@import", 0, 7);
            add(assets, parent, ref, imported ? Role.STYLE : Role.CSS_RESOURCE);
        }
    }

    private static void add(Map<URI, Role> assets, URI parent, String raw, Role role) throws IOException {
        if (raw == null || raw.isEmpty() || raw.startsWith("#") || raw.startsWith("data:")) return;
        try {
            URI url = parent.resolve(raw.split("#", 2)[0].replace(" ", "%20"));
            if (NomadAddress.sameOrigin(parent, url)) {
                Role previous = assets.putIfAbsent(url, role);
                if (previous != null && previous != role) {
                    if (previous == Role.CSS_RESOURCE && role == Role.IMAGE) assets.put(url, role);
                    else if (!(previous == Role.IMAGE && role == Role.CSS_RESOURCE))
                        throw new IOException("Inconsistent resource use");
                }
            }
            if (assets.size() > 1024) throw new IOException("Too many assets");
        } catch (IllegalArgumentException invalid) { throw new IOException("Invalid asset URL", invalid); }
    }

    private static String relative(URI url, String prefix) throws IOException {
        String path = url.getRawPath();
        if (!path.startsWith(prefix) || url.getPath().contains("\\")) throw new IOException("Outside archive");
        for (String segment : url.getPath().split("/"))
            if (segment.equals(".") || segment.equals("..")) throw new IOException("Outside archive");
        return URI.create("/" + path.substring(prefix.length())).getPath()
            + (url.getRawQuery() == null ? "" : "?" + url.getRawQuery());
    }

    static class Transfer {
        private boolean stopped;
        // The UI can cancel without waiting on a blocked network read. Only the worker
        // touches the connection, and publication checks this flag under the same lock.
        synchronized void cancel() { stopped = true; }
        private synchronized void check() throws IOException {
            if (stopped || Thread.currentThread().isInterrupted()) throw new InterruptedIOException();
        }
        private synchronized void publish(File temporary, File target) throws IOException {
            check();
            Files.move(temporary.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        }
        void progress(int count, int total) {}

        Page read(URI base, String path) throws IOException {
            ByteArrayOutputStream data = new ByteArrayOutputStream();
            get(URI.create(base + path), data, 8 * 1024 * 1024, true);
            return new Page(base, path, data.toByteArray());
        }

        String get(URI url, ByteArrayOutputStream out, int remaining, boolean article) throws IOException {
            check();
            HttpURLConnection http = (HttpURLConnection) url.toURL().openConnection();
            try {
                http.setConnectTimeout(5000);
                http.setReadTimeout(12000);
                http.setUseCaches(false);
                http.setInstanceFollowRedirects(false);
                http.setRequestProperty("Accept-Encoding", "identity");
                check();
                if (http.getResponseCode() != 200) throw new IOException("Resource unavailable");
                String mime = http.getContentType();
                if (mime == null) throw new IOException("Missing media type");
                mime = mime.split(";", 2)[0].trim().toLowerCase(Locale.ROOT);
                if (article != mime.equals("text/html") || http.getContentLengthLong() > remaining)
                    throw new IOException("Invalid response");
                try (InputStream input = http.getInputStream()) {
                    byte[] buffer = new byte[16384];
                    for (int n; (n = input.read(buffer)) != -1;) {
                        check();
                        if (n > remaining - out.size()) throw new IOException("Download too large");
                        out.write(buffer, 0, n);
                    }
                }
                if (out.size() == 0 || (http.getContentLengthLong() >= 0 && http.getContentLengthLong() != out.size()))
                    throw new IOException("Incomplete response");
                return mime;
            } finally { http.disconnect(); }
        }
    }

    void save(Transfer transfer, URI base, Page page, String title, Copy old) throws IOException {
        save(transfer, base, page, title, old == null ? Copy.legacySource(page.path) : old.source, old);
    }

    void save(Transfer transfer, URI base, Page page, String title, String source, Copy old) throws IOException {
        if (old != null && !page.newerThan(old)) throw new IOException("Unverified revision");
        if (!folder.mkdirs() && !folder.isDirectory()) throw new IOException("Storage unavailable");
        File temp = File.createTempFile("article", ".part", folder);
        String prefix = base.getRawPath() + page.path.substring(0, page.path.indexOf('/', 9) + 1);
        try {
            try (FileOutputStream stream = new FileOutputStream(temp);
                 ZipOutputStream zip = new ZipOutputStream(new BufferedOutputStream(stream))) {
                DataOutputStream out = new DataOutputStream(zip);
                zip.putNextEntry(new ZipEntry("index"));
                out.writeUTF(base.toString());
                out.writeUTF(page.path);
                out.writeUTF(title);
                out.writeUTF(page.canonical);
                out.writeLong(page.revision);
                out.writeLong(old == null ? System.currentTimeMillis() : old.savedAt);
                out.writeUTF(source);
                zip.closeEntry();
                Set<String> seen = new HashSet<>();
                Map<URI, Role> roles = new LinkedHashMap<>(page.assets);
                URI article = URI.create(base + page.path);
                Queue<URI> queue = new ArrayDeque<>();
                queue.add(article);
                int budget = LIMIT;
                while (!queue.isEmpty()) {
                    URI url = queue.remove();
                    String name = relative(url, prefix);
                    if (!seen.add(name)) continue;
                    if (seen.size() > 1024) throw new IOException("Too many resources");
                    String mime = "text/html";
                    byte[] data = page.bytes;
                    if (url.equals(article)) queue.addAll(roles.keySet());
                    else {
                        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                        mime = transfer.get(url, bytes, Math.min(budget, 16 * 1024 * 1024), false);
                        data = bytes.toByteArray();
                        Role role = roles.get(url);
                        role.validate(mime, data);
                        if (role == Role.STYLE) {
                            Map<URI, Role> links = new LinkedHashMap<>();
                            css(links, url, new String(data, StandardCharsets.UTF_8));
                            for (Map.Entry<URI, Role> link : links.entrySet()) {
                                URI asset = link.getKey();
                                if (!roles.containsKey(asset)) queue.add(asset);
                                add(roles, url, asset.toString(), link.getValue());
                            }
                        }
                    }
                    budget -= data.length;
                    zip.putNextEntry(new ZipEntry(hash(name)));
                    out.writeUTF(mime);
                    out.write(data);
                    zip.closeEntry();
                    transfer.progress(seen.size(), seen.size() + queue.size());
                }
                zip.finish();
                zip.flush();
                stream.getFD().sync();
            }
            synchronized (WikiArchive.class) {
                Copy current = find(page.path);
                if (old == null ? current != null : current == null || current.revision != old.revision
                        || !current.canonical.equals(old.canonical) || current.savedAt != old.savedAt)
                    throw new IOException("Download changed during transfer");
                transfer.publish(temp, file(page.path));
                positionFile(page.path).delete();
            }
        } finally { temp.delete(); }
    }
}
