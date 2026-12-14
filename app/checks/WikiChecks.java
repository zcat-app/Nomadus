package io.github.zcat_app.nomadus;

import java.io.*;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.ZipFile;
import io.github.zcat_app.nomadus.WikiArchive.*;

public final class WikiChecks {
    private static final String PREFIX = "/content/wikipedia_en_all_maxi_2026-02/";
    private static final String PATH = PREFIX + "Bottled_water";
    private static final URI BASE = URI.create("http://nomad.test:8090/kiwix");
    private static int assertions;

    public static void main(String[] args) throws Exception {
        File root = new File(args[0]);
        positions(root);
        local(root);
        editionCopies(root);
        resumedEdition(root);
        if (args.length > 1) live(root, URI.create(args[1]));
        System.out.println("PASS: " + assertions + " Wikipedia download assertions");
    }

    private static void positions(File root) throws IOException {
        String one = "http://one.test", two = "http://two.test";
        ReadingPosition first = new ReadingPosition(PATH, "Bottled water", "Wikipedia",
            "Minerální voda", "{\"quote\":\"mineral\"}", true);
        first.save(root, one);
        check(ReadingPosition.read(root, two) == null);
        ReadingPosition saved = ReadingPosition.read(root, one);
        check(saved.matches(PATH) && saved.wikipedia && saved.source.equals(first.source));
        check(saved.passage.equals(first.passage) && saved.anchor.equals(first.anchor));
        String newer = PATH.replace("2026-02", "2026-03");
        check(WikiArchive.key(PATH).equals(WikiArchive.key(newer)) && !saved.matches(newer));
        check(!saved.matches(PATH.replace("_en_", "_cs_")));
        check(!saved.matches(PATH.replace("Bottled_water", "Mineral_water")));
        first.save(root, two);
        ReadingPosition next = new ReadingPosition("/content/ifixit_en/Guides", "Guides", "iFixit",
            "", "{\"start\":true}", false);
        next.save(root, one);
        check(!ReadingPosition.read(root, one).wikipedia && ReadingPosition.read(root, one).matches(next.path));
        check(ReadingPosition.read(root, two).matches(PATH));
        check(ReadingPosition.clear(root, one) && ReadingPosition.read(root, one) == null);
        check(ReadingPosition.read(root, two).matches(PATH));
    }

    private static void check(boolean ok) {
        assertions++;
        if (!ok) throw new AssertionError("Check " + assertions);
    }

    private interface Action { void run() throws IOException; }
    private static void reject(Action action) {
        try { action.run(); throw new AssertionError("Expected failure"); }
        catch (IOException expected) { assertions++; }
    }

    private static String html(long revision) {
        return "<html><head><link rel='canonical' href='https://en.wikipedia.org/wiki/Bottled_water'>"
            + "<link rel='stylesheet' href='styles/base.css'></head><body>"
            + "<a href='https://en.wikipedia.org/wiki/?title=Bottled_water&amp;oldid=999'>reference</a>"
            + "<style>.i {background:url(./inline.svg#x)}</style><p style='background:url(bg.png)'>Text</p>"
            + "<img src='./a.webp' srcset='a.webp 1x, b.webp 2x'><img src='https://external.test/a.png'>"
            + "<div class='zim-footer'><a href='https://en.wikipedia.org/wiki/?title=Bottled_water&amp;oldid="
            + revision + "'>Wikipedia</a></div></body></html>";
    }

    private static Page page(String path, String content) throws IOException {
        return new Page(BASE, path, content.getBytes(StandardCharsets.UTF_8));
    }

