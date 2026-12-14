package io.github.zcat_app.nomadus;

import java.io.*;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.*;

/** Each published directory belongs to a single library, archive and video item. */
final class VideoFiles {
    static final int CAPTION_LIMIT = 2 * 1024 * 1024;
    private static final long RESERVE = 4L * 1024 * 1024;
    private static final Set<File> cleaned = new HashSet<>();
    private final File root;

    VideoFiles(File storage, String server) {
        root = new File(new File(storage, "videos"), hash(server));
        synchronized (cleaned) {
            if (cleaned.add(root)) {
                File[] stale = root.listFiles((dir, name) -> name.startsWith("."));
                if (stale != null) for (File file : stale) delete(file);
            }
        }
    }

    private static String hash(String key) {
        try {
            return new java.math.BigInteger(1, MessageDigest.getInstance("SHA-256")
                .digest(key.getBytes(StandardCharsets.UTF_8))).toString(16);
        } catch (NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }

    private static void delete(File dir) {
        File[] files = dir.listFiles();
        if (files != null) for (File f : files) f.delete();
        dir.delete();
    }

    static URI resource(URI archive, URI from, String candidate) {
        if (candidate == null || candidate.trim().isEmpty()) return null;
        try {
            URI url = from.resolve(new URI(candidate.trim().replace(" ", "%20"))).normalize();
            if (!NomadAddress.sameOrigin(archive, url)
                    || !url.getRawPath().startsWith(archive.getRawPath())) return null;
            String escaped = url.getRawPath().toLowerCase(Locale.ROOT);
            if (escaped.contains("%2f") || escaped.contains("%5c") || url.getPath().indexOf('\\') >= 0) return null;
            for (String segment : url.getPath().split("/")) {
                if (segment.equals(".") || segment.equals("..")) return null;
            }
            return url;
        } catch (IllegalArgumentException | java.net.URISyntaxException invalid) {
            return null;
        }
    }

    /** Playback can use a partial list. A download must account for every declared caption. */
    static final class Captions {
        final List<Track> tracks = new ArrayList<>();
        int declared;

        void add(String label, String code, URI path) {
            declared++;
            if (path == null) return;
            String name = label.trim();
            if (name.isEmpty() && code.trim().isEmpty()) {
                String filename = path.getPath();
                name = filename.substring(filename.lastIndexOf('/') + 1);
                if (name.isEmpty()) name = Integer.toString(declared);
            }
            tracks.add(new Track(name, code.trim(), path));
        }

        void addSubtitle(URI archive, String directory, String code, String label) {
            URI path = directory.isEmpty() || !code.matches("[a-zA-Z0-9_-]+") ? null
                : resource(archive, archive, directory + "/video." + code + ".vtt");
            add(label, code, path);
        }
    }

    /** Accessed only from the player UI thread. A replacement invalidates both kinds of callback. */
    static final class PlaybackRequests {
        private int opening, caption;

        int beginOpening() { caption++; return ++opening; }
        boolean currentOpening(int request) { return request == opening; }
        int beginCaption() { return ++caption; }
        boolean currentCaption(int request, Track requested, List<Track> active, int selected) {
            return request == caption && selected >= 0 && selected < active.size() && active.get(selected) == requested;
        }
    }

    static final class Track {
        final String label, code;
        final URI url;
        Track(String label, String code, URI url) {
            this.label = label.isEmpty() ? code : label;
            this.code = code;
            this.url = url;
        }
    }

    static final class Source {
        final String archive, path, title, collection, creator, published, description, format;
        final int chapters;
        final long seconds;
        final URI media, poster;
        final List<Track> tracks;

        Source(String archive, String path, String title, String collection, String creator, String published,
               String description, int chapters, long seconds, URI media, URI poster, List<Track> tracks) {
            this(archive, path, title, collection, creator, published, description, chapters, seconds, media, poster, tracks,
                media.getPath().toLowerCase(Locale.ROOT).endsWith(".webm") ? "WebM"
                    : media.getPath().toLowerCase(Locale.ROOT).endsWith(".mp4") ? "MP4" : "");
        }

        private Source(String archive, String path, String title, String collection, String creator, String published,
                       String description, int chapters, long seconds, URI media, URI poster, List<Track> tracks, String format) {
            this.format = format;
            this.archive = archive;
            this.path = path;
            this.title = title;
            this.collection = collection;
            this.creator = creator;
            this.published = published;
            this.description = description;
            this.chapters = chapters;
            this.seconds = seconds;
            this.media = media;
            this.poster = poster;
            this.tracks = new ArrayList<>(tracks);
        }
    }

    private static String identity(String archive, String path) { return hash(archive + "\n" + path); }

    static final class Copy {
        final Source source;
        final long bytes, savedAt;
        final File directory;

        Copy(File dir) throws IOException {
            directory = dir;
            Properties p = new Properties();
            try (InputStream input = new BufferedInputStream(new FileInputStream(new File(dir, "index")))) {
                p.load(input);
            }
            int count = Integer.parseInt(p.getProperty("tracks"));
            if (count < 0 || count > 256) throw new IOException("Invalid track count");
            List<Track> tracks = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                String name = trackName(i);
                tracks.add(new Track(p.getProperty("label" + i), p.getProperty("code" + i), asset(p, dir, name)));
            }
            source = new Source(p.getProperty("archive"), p.getProperty("path"), p.getProperty("title"),
                p.getProperty("collection"), p.getProperty("creator"), p.getProperty("published"),
                p.getProperty("description"), Integer.parseInt(p.getProperty("chapters")), Long.parseLong(p.getProperty("seconds")),
                asset(p, dir, "media"), p.containsKey("poster") ? asset(p, dir, "poster") : null, tracks, p.getProperty("format", ""));
            bytes = Long.parseLong(p.getProperty("bytes"));
            savedAt = Long.parseLong(p.getProperty("savedAt"));
            if (!dir.getName().equals(identity(source.archive, source.path))) throw new IOException("Invalid identity");
        }

        private static URI asset(Properties p, File dir, String key) throws IOException {
            File file = new File(dir, key);
            if (file.length() <= 0 || file.length() != Long.parseLong(p.getProperty(key))) throw new IOException("Incomplete video");
            return file.toURI();
        }
    }

