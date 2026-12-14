package io.github.zcat_app.nomadus;

import java.io.*;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.*;
import java.util.regex.*;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import io.github.zcat_app.nomadus.VideoFiles.*;

public final class VideoChecks {
    private static int assertions;
    private static final String TITLE = "The cockroach beatbox", ARCHIVE = "ted_mul_ted-ed_2026-09";
    private static final String PATH = "/content/" + ARCHIVE + "/the-cockroach-beatbox";
    private static final URI BASE = URI.create("http://nomad.test/content/" + ARCHIVE + "/");
    private static final String VTT = "WEBVTT\n\n00:00:13.952 --> 00:00:15.811\nWhen you think about the brain,\n";

    public static void main(String[] args) throws Exception {
        File root = new File(args[0]);
        metadata();
        callbackOrder();
        cues();
        cancelMeasurement(root);
        search();
        transfer(root);
        if (args.length > 1) live(root, URI.create(args[1]));
        System.out.println("PASS: " + assertions + " video download assertions");
    }

    private static void check(boolean value) {
        assertions++;
        if (!value) throw new AssertionError("Check " + assertions);
    }

    private interface Action { void run() throws IOException; }
    private static void rejects(Action action) {
        try { action.run(); throw new AssertionError("Accepted invalid resource"); }
        catch (IOException expected) { assertions++; }
    }

    private static void metadata() {
        Captions html = new Captions();
        URI page = BASE.resolve("item");
        html.add("English", "", VideoFiles.resource(BASE, page, "en.vtt"));
        html.add("", "cs", VideoFiles.resource(BASE, page, "cs.vtt"));
        html.add("", "", VideoFiles.resource(BASE, page, "other.vtt"));
        check(html.declared == html.tracks.size());
        check(html.tracks.get(0).label.equals("English") && html.tracks.get(0).url.equals(BASE.resolve("en.vtt")));
        check(html.tracks.get(1).label.equals("cs") && html.tracks.get(2).label.equals("other.vtt"));
        for (String invalid : Arrays.asList(null, "", "../en.vtt", "http://other.test/x", "%2e%2e/en.vtt"))
            html.add("Unsafe", "en", VideoFiles.resource(BASE, page, invalid));
        check(html.declared == 8 && html.tracks.size() == 3);
        Captions json = new Captions();
        json.addSubtitle(BASE, "", "en", "English");
        json.addSubtitle(BASE, "subs", "../outside", "Other");
        json.addSubtitle(BASE, "subs", "cs", "");
        check(json.declared == 3 && json.tracks.size() == 1);
        check(json.tracks.get(0).url.equals(BASE.resolve("subs/video.cs.vtt")));
    }

    private static void callbackOrder() {
        PlaybackRequests requests = new PlaybackRequests();
        int remote = requests.beginOpening();
        check(requests.currentOpening(remote));
        Track english = new Track("English", "en", BASE.resolve("en.vtt"));
        Track file = new Track("English", "en", URI.create("file:/track-0.vtt"));
        int first = requests.beginCaption();
        int second = requests.beginCaption();
        check(!requests.currentCaption(first, english, Collections.singletonList(english), 0));
        check(requests.currentCaption(second, english, Collections.singletonList(english), 0));
        int local = requests.beginOpening();
        check(requests.currentOpening(local) && !requests.currentOpening(remote));
        check(!requests.currentCaption(second, english, Collections.singletonList(english), 0));
        int current = requests.beginCaption();
        check(!requests.currentCaption(second, english, Collections.singletonList(file), 0));
        check(!requests.currentCaption(current, english, Collections.singletonList(file), 0));
        check(requests.currentCaption(current, file, Collections.singletonList(file), 0));
        check(!requests.currentCaption(current, file, Collections.singletonList(file), -1));
    }