    private static class Fixture extends Transfer {
        final Map<String, String> resources = new HashMap<>();
        Fixture() {
            resources.put("styles/base.css", "@import 'more.css';.a{background:url('../img/Icon.svg#ok')}");
            resources.put("styles/more.css", "@import url(base.css); .b{background:url(data:image/png;base64,abc)}");
            for (String image : Arrays.asList("a.webp", "b.webp", "img/Icon.svg", "bg.png", "inline.svg"))
                resources.put(image, image);
        }
        @Override String get(URI url, ByteArrayOutputStream out, int remaining, boolean article) throws IOException {
            String name = url.getPath().substring(("/kiwix" + PREFIX).length());
            if (!resources.containsKey(name)) throw new IOException("Missing asset " + name);
            out.write(resources.get(name).getBytes(StandardCharsets.UTF_8));
            return name.endsWith(".css") ? "text/css" : "image/webp";
        }
    }

    private static void local(File root) throws IOException {
        WikiArchive archive = new WikiArchive(root, "first");
        WikiArchive second = new WikiArchive(root, "second");
        String later = PATH.replace("2026-02", "2026-03");
        check(later.equals(WikiArchive.newerPath(PATH, Arrays.asList(
            "/content/wikipedia_en_all_maxi_2026-03", "/content/wikipedia_cs_all_maxi_2026-04"))));
        check(WikiArchive.key(later).equals(WikiArchive.key(PATH)));
        check(!WikiArchive.key(later).equals(WikiArchive.key(PATH.replace("_en_", "_cs_"))));
        check(!WikiArchive.key(later).equals(WikiArchive.key(PATH + "_other")));
        Fixture fixture = new Fixture();
        Page initial = page(PATH, html(42));
        check(initial.revision == 42);
        check(initial.assets.size() == 5);
        archive.save(fixture, BASE, initial, "Bottled water", null);
        Copy saved = archive.find(later);
        check(archive.list().size() == 1 && saved.revision == 42);
        articleRows(saved, later);
        check(second.find(PATH) == null && second.list().isEmpty());
        for (String name : fixture.resources.keySet()) {
            try (InputStream input = saved.open(URI.create(BASE + PREFIX + name), "/kiwix" + PREFIX).stream) {
                check(fixture.resources.get(name).equals(new String(input.readAllBytes(), StandardCharsets.UTF_8)));
            }
        }
        reject(() -> saved.open(URI.create(BASE + PREFIX + "missing"), "/kiwix" + PREFIX));
        reject(() -> saved.open(URI.create(BASE + PREFIX + "%2e%2e/other"), "/kiwix" + PREFIX));
        reject(() -> page(PATH, "<html>partial"));
        check(!page(PATH, html(40)).newerThan(saved));
        check(!page(PATH, html(42)).newerThan(saved));
        check(!page(PATH, html(43).replace("title=Bottled_water", "title=Another")).newerThan(saved));
        check(!page(PATH, html(43).replace("en.wikipedia.org", "cs.wikipedia.org")).newerThan(saved));
        check(!page(PATH + "_other", html(43)).newerThan(saved));
        check(!page(PATH, html(43).replace("zim-footer", "footer")).newerThan(saved));
        check(page(later, html(42)).notice(saved).startsWith("edition-"));
        check(page(later, html(43)).notice(saved).equals("revision-43"));
        check(!page(later, html(44)).notice(saved).equals("revision-43"));
        java.util.Set<String> muted = new java.util.HashSet<>();
        muted.add(WikiArchive.dismissalKey("first", PATH, page(PATH, html(43)).notice(saved)));
        muted.add(WikiArchive.dismissalKey("first", PATH, page(later, html(42)).notice(saved)));
        check(muted.size() == 2);
        check(muted.contains(WikiArchive.dismissalKey("first", PATH, page(PATH, html(43)).notice(saved))));
        check(!muted.contains(WikiArchive.dismissalKey("first", PATH, page(PATH, html(44)).notice(saved))));
        check(!muted.contains(WikiArchive.dismissalKey("second", PATH, "revision-43")));
        byte[] before = Files.readAllBytes(saved.file.toPath());
        reject(() -> archive.save(fixture, BASE, initial, "Bottled water", saved));
        Fixture failed = new Fixture();
        failed.resources.remove("img/Icon.svg");
        Page updated = page(later, html(44));
        reject(() -> archive.save(failed, BASE, updated, "Bottled water", saved));
        check(Arrays.equals(before, Files.readAllBytes(saved.file.toPath())));
        // The transfer returned 200 and a body. A status check alone would publish bad assets.
        for (String resource : Arrays.asList("a.webp", "b.webp", "styles/base.css", "styles/more.css", "img/Icon.svg")) {
            for (String wrong : Arrays.asList("application/json", "text/plain", "image/png", "text/css")) {
                Fixture errorBody = new Fixture() {
                    @Override String get(URI url, ByteArrayOutputStream out, int remaining, boolean article) throws IOException {
                        if (!url.getPath().endsWith("/" + resource)) return super.get(url, out, remaining, article);
                        out.write("{}".getBytes(StandardCharsets.UTF_8));
                        return wrong;
                    }
                };
                reject(() -> archive.save(errorBody, BASE, updated, "Bottled water", saved));
                check(Arrays.equals(before, Files.readAllBytes(saved.file.toPath())));
            }
        }
        Fixture interrupted = new Fixture() {
            @Override void progress(int count, int total) { if (count == 2) cancel(); }
        };
        reject(() -> archive.save(interrupted, BASE, updated, "Bottled water", saved));
        check(Arrays.equals(before, Files.readAllBytes(saved.file.toPath())));
        check(saved.file.getParentFile().list().length == 1);
        archive.remember(saved, 1367);
        WikiArchive reopened = new WikiArchive(root, "first");
        check(reopened.resumeAt(PATH) == 1367);
        check(reopened.resumeAt(PATH + "#History") == 0);
        check(reopened.resumeAt(PATH + "_other") == 0);
        check(reopened.resumeAt(PATH.replace("_en_", "_cs_")) == 0);
        check(reopened.resumeAt(PATH.replace("_all_", "_100_")) == 0);
        check(reopened.list().size() == 1);
        second.save(new Fixture(), BASE, initial, "Bottled water", null);
        second.remember(saved, 98);
        check(second.resumeAt(PATH) == 0);
        second.remember(second.find(PATH), 80);
        check(second.resumeAt(PATH) == 80 && reopened.resumeAt(PATH) == 1367);
        reopened.remember(reopened.find(PATH), 0);
        check(archive.resumeAt(PATH) == 0);
        archive.remember(saved, 831);
        archive.save(fixture, BASE, updated, "Bottled water", saved);
        check(archive.find(PATH).revision == 44 && archive.list().size() == 1);
        check(archive.find(PATH).savedAt == saved.savedAt);
        check(archive.resumeAt(PATH) == 0);
        archive.remember(saved, 282);
        check(archive.resumeAt(PATH) == 0);
        Copy replacement = archive.find(PATH);
        archive.remember(replacement, 129);
        check(archive.resumeAt(PATH) == 129);
        check(archive.remove(PATH) && archive.list().isEmpty());
        archive.remember(replacement, 130);
        check(archive.resumeAt(PATH) == 0 && saved.file.getParentFile().list().length == 0);
        archive.save(new Fixture(), BASE, initial, "Bottled water", null);
        check(archive.resumeAt(PATH) == 0);
    }