    private static String trackName(int index) { return "track-" + index + ".vtt"; }

    Copy find(String archive, String path) {
        try { return new Copy(new File(root, identity(archive, path))); }
        catch (IOException | IllegalArgumentException | NullPointerException absent) { return null; }
    }

    List<Copy> list() {
        List<Copy> result = new ArrayList<>();
        File[] files = root.listFiles((dir, name) -> !name.startsWith("."));
        if (files != null) for (File dir : files) {
            try { result.add(new Copy(dir)); }
            catch (IOException | IllegalArgumentException | NullPointerException incomplete) { /* Not available. */ }
        }
        result.sort((a, b) -> Long.compare(b.savedAt, a.savedAt));
        return result;
    }

    boolean remove(Copy copy) {
        if (!root.equals(copy.directory.getParentFile())) return false;
        File trash = new File(root, ".removed-" + UUID.randomUUID());
        synchronized (jobs) {
            if (!copy.directory.renameTo(trash)) return false;
        }
        delete(trash);
        return !trash.exists();
    }

    static final class Cues {
        private static final Pattern TIME = Pattern.compile("(?:(\\d+):)?([0-5]\\d):([0-5]\\d)\\.(\\d{3})");
        private final List<Cue> lines = new ArrayList<>();
        private static final class Cue {
            final long start, end;
            final String text;
            Cue(long start, long end, String text) { this.start = start; this.end = end; this.text = text; }
        }

        private static long millis(String value) throws IOException {
            Matcher m = TIME.matcher(value);
            if (!m.matches() || value.length() > 16) throw new IOException("Invalid caption time");
            long hours = m.group(1) == null ? 0 : Long.parseLong(m.group(1));
            return ((hours * 60 + Integer.parseInt(m.group(2))) * 60 + Integer.parseInt(m.group(3))) * 1000
                + Integer.parseInt(m.group(4));
        }