    private static void cancelMeasurement(File root) throws Exception {
        VideoFiles files = new VideoFiles(root, "retry");
        CountDownLatch firstBatch = new CountDownLatch(4), gate = new CountDownLatch(1);
        CountDownLatch finished = new CountDownLatch(4);
        AtomicInteger probes = new AtomicInteger();
        Network slow = new Network() {
            @Override long size(URI url, Plan plan) {
                probes.incrementAndGet();
                firstBatch.countDown();
                try { gate.await(5, TimeUnit.SECONDS); }
                catch (InterruptedException stopped) { Thread.currentThread().interrupt(); }
                finally { finished.countDown(); }
                return 1;
            }
        };
        Source many = new Source(ARCHIVE, PATH, TITLE, "TED-Ed", "", "", "", 0, 375,
            BASE.resolve("video.webm"), null, Collections.nCopies(24, new Track("en", "en", BASE.resolve("en.vtt"))));
        Job interrupted = files.new Job(new Plan(many, slow), (a, b) -> {});
        interrupted.phase = Phase.ERROR;
        interrupted.retry();
        Job retry = files.active();
        try {
            check(firstBatch.await(3, TimeUnit.SECONDS));
            retry.cancel();
            check(finished.await(2, TimeUnit.SECONDS));
        } finally { gate.countDown(); }
        check(retry.phase == Phase.CANCELLED && probes.get() == 4 && files.list().isEmpty());
    }

    private static void cues() throws IOException {
        Cues cues = new Cues(("\ufeff" + VTT + "\n2\n00:15.000 --> 00:17.234 align:start\n<b>Second</b> &amp; third")
            .replace("\n", "\r\n").getBytes(StandardCharsets.UTF_8));
        check(cues.at(13951).isEmpty());
        check(cues.at(13952).equals("When you think about the brain,"));
        check(cues.at(15000).equals("When you think about the brain,\nSecond & third"));
        check(cues.at(15811).equals("Second & third"));
        check(cues.at(17234).isEmpty());
        for (String invalid : Arrays.asList("{}", "WEBVTT", VTT.replace("15.811", "12.811"), VTT.replace("-->", "-")))
            rejects(() -> new Cues(invalid.getBytes(StandardCharsets.UTF_8)));
        for (long expected : new long[]{1, 3, -1}) rejects(() -> Network.copy(new ByteArrayInputStream(new byte[2]),
            new ByteArrayOutputStream(), expected));
        Network.copy(new ByteArrayInputStream(new byte[2]), new ByteArrayOutputStream(), 2);
    }

    private static void search() {
        Book book = new Book("id", "TED ted-ed", "", "", "eng,ara", "", "/content/" + ARCHIVE, "", false, false, true);
        check(SearchSession.videoSuggestionQuery(book, "cockroach").equals("/suggest?content=" + ARCHIVE + "&term=cockroach"));
        SearchSession.Hit found = SearchSession.videoSuggestion(book, "path", TITLE, "the-cockroach-beatbox");
        check(found.link.equals(PATH) && found.title.equals(TITLE));
        check(SearchSession.videoSuggestion(book, "pattern", TITLE, "the-cockroach-beatbox") == null);
        for (String bad : Arrays.asList("", "/absolute", "http://other/", "../escape", "%2e%2e/x", "a?b", "a#frag"))
            check(SearchSession.videoSuggestion(book, "path", TITLE, bad) == null);
    }

    private static final class Replay extends Network {
        String fail = "";
        @Override long size(URI url, Plan plan) {
            if (fail.equals("space")) return Long.MAX_VALUE / 4;
            return url.getPath().endsWith(".vtt") ? VTT.length() : 4;
        }
        @Override void get(URI url, String name, long expected, long limit, OutputStream out) throws IOException {
            if (fail.equals("interrupt")) throw new IOException("Broken connection");
            if (name.endsWith(".vtt")) out.write((fail.equals("invalid") ? VTT.replace("WEBVTT", "BROKEN") : VTT)
                .getBytes(StandardCharsets.UTF_8));
            else out.write(new byte[fail.equals("truncated") ? 3 : 4]);
        }
    }