    private static void resumedEdition(File root) throws IOException {
        String march = PATH.replace("2026-02", "2026-03");
        Fixture fixture = new Fixture();
        WikiArchive archive = new WikiArchive(root, "resume-edition");
        archive.save(fixture, BASE, page(PATH, html(42)), "Bottled water", "February", null);
        Copy installed = archive.find(march);
        check(installed != null && installed.path.equals(PATH));
        // Continue and Start at beginning both keep exact mode on each reload, independently of the anchor.
        check(ReadingPosition.displayCopy(march, installed, true, false) == null);
        Copy reopened = new WikiArchive(root, "resume-edition").find(march);
        check(ReadingPosition.displayCopy(march, reopened, true, false) == null);
        check(ReadingPosition.displayCopy(PATH, reopened, true, false) == reopened); // Read downloaded copy
        check(ReadingPosition.displayCopy(PATH, reopened, true, true) == null); // Read server version
        check(ReadingPosition.displayCopy(march, reopened, false, false) == reopened); // Ordinary entry
        Page updated = page(march, html(43));
        reject(() -> archive.save(fixture, BASE, updated, "Bottled water", "March", null));
        check(updated.newerThan(reopened));
        archive.save(fixture, BASE, updated, "Bottled water", "March", reopened);
        Copy replacement = archive.find(march);
        check(archive.list().size() == 1 && replacement.path.equals(march) && replacement.source.equals("March"));
        check(ReadingPosition.displayCopy(march, replacement, true, false) == replacement);
        check(ReadingPosition.displayCopy(PATH, replacement, true, false) == null);
    }