        Cues(byte[] data) throws IOException {
            String text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(data)).toString()
                .replaceFirst("^\\uFEFF", "").replace("\r\n", "\n").replace('\r', '\n');
            String[] blocks = text.split("\\n[ \\t]*\\n+");
            if (blocks.length < 2 || !blocks[0].matches("(?s)WEBVTT(?:[ \\t\\n].*)?")) throw new IOException("Invalid WebVTT");
            for (int n = 1; n < blocks.length; n++) {
                String block = blocks[n].trim();
                if (block.isEmpty() || block.matches("(?s)(NOTE|STYLE|REGION)(?:\\s.*)?")) continue;
                String[] parts = block.split("\n", 3);
                if (!parts[0].contains("-->") && parts.length == 3) parts = block.substring(block.indexOf('\n') + 1).split("\n", 2);
                else parts = block.split("\n", 2);
                String[] times = parts[0].split("\\s+-->\\s+");
                if (parts.length != 2 || times.length != 2) throw new IOException("Invalid cue");
                long start = millis(times[0]), end = millis(times[1].split("\\s+")[0]);
                if (end <= start || parts[1].contains("-->")) throw new IOException("Invalid cue interval");
                String caption = parts[1].replaceAll("<[^>]+>", "").replace("&lt;", "<").replace("&gt;", ">")
                    .replace("&nbsp;", "\u00a0").replace("&lrm;", "\u200e").replace("&rlm;", "\u200f").replace("&amp;", "&");
                lines.add(new Cue(start, end, caption));
            }
            if (lines.isEmpty()) throw new IOException("Missing cues");
            lines.sort(Comparator.comparingLong(c -> c.start));
        }