    private static void transfer(File root) throws Exception {
        VideoFiles files = new VideoFiles(root, "first");
        Source source = new Source(ARCHIVE, PATH, TITLE, "TED-Ed", "Greg Gage", "", "Description", 0, 375,
            BASE.resolve("video.webm"), BASE.resolve("poster.webp"),
            Collections.singletonList(new Track("English", "en", BASE.resolve("en.vtt"))));
        for (String failure : Arrays.asList("space", "interrupt", "truncated", "invalid", "cancel", "")) {
            Replay replay = new Replay();
            replay.fail = failure;
            Plan plan = new Plan(source, replay);
            plan.measure();
            Job job = files.new Job(plan, (video, poster) -> {});
            if (failure.equals("cancel")) job.cancel();
            job.run();
            check(job.phase == (failure.isEmpty() ? Phase.COMPLETE : failure.equals("space") ? Phase.SPACE
                : failure.equals("cancel") ? Phase.CANCELLED : Phase.ERROR));
            check(files.list().size() == (failure.isEmpty() ? 1 : 0));
        }
        Copy saved = files.find(ARCHIVE, PATH);
        check(saved.source.tracks.size() == 1 && saved.source.title.equals(TITLE));
        check(saved.source.description.equals("Description") && saved.source.seconds == 375);
        check(new VideoFiles(root, "other").find(ARCHIVE, PATH) == null);
        check(files.find("other", PATH) == null);
        // An existing valid publication wins over a duplicate confirmation.
        Job duplicate = files.new Job(new Plan(source, new Replay()), (a, b) -> {});
        duplicate.run();
        check(duplicate.phase == Phase.COMPLETE && files.find(ARCHIVE, PATH).savedAt == saved.savedAt);
        for (boolean missing : new boolean[]{true, false}) {
            File track = new File(saved.source.tracks.get(0).url);
            if (missing) Files.delete(track.toPath());
            else Files.write(track.toPath(), new byte[]{1, 2});
            check(files.list().isEmpty() && files.find(ARCHIVE, PATH) == null);
            Job cancelled = files.new Job(new Plan(source, new Replay()), (a, b) -> {});
            cancelled.cancel();
            cancelled.run();
            check(cancelled.phase == Phase.CANCELLED && saved.directory.exists());
            Job replacement = files.new Job(new Plan(source, new Replay()), (a, b) -> {});
            replacement.run();
            saved = files.find(ARCHIVE, PATH);
            check(replacement.phase == Phase.COMPLETE && saved != null && files.list().size() == 1);
            check(new Cues(Files.readAllBytes(track.toPath())).at(14000).equals("When you think about the brain,"));
        }
        check(files.remove(saved) && files.list().isEmpty());
    }

    private static String value(String body, String regex) throws IOException {
        Matcher match = Pattern.compile(regex).matcher(body);
        if (!match.find()) throw new IOException(regex);
        return match.group(1);
    }

    private static void live(File root, URI service) throws Exception {
        for (boolean ted : new boolean[]{true, false}) {
            String archive = ted ? ARCHIVE : "urban-prepper_en_all_2026-08";
            URI base = service.resolve("/content/" + archive + "/");
            String name = ted ? "the-cockroach-beatbox" : "videos/water_module_urban_bug_out_bag_version_3_0-e8Na.json";
            String page;
            try (InputStream input = base.resolve(name).toURL().openStream()) {
                page = new String(input.readAllBytes(), StandardCharsets.UTF_8);
            }
            String title = value(page, ted ? "<title[^>]*>([^<]+)" : "\"title\"\\s*:\\s*\"([^\"]+)");
            String video = value(page, ted ? "<source src=\"([^\"]+)" : "\"videoPath\"\\s*:\\s*\"([^\"]+)");
            String image = value(page, ted ? "poster=\"([^\"]+)" : "\"thumbnailPath\"\\s*:\\s*\"([^\"]+)");
            List<Track> tracks = new ArrayList<>();
            Matcher matcher = Pattern.compile("<track kind=\"subtitles\" src=\"([^\"]+)\" srclang=\"([^\"]+)\" label=\"([^\"]+)\"").matcher(page);
            while (matcher.find()) tracks.add(new Track(matcher.group(3), matcher.group(2), base.resolve(matcher.group(1))));
            check(tracks.size() == (ted ? 24 : 0));
            check(ted ? title.equals(TITLE) : title.startsWith("Water Module"));
            Source source = new Source(archive, name, title, archive, "", "", "", 0, 0,
                base.resolve(video), base.resolve(image), tracks);
            VideoFiles files = new VideoFiles(root, "live");
            Plan plan = new Plan(source, new Network());
            plan.measure();
            check(plan.lengths.get("media") == (ted ? 7327682L : 18328137L));
            Job job = files.new Job(plan, (media, poster) -> check(media.length() > 0 && poster.length() > 0));
            job.run();
            check(job.phase == Phase.COMPLETE);
            Copy saved = files.find(archive, name);
            check(saved.bytes == plan.bytes && saved.source.title.equals(title));
            for (Track track : saved.source.tracks) {
                Cues parsed = new Cues(Files.readAllBytes(Paths.get(track.url)));
                check(!track.label.isEmpty());
                if (track.code.equals("en")) check(parsed.at(14000).equals("When you think about the brain,"));
            }
            System.out.println(title + ", " + saved.bytes + " bytes including poster and " + tracks.size() + " tracks");
        }
    }
}