    private static void editionCopies(File root) throws IOException {
        WikiArchive archive = new WikiArchive(root, "editions");
        String source = "Wikipedia · 2026-02";
        Fixture fixture = new Fixture();
        fixture.resources.put("styles/more.css", ".a{list-style-image:url(missing.png);"
            + "list-style-image:url(data:image/png;base64,abc=)} @import 'another.css';");
        fixture.resources.put("styles/another.css", ".b{color:black}");
        archive.save(fixture, BASE, page(PATH, html(42)), "Bottled water", source, null);
        Copy copy = new WikiArchive(root, "editions").find(PATH);
        check(copy != null && copy.source.equals(source));
        SavedList.Articles downloads = new SavedList.Articles();
        downloads.addCopy(copy);
        check(downloads.rows(true).get(0).source.equals(source));
        check(downloads.rows(false).get(0).source.equals(source));
        check(archive.remove(PATH));
        fixture.resources.put("styles/more.css", ".a{list-style-image:url(missing.png)}");
        reject(() -> archive.save(fixture, BASE, page(PATH, html(42)), "Bottled water", source, null));
        File old = new File(root, "legacy.zip");
        try (java.util.zip.ZipOutputStream zip = new java.util.zip.ZipOutputStream(new FileOutputStream(old))) {
            zip.putNextEntry(new java.util.zip.ZipEntry("index"));
            DataOutputStream index = new DataOutputStream(zip);
            index.writeUTF(BASE.toString());
            index.writeUTF("/content/wikipedia_cs_all_maxi_2026-09/Voda");
            index.writeUTF("Voda");
            index.writeUTF("");
            index.writeLong(42);
            index.writeLong(3L);
            zip.closeEntry();
        }
        check(new Copy(old).source.equals("Wikipedie"));
        check(Copy.legacySource("/content/wikipedia_en_100_mini_2026-01/Precipitation").equals("Wikipedia 100"));
        check(Copy.legacySource("/content/wikipedia_en_medicine_maxi_2026-10/Aspirin").equals("WikiMed"));
    }