        String at(long position) {
            StringBuilder visible = new StringBuilder();
            for (Cue cue : lines) {
                if (position < cue.start) break;
                if (position >= cue.end) continue;
                if (visible.length() > 0) visible.append('\n');
                visible.append(cue.text);
            }
            return visible.toString();
        }
    }

    private static HttpURLConnection connect(URI url) throws IOException {
        if (!NomadAddress.isHttp(url)) throw new IOException("Unexpected source");
        HttpURLConnection http = (HttpURLConnection) url.toURL().openConnection();
        http.setInstanceFollowRedirects(false);
        http.setUseCaches(false);
        http.setConnectTimeout(5000);
        http.setReadTimeout(15000);
        http.setRequestProperty("Accept-Encoding", "identity");
        return http;
    }

    static class Network {
        long size(URI url, Plan plan) {
            HttpURLConnection http = null;
            try {
                http = connect(url);
                plan.connections.add(http);
                if (plan.stopped || Thread.currentThread().isInterrupted()) return -1;
                http.setRequestProperty("Range", "bytes=0-0");
                int code = http.getResponseCode();
                if (code == 200) return http.getContentLengthLong();
                String range = http.getHeaderField("Content-Range");
                if (code == 206 && range != null && range.matches("bytes 0-0/[1-9][0-9]{0,17}"))
                    return Long.parseLong(range.substring(10));
            } catch (IOException | SecurityException ignored) {
                // A server without range support can still supply a complete GET with a length.
            } finally {
                if (http != null) {
                    plan.connections.remove(http);
                    http.disconnect();
                }
            }
            return -1;
        }

        static void copy(InputStream input, OutputStream output, long length) throws IOException {
            byte[] buffer = new byte[65536];
            long count = 0;
            for (int n; (n = input.read(buffer)) != -1;) {
                if (n > length - count) throw new IOException("Overlong response");
                output.write(buffer, 0, n);
                count += n;
            }
            if (count != length) throw new IOException("Incomplete response");
        }

        void get(URI url, String name, long expected, long limit, OutputStream output) throws IOException {
            HttpURLConnection http = connect(url);
            try {
                if (http.getResponseCode() != 200) throw new IOException("Resource unavailable");
                String mime = http.getContentType();
                if (mime == null) throw new IOException("Missing type");
                mime = mime.split(";", 2)[0].toLowerCase(Locale.ROOT);
                boolean valid = name.equals("media") ? mime.startsWith("video/")
                    : name.equals("poster") ? mime.startsWith("image/") : mime.equals("text/vtt") || mime.equals("text/plain");
                long length = http.getContentLengthLong();
                if (!valid || length > limit || (expected > 0 && length >= 0 && length != expected)
                        || (expected <= 0 && length <= 0)) throw new IOException("Invalid resource");
                try (InputStream input = http.getInputStream()) {
                    copy(input, output, length > 0 ? length : expected);
                }
            } finally { http.disconnect(); }
        }
    }

    static final class Plan {
        final Source source;
        final Network network;
        final Map<String, URI> paths = new LinkedHashMap<>();
        final Map<String, Long> lengths = new LinkedHashMap<>();
        volatile long bytes;
        private final Set<HttpURLConnection> connections = ConcurrentHashMap.newKeySet();
        private volatile boolean stopped;

        Plan(Source source, Network network) {
            this.source = source;
            this.network = network;
            paths.put("media", source.media);
            for (int i = 0; i < source.tracks.size(); i++) paths.put(trackName(i), source.tracks.get(i).url);
            if (source.poster != null) paths.put("poster", source.poster);
        }

        void measure() throws InterruptedException, IOException {
            if (source.tracks.size() > 256) throw new IOException("Too many caption tracks");
            ExecutorService pool = Executors.newFixedThreadPool(4);
            try {
                Map<String, Future<Long>> probes = new LinkedHashMap<>();
                for (Map.Entry<String, URI> part : paths.entrySet()) {
                    if (stopped) throw new InterruptedException();
                    probes.put(part.getKey(), pool.submit(() -> {
                        if (stopped || Thread.currentThread().isInterrupted()) throw new InterruptedIOException();
                        return network.size(part.getValue(), this);
                    }));
                }
                long total = 0;
                for (Map.Entry<String, Future<Long>> part : probes.entrySet()) {
                    long size = part.getValue().get();
                    lengths.put(part.getKey(), size);
                    if (total >= 0) total = size <= 0 || Long.MAX_VALUE - total < size ? -1 : total + size;
                }
                bytes = total;
            } catch (ExecutionException unavailable) { throw new IOException(unavailable); }
            finally {
                pool.shutdownNow();
                // Some Android HTTP reads ignore interruption. Disconnect on the measuring
                // thread, never the main thread delivering Cancel.
                for (HttpURLConnection http : connections) http.disconnect();
            }
        }
    }

    enum Phase { BUSY, ERROR, SPACE, CANCELLED, COMPLETE }
    interface Validate { void check(File video, File poster) throws IOException; }
    private static final Map<File, Job> jobs = new HashMap<>();

    Job active() { synchronized (jobs) { return jobs.get(root); } }

    Job start(Plan plan, Validate validate) {
        synchronized (jobs) {
            Job current = jobs.get(root);
            if (current != null && current.phase == Phase.BUSY) return current;
            Job job = new Job(plan, validate);
            jobs.put(root, job);
            new Thread(job, "video-download").start();
            return job;
        }
    }

    final class Job implements Runnable {
        final Plan plan;
        final Validate validate;
        volatile long received;
        volatile boolean captions;
        volatile Phase phase = Phase.BUSY;
        private volatile Thread measuring;

        Job(Plan plan, Validate validate) { this.plan = plan; this.validate = validate; }

        void retry() { start(new Plan(plan.source, plan.network), validate); }

        synchronized void cancel() {
            if (phase != Phase.BUSY) return;
            phase = Phase.CANCELLED;
            plan.stopped = true;
            Thread worker = measuring;
            if (worker != null) worker.interrupt();
        }

        private void check() throws InterruptedIOException {
            if (phase != Phase.BUSY || Thread.currentThread().isInterrupted()) throw new InterruptedIOException();
        }

        private synchronized void publish(File temporary, File target) throws IOException {
            check();
            File damaged = null;
            synchronized (jobs) {
                if (target.exists()) {
                    if (find(plan.source.archive, plan.source.path) != null) {
                        // A second confirmation may arrive after an earlier job already won.
                        phase = Phase.COMPLETE;
                        return;
                    }
                    damaged = new File(root, ".removed-" + UUID.randomUUID());
                    Files.move(target.toPath(), damaged.toPath(), StandardCopyOption.ATOMIC_MOVE);
                }
                try {
                    Files.move(temporary.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE);
                } catch (IOException failure) {
                    if (damaged != null)
                        Files.move(damaged.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE);
                    throw failure;
                }
                phase = Phase.COMPLETE;
            }
            if (damaged != null) delete(damaged);
        }

        @Override public void run() {
            File staging = new File(root, ".part-" + UUID.randomUUID());
            Source s = plan.source;
            Properties p = new Properties();
            try {
                if (plan.lengths.isEmpty()) {
                    measuring = Thread.currentThread();
                    try {
                        check();
                        plan.measure();
                    } catch (InterruptedException stopped) { throw new InterruptedIOException(); }
                    finally { measuring = null; }
                }
                check();
                if (!staging.mkdirs()) throw new IOException("Storage unavailable");
                if (plan.bytes > root.getUsableSpace() - RESERVE) throw new Space();
                p.setProperty("archive", s.archive);
                p.setProperty("path", s.path);
                p.setProperty("title", s.title);
                p.setProperty("collection", s.collection);
                p.setProperty("format", s.format);
                p.setProperty("creator", s.creator);
                p.setProperty("published", s.published);
                p.setProperty("description", s.description);
                p.setProperty("chapters", Integer.toString(s.chapters));
                p.setProperty("seconds", Long.toString(s.seconds));
                p.setProperty("tracks", Integer.toString(s.tracks.size()));
                for (int i = 0; i < s.tracks.size(); i++) {
                    p.setProperty("label" + i, s.tracks.get(i).label);
                    p.setProperty("code" + i, s.tracks.get(i).code);
                }
                for (Map.Entry<String, URI> entry : plan.paths.entrySet()) {
                    check();
                    String name = entry.getKey();
                    captions = name.endsWith(".vtt");
                    File file = new File(staging, name);
                    long expected = plan.lengths.getOrDefault(name, -1L);
                    long limit = captions ? CAPTION_LIMIT : name.equals("poster") ? 4 * 1024 * 1024L : root.getUsableSpace() - RESERVE;
                    if (expected > root.getUsableSpace() - RESERVE) throw new Space();
                    long before = received;
                    try (FileOutputStream stream = new FileOutputStream(file)) {
                        plan.network.get(entry.getValue(), name, expected, limit, new FilterOutputStream(stream) {
                            @Override public void write(byte[] b, int offset, int n) throws IOException {
                                check();
                                if (received - before + n > limit) throw new IOException("Resource too large");
                                out.write(b, offset, n);
                                received += n;
                            }
                        });
                        stream.getFD().sync();
                    }
                    long length = file.length();
                    if (length == 0 || (expected > 0 && length != expected)) throw new IOException("Truncated transfer");
                    if (captions) new Cues(Files.readAllBytes(file.toPath()));
                    p.setProperty(name, Long.toString(length));
                }
                check();
                validate.check(new File(staging, "media"), s.poster == null ? null : new File(staging, "poster"));
                p.setProperty("bytes", Long.toString(received));
                p.setProperty("savedAt", Long.toString(System.currentTimeMillis()));
                try (FileOutputStream output = new FileOutputStream(new File(staging, "index"))) {
                    p.store(output, null);
                    output.getFD().sync();
                }
                publish(staging, new File(root, identity(s.archive, s.path)));
            } catch (IOException | RuntimeException error) {
                synchronized (this) {
                    if (phase == Phase.BUSY) phase = error instanceof Space || root.getUsableSpace() < RESERVE
                        ? Phase.SPACE : Phase.ERROR;
                }
            } finally { delete(staging); }
        }
    }

    private static final class Space extends IOException { private static final long serialVersionUID = 1L; }
}