    private static void articleRows(Copy saved, String later) {
        SavedList.Articles articles = new SavedList.Articles();
        articles.addCopy(saved);
        for (boolean downloads : new boolean[]{false, true}) {
            java.util.List<SavedList.Item> rows = articles.rows(downloads);
            check(rows.size() == 1 && rows.get(0).index == -1);
            check(articles.download(rows.get(0).id) == saved);
            check(new SavedList(rows, "DOES NOT MATCH", 0, SavedList.Order.NEWEST).rows.isEmpty());
            check(new SavedList(rows, " water ", 0, SavedList.Order.NEWEST).rows.size() == 1);
        }
        check(articles.bookmark(PATH) == null); // A retained copy cannot invalidate bookmark Undo.
        SavedList.Item first = new SavedList.Item(SavedList.Kind.ARTICLE, PREFIX + "Other", "Other", "Wikipedia", 55, 0);
        SavedList.Item restored = new SavedList.Item(SavedList.Kind.ARTICLE, later, saved.title, "Wikipedia", 33, 1);
        articles.addBookmark(first);
        articles.addBookmark(restored);
        check(articles.rows(false).size() == 2 && articles.rows(true).size() == 1);
        check(articles.rows(false).get(1) == restored);
        SavedList.Item download = articles.rows(true).get(0);
        check(download.savedAt == saved.savedAt && download.index == 1);
        check(articles.bookmark(download.id).savedAt == 33 && articles.bookmark(PATH).index == 1);
        check(articles.download(later) == saved);
        check(articles.download(later, true) == null);
        check(articles.download(later, false) == saved);
        check(articles.download(saved.path, true) == saved);
        SavedList.Item video = new SavedList.Item(SavedList.Kind.VIDEO, "video", "A water filter", "TED", 10, -1);
        SavedList.Item place = new SavedList.Item(SavedList.Kind.PLACE, "place", "Waterworks", "Brno", 11, 0);
        int places = SavedList.Kind.PLACE.bit(), videos = SavedList.Kind.VIDEO.bit();
        int downloads = SavedList.tabTypes(videos | places, true);
        check(downloads == videos && SavedList.tabTypes(downloads, false) == videos);
        check(SavedList.tabTypes(places, true) == 0 && SavedList.tabTypes(places, false) == places);
        SavedList mixed = new SavedList(Arrays.asList(download, video), " water ", downloads, SavedList.Order.AZ);
        check(mixed.rows.size() == 1 && mixed.rows.get(0) == video);
        check(Arrays.equals(mixed.counts, new int[]{1, 1, 0, 0}));
        int medicine = SavedList.Kind.MEDICINE.bit();
        check(SavedList.tabTypes(medicine | places | videos, true) == videos);
        check(mixed.counts[SavedList.Kind.MEDICINE.ordinal()] == 0);
        SavedList all = new SavedList(Arrays.asList(place, video, restored), "water", 0, SavedList.Order.AZ);
        check(all.rows.get(0) == video && Arrays.equals(all.counts, new int[]{1, 1, 1, 0}));
        SavedList.Item label = new SavedList.Item(SavedList.Kind.MEDICINE, "set", "Water", "Maker", 12, 0);
        SavedList withLabel = new SavedList(Arrays.asList(place, video, restored, label), "water", medicine, SavedList.Order.AZ);
        check(withLabel.rows.size() == 1 && withLabel.rows.get(0) == label);
        check(Arrays.equals(withLabel.counts, new int[]{1, 1, 1, 1}));
        check(new SavedList(Arrays.asList(place, video, restored), "TED", 0, SavedList.Order.AZ).rows.size() == 1);
        check(articles.bookmark(PATH) == restored); // A real re-save clears stale Undo.
    }

    private static void live(File root, URI base) throws IOException {
        WikiArchive archive = new WikiArchive(root, "live");
        for (String name : Arrays.asList("Bottled_water", "Outline_of_water")) {
            Transfer transfer = new Transfer();
            Page article = transfer.read(base, PREFIX + name);
            check(article.revision > 0 && article.assets.size() > 15);
            archive.save(transfer, base, article, name, null);
            Copy saved = archive.find(article.path);
            check(saved.revision == article.revision);
            try (ZipFile zip = new ZipFile(saved.file)) {
                check(zip.size() > article.assets.size() + 2);
                System.out.println(name + " revision " + article.revision + ", " + (zip.size() - 1) + " resources");
            }
            for (URI asset : article.assets.keySet()) {
                try (InputStream input = saved.open(asset, base.getRawPath() + PREFIX).stream) {
                    check(input.read() >= 0);
                }
            }
        }
    }
}
