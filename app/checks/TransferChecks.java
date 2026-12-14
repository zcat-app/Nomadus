package io.github.zcat_app.nomadus;

import android.content.Context;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import io.github.zcat_app.nomadus.SavedList.Availability;
import io.github.zcat_app.nomadus.SavedList.Kind;
import io.github.zcat_app.nomadus.TransferFile.Item;
import io.github.zcat_app.nomadus.TransferPlan.Match;

public final class TransferChecks {
    private static final String FROM = "http://source.example:8080";
    private static final String TO = "http://destination.example:8080";
    private static final String ARTICLE = "/content/wikipedia_en_all_maxi_2026-02/Bottled_water";
    private static final String VIDEO = "/content/ted_2025-11/watch/abc";
    private static final String SET = "608502be-ff78-4fc7-80f3-93705404aa63";
    private static int checks;
    private static File root;

    private static void expect(boolean pass) {
        checks++;
        if (!pass) throw new AssertionError("Check " + checks);
    }

    private interface Step { void run() throws Exception; }
    private static void rejected(Step step) throws Exception {
        try { step.run(); throw new AssertionError("Accepted invalid input"); }
        catch (IOException expected) { checks++; }
    }

    private static Context profile(String name, String server) {
        Context context = new Context(new File(root, name));
        context.getSharedPreferences("reader", 0).edit().putString("server", server).commit();
        return context;
    }

    private static Match verified(Item item) {
        Match result = new Match();
        result.verified(item);
        return result;
    }

    private static byte[] source() throws Exception {
        Context app = profile("source", FROM);
        expect(new ArticleBookmarks(app).change(FROM,
            new ArticleBookmarks.Entry(ARTICLE, "Bottled water", "Wikipedia", 111), 0, true));
        new VideoBookmarks(app).save(FROM, new VideoBookmarks.Entry("ted", VIDEO, "Beatbox", "TED"));
        SavedMapPlaces places = new SavedMapPlaces(app, URI.create(FROM));
        places.save(new Region("cz", "http://private.example/maps", new double[4], 13, false),
            "Brno", new MapPosition(16.6, 49.2, 8.5), 1.5);
        MedicineBookmarks medicines = new MedicineBookmarks(app.getNoBackupFilesDir(), FROM);
        medicines.change(new MedicineBookmarks.Entry(SET.toUpperCase(java.util.Locale.ROOT), "10", "Aspirin", "First", 112), 0, true);
        medicines.change(new MedicineBookmarks.Entry("set-two", "20", "Aspirin", "Second", 113), 1, true);
        BookmarkCollections collections = new BookmarkCollections(app.getNoBackupFilesDir(), FROM);
        BookmarkCollections.Group group = collections.create("Field notes");
        BookmarkCollections.Group other = collections.create("Čtení");
        collections.create("Empty");
        String article = BookmarkCollections.key(new SavedList.Item(Kind.ARTICLE, ARTICLE, "", "", 111, 0), "111");
        group.members.add(article);
        other.members.add(article);
        group.members.add(BookmarkCollections.key(new SavedList.Item(Kind.MEDICINE, SET, "", "", 112, 0), "112"));
        collections.save();
        byte[] bytes = TransferStore.snapshot(app, FROM).data.encode(false);
        String json = new String(bytes, StandardCharsets.UTF_8);
        for (String secret : new String[]{FROM, "private.example", "accuracy", "download", "file:", "savedAt", "binding", "status"})
            expect(!json.contains(secret));
        TransferFile data = TransferFile.parse(bytes, false);
        expect(data.items.size() == 5 && data.groups.size() == 3 && data.groups.get(2).members.isEmpty());
        expect(data.groups.get(0).members.containsAll(data.groups.get(1).members));
        expect(Arrays.equals(data.encode(false), bytes));
        return bytes;
    }

    private static void invalid(byte[] bytes) throws Exception {
        String json = new String(bytes, StandardCharsets.UTF_8);
        rejected(() -> TransferFile.parse(Arrays.copyOf(bytes, bytes.length - 1), false));
        rejected(() -> TransferFile.read(new ByteArrayInputStream(new byte[TransferFile.LIMIT + 1])));
        rejected(() -> TransferFile.parse(bytes, true));
        for (String bad : new String[]{
                json + "{}", json.replace("\"version\":1", "\"version\":2"),
                json.replace("\"version\":1", "\"version\":1,\"version\":1"),
                json.replace(ARTICLE, "https://example.org/a"), json.replace(ARTICLE, "/content/ok/%2E%2E/file"),
                json.replace(ARTICLE, "/content/ok/foo?token=secret"), json.replace(ARTICLE, "/content/ok/%252e%252e/file"),
                json.replace("\"latitude\":49.2", "\"latitude\":99"), json.replace("\"row\":\"10\"", "\"row\":\"0\""),
                json.replaceFirst("\"members\":\\[", "\"members\":[\"" + UUID.randomUUID() + "\","),
                json.replace("\"kind\":\"ARTICLE\"", "\"kind\":\"ARTICLE\",\"downloaded\":true")}) {
            expect(!bad.equals(json));
            rejected(() -> TransferFile.parse(bad.getBytes(StandardCharsets.UTF_8), false));
        }
    }

    private static void full(byte[] bytes) throws Exception {
        Context app = profile("same", FROM);
        TransferStore store = TransferStore.snapshot(app, FROM);
        TransferPlan first = store.review(TransferFile.parse(bytes, false), TransferChecks::verified);
        expect(first.additions.size() == 5 && first.newGroups.size() == 3 && first.changed);
        expect(store.commit(first));
        TransferStore restored = TransferStore.snapshot(app, FROM);
        expect(Arrays.equals(bytes, restored.data.encode(false)));
        expect(!restored.review(TransferFile.parse(bytes, false), TransferChecks::verified).changed);
        expect(new VideoBookmarks(app).list(FROM).size() == 1);
        expect(new MedicineBookmarks(app.getNoBackupFilesDir(), FROM).read().size() == 2);
        expect(new SavedMapPlaces(app, URI.create(FROM)).read().get(0).position.zoom == 8.5);
        expect(new ArticleBookmarks(app).read(FROM).size() == 1);
        expect(TransferStore.snapshot(app, TO).data.items.isEmpty());
        expect(!new File(app.getNoBackupFilesDir(), "downloads").exists());
    }

    private static void localizedNames(byte[] bytes) throws Exception {
        Context app = profile("legacy-names", FROM);
        BookmarkCollections groups = new BookmarkCollections(app.getNoBackupFilesDir(), FROM);
        for (ReaderLanguage language : ReaderLanguage.values()) {
            String label = language.catalog.get("Unfiled");
            expect(groups.error(null, label.toUpperCase(language.locale)) != null);
        }
        BookmarkCollections.Group legacy = groups.create("Sem coleção");
        groups.save();
        groups = new BookmarkCollections(app.getNoBackupFilesDir(), FROM);
        legacy = groups.find(legacy.id);
        expect(legacy.name.equals("Sem coleção") && groups.error(legacy, legacy.name) == null);
        expect(groups.error(legacy, "Viagens") == null);
        TransferStore store = TransferStore.snapshot(app, FROM);
        expect(TransferFile.parse(store.data.encode(false), false).groups.get(0).name.equals(legacy.name));
        TransferFile input = TransferFile.parse(bytes, false);
        input.groups.get(0).rename("Sem coleção");
        TransferPlan plan = store.review(input, TransferChecks::verified);
        expect(plan.newGroups.get(0).name.equals("Sem coleção (2)"));
        expect(store.commit(plan));
        TransferFile exported = TransferFile.parse(TransferStore.snapshot(app, FROM).data.encode(false), false);
        expect(exported.groups.get(0).name.equals(legacy.name));
        expect(exported.groups.get(1).members.equals(input.groups.get(0).members));
        expect(!TransferStore.snapshot(app, FROM).review(input, TransferChecks::verified).changed);
    }

    private static Match partial(Item item) {
        Match match = new Match();
        if (item.kind == Kind.ARTICLE || SET.equals(item.set)) match.status = Availability.REVIEW;
        else if (item.kind != Kind.VIDEO) match.verified(item);
        return match;
    }

    private static void mixed(byte[] bytes) throws Exception {
        Context app = profile("mixed", TO);
        File directory = app.getNoBackupFilesDir();
        BookmarkCollections existing = new BookmarkCollections(directory, TO);
        existing.create("Field notes");
        existing.save();
        SavedMapPlaces places = new SavedMapPlaces(app, URI.create(TO));
        SavedMapPlaces.Place kept = places.save(new Region("cz", "", new double[4], 10, false), "Brno",
            new MapPosition(16.6, 49.2, 11), 4);
        TransferStore before = TransferStore.snapshot(app, TO);
        TransferPlan plan = before.review(TransferFile.parse(bytes, false), TransferChecks::partial);
        expect(Arrays.equals(plan.counts, new int[]{1,1,2}));
        expect(plan.conflicts.size() == 1 && plan.newGroups.get(0).name.equals("Field notes (2)"));
        expect(!plan.same(before.review(TransferFile.parse(bytes, false), TransferChecks::verified)));
        expect(before.commit(plan));
        expect(kept.id.equals(places.read().get(0).id) && places.read().get(0).position.zoom == 11);
        expect(new MedicineBookmarks(directory, TO).read().size() == 1);
        expect(new ArticleBookmarks(app).list(TO).isEmpty() && new VideoBookmarks(app).list(TO).isEmpty());
        TransferStore after = TransferStore.snapshot(app, TO);
        TransferFile exported = TransferFile.parse(after.data.encode(false), false);
        expect(exported.items.size() == 5 && exported.groups.size() == 4);
        expect(exported.groups.get(1).members.equals(plan.input.groups.get(0).members));
        expect(!after.review(TransferFile.parse(bytes, false), TransferChecks::verified).changed);
        TransferFile pending = TransferStore.bindings(directory, TO);
        Item article = null, label = null, video = null;
        for (Item item : pending.items.values()) {
            expect(exported.items.get(item.id).identity().equals(item.identity()));
            if (item.kind == Kind.ARTICLE) article = item;
            if (item.kind == Kind.MEDICINE) label = item;
            if (item.kind == Kind.VIDEO) video = item;
        }
        expect(article != null && label != null && video != null);
        TransferStore.changePending(directory, TO, article, false);
        expect(TransferStore.snapshot(app, TO).data.items.size() == 4);
        TransferStore.changePending(directory, TO, article, true);
        expect(TransferStore.snapshot(app, TO).data.groups.get(1).members.contains(article.id));
        Item choice = new Item(Kind.ARTICLE, "Bottled water", "New edition");
        choice.path = ARTICLE.replace("2026-02", "2026-06");
        Match choices = new Match();
        Book book = new Book("edition", "Wikipedia", "", "wikipedia_en_all", "eng", "",
            choice.archive(), "2026-07", true, false, false);
        choices.suggest(choice, book);
        expect(choices.edition(choice).equals("Wikipedia · English · 2026-06"));
        Match duplicateNames = new Match();
        duplicateNames.suggest(choice, book);
        Item other = article.edition(book);
        duplicateNames.suggest(other, book);
        expect(!duplicateNames.edition(choice).equals(duplicateNames.edition(other)));
        Item medicine = label;
        rejected(() -> TransferStore.resolve(app, TO, medicine, choices, choice));
        Item namesake = new Item(Kind.MEDICINE, medicine.title, medicine.source);
        namesake.row = medicine.row;
        namesake.set = "set-two";
        rejected(() -> TransferStore.resolve(app, TO, medicine, verified(namesake), null));
        expect(TransferStore.bindings(directory, TO).items.containsKey(medicine.id));
        TransferFile clash = TransferFile.parse(bytes, false);
        clash.items.get(medicine.id).set = "different-set";
        rejected(() -> after.review(clash, TransferChecks::verified));
        TransferFile sameIdentity = TransferFile.parse(bytes, false);
        Item duplicate = new Item(Kind.ARTICLE, "Changed title", "Wikipedia");
        duplicate.path = ARTICLE;
        duplicate.id = UUID.randomUUID().toString();
        sameIdentity.items.put(duplicate.id, duplicate);
        expect(!after.review(sameIdentity, TransferChecks::partial).changed);
        expect(new ArticleBookmarks(app).change(TO,
            new ArticleBookmarks.Entry(choice.path, choice.title, choice.source, 321), 0, true));
        String localMember = BookmarkCollections.key(new SavedList.Item(Kind.ARTICLE, choice.path, "", "", 321, 0), "321");
        BookmarkCollections destination = new BookmarkCollections(directory, TO);
        destination.groups.get(0).members.add(localMember);
        destination.create("Travel").members.add(localMember);
        destination.save();
        expect(TransferStore.resolve(app, TO, article, choices, choice)
            .equals(Arrays.asList("Field notes", "Field notes (2)", "Čtení", "Travel")));
        expect(TransferStore.resolve(app, TO, video, verified(video), null).isEmpty());
        expect(TransferStore.resolve(app, TO, label, verified(label), null).equals(List.of("Field notes (2)")));
        TransferStore connected = TransferStore.snapshot(app, TO);
        expect(connected.data.items.size() == 5);
        expect(connected.data.groups.get(1).members.size() == 2 && connected.data.groups.get(2).members.size() == 1);
        expect(new ArticleBookmarks(app).read(TO).get(0).path.equals(choice.path));
        expect(!connected.review(TransferFile.parse(bytes, false), TransferChecks::partial).changed);
        expect(new MedicineBookmarks(directory, TO).read().size() == 2);
        expect(new VideoBookmarks(app).list(TO).size() == 1);
        expect(connected.data.items.values().stream().allMatch(x -> x.status == Availability.AVAILABLE));
        TransferFile incoming = TransferFile.parse(bytes, false);
        incoming.groups.get(2).members.add(article.id);
        TransferPlan union = connected.review(incoming, TransferChecks::verified);
        expect(union.changed && union.additions.isEmpty() && union.newGroups.isEmpty());
        expect(connected.commit(union));
        expect(TransferStore.snapshot(app, TO).data.groups.get(3).members.size() == 1);
    }

    private static void failure(byte[] bytes) throws Exception {
        Context app = profile("failure", TO);
        TransferStore initial = TransferStore.snapshot(app, TO);
        TransferPlan plan = initial.review(TransferFile.parse(bytes, false), TransferChecks::verified);
        app.getSharedPreferences("reader", 0).edit().putString("server", FROM).commit();
        rejected(() -> initial.commit(plan));
        app.getSharedPreferences("reader", 0).edit().putString("server", TO).commit();
        expect(initial.commit(plan));
        expect(!initial.commit(plan));
        TransferStore reloaded = TransferStore.snapshot(app, TO);
        TransferPlan retry = reloaded.review(TransferFile.parse(bytes, false), TransferChecks::verified);
        expect(!retry.changed);
        BookmarkCollections stale = new BookmarkCollections(app.getNoBackupFilesDir(), TO);
        TransferFile more = TransferFile.parse(bytes, false);
        more.groups.add(new BookmarkCollections.Group(UUID.randomUUID().toString(), "One more"));
        expect(reloaded.commit(reloaded.review(more, TransferChecks::verified)));
        rejected(stale::save);
        byte[] before = TransferStore.snapshot(app, TO).data.encode(false);
        BookmarkFiles files = new BookmarkFiles(app.getNoBackupFilesDir(), TO);
        File active = files.current();
        for (int step = 0; step < 6; step++) {
            int stop = step;
            rejected(() -> files.publish(directory -> {
                for (int i = 0; i <= stop; i++) Files.write(new File(directory, "item-" + i).toPath(), bytes);
                throw new IOException("Simulated storage failure");
            }));
            expect(active.equals(files.current()));
            expect(Arrays.equals(before, TransferStore.snapshot(app, TO).data.encode(false)));
        }
        rejected(() -> files.publish(directory -> {
            Files.write(new File(directory, "partial").toPath(), bytes);
            Thread.currentThread().interrupt();
        }));
        Thread.interrupted();
        expect(active.equals(files.current()));
    }

    private static void filter() {
        List<SavedList.Item> list = new ArrayList<>();
        for (Availability a : Availability.values()) {
            for (Kind k : Kind.values()) list.add(new SavedList.Item(k, "x", "Water", "Source", 1, 0, a));
        }
        SavedList result = new SavedList(list, "water", Kind.ARTICLE.bit(), SavedList.Order.AZ, 1, x -> 1, Availability.REVIEW.bit());
        expect(result.rows.size() == 1 && result.rows.get(0).availability == Availability.REVIEW);
        expect(Arrays.equals(result.availabilityCounts, new int[]{1,1,1}));
        expect(Arrays.equals(result.counts, new int[]{1,1,1,1}));
        expect(result.categoryCounts[0] == 1);
        int states = Availability.UNAVAILABLE.bit() | Availability.REVIEW.bit();
        SavedList both = new SavedList(list, "water", Kind.ARTICLE.bit(), SavedList.Order.AZ, 1, x -> 1, states);
        expect(both.rows.size() == 2 && both.rows.stream().noneMatch(x -> x.availability == Availability.AVAILABLE));
        expect(Arrays.equals(both.availabilityCounts, new int[]{1,1,1}));
        expect(Arrays.equals(both.counts, new int[]{2,2,2,2}));
        expect(both.categoryCounts[0] == 2);
        SavedList clearTypes = new SavedList(list, "water", 0, SavedList.Order.AZ, 0, x -> 1, states);
        expect(clearTypes.rows.size() == 8 && clearTypes.rows.stream().noneMatch(x -> x.availability == Availability.AVAILABLE));
        SavedList clearStatus = new SavedList(list, "water", Kind.ARTICLE.bit(), SavedList.Order.AZ, 1, x -> 1, 0);
        expect(clearStatus.rows.size() == 3 && clearStatus.rows.stream().allMatch(x -> x.kind == Kind.ARTICLE));
        SavedList all = new SavedList(list, "water", 0, SavedList.Order.AZ, 0, x -> 1, 0);
        expect(all.rows.size() == 12);
        ReaderText.select("cs");
        expect(ReaderText.tr("Status").equals("Stav"));
        expect(ReaderText.tr("Clear status").equals("Zrušit výběr stavů"));
        expect(ReaderText.tr("No selection shows all statuses.").equals("Bez výběru se zobrazí všechny stavy."));
        ReaderText.select("en");
    }

    private static TransferFile one(Item item) throws Exception {
        item.id = UUID.randomUUID().toString();
        TransferFile data = new TransferFile();
        data.items.put(item.id, item);
        BookmarkCollections.Group group = new BookmarkCollections.Group(UUID.randomUUID().toString(), "Incoming");
        group.members.add(item.id);
        data.groups.add(group);
        return TransferFile.parse(data.encode(false), false);
    }

    private static void editions(boolean manual) throws Exception {
        Context app = profile("edition-" + manual, TO);
        File directory = app.getNoBackupFilesDir();
        ArticleBookmarks saved = new ArticleBookmarks(app);
        expect(saved.change(TO, new ArticleBookmarks.Entry(ARTICLE, "Local title", "Wikipedia", 123), 0, true));
        BookmarkCollections collections = new BookmarkCollections(directory, TO);
        String member = BookmarkCollections.key(new SavedList.Item(Kind.ARTICLE, ARTICLE, "", "", 123, 0), "123");
        collections.create("Local").members.add(member);
        collections.save();
        TransferFile february = TransferFile.parse(TransferStore.snapshot(app, TO).data.encode(false), false);
        Item january = new Item(Kind.ARTICLE, "Previous title", "Wikipedia");
        january.path = ARTICLE.replace("2026-02", "2026-01");
        TransferFile earlier = one(january);
        earlier.groups.get(0).name = "Previous";
        TransferStore prior = TransferStore.snapshot(app, TO);
        expect(prior.commit(prior.review(earlier, TransferChecks::verified)));
        Item input = new Item(Kind.ARTICLE, "Imported title", "Wikipedia");
        input.path = ARTICLE.replace("2026-02", manual ? "2000-01" : "2026-03");
        TransferFile file = one(input);
        TransferStore store = TransferStore.snapshot(app, TO);
        int[] probes = {0};
        TransferPlan plan = store.review(file, x -> {
            probes[0]++;
            return manual ? partial(x) : verified(x);
        });
        expect(probes[0] == 1);
        expect(store.commit(plan));
        if (manual) {
            Item pending = TransferStore.bindings(directory, TO).items.get(input.id);
            expect(pending.status == Availability.REVIEW);
            Book book = new Book("edition", "Wikipedia", "", "wikipedia_en_all", "eng", "",
                input.archive().replace("2000-01", "2026-03"), "2026-03", true, false, false);
            Item choice = input.edition(book);
            Match choices = new Match();
            choices.suggest(choice, book);
            TransferStore.resolve(app, TO, pending, choices, choice);
        }
        expect(saved.read(TO).size() == 1);
        String expected = manual ? ARTICLE.replace("2026-02", "2026-03") : ARTICLE;
        ArticleBookmarks.Entry kept = saved.read(TO).get(0);
        if (!expected.equals(kept.path)) throw new AssertionError("Expected " + expected + " but opens " + kept.path);
        expect(kept.title.equals("Local title") && kept.savedAt == 123 && kept.source.equals("Wikipedia"));
        TransferStore result = TransferStore.snapshot(app, TO);
        expect(result.data.items.size() == 1);
        expect(result.data.groups.size() == 3);
        String id = result.data.items.keySet().iterator().next();
        for (BookmarkCollections.Group group : result.data.groups) expect(group.members.equals(java.util.Set.of(id)));
        expect(result.data.items.get(id).path.equals(expected));
        TransferPlan.Lookup missing = x -> { throw new AssertionError("Lost edition binding for " + x.path); };
        for (TransferFile repeat : List.of(file, february, earlier))
            expect(!result.review(repeat, missing).changed);
        // Add an older file's new membership while its source is missing. This must not retarget the row.
        BookmarkCollections.Group added = new BookmarkCollections.Group(UUID.randomUUID().toString(), "Added later");
        added.members.addAll(february.items.keySet());
        february.groups.add(added);
        expect(result.commit(result.review(february, missing)));
        TransferStore again = TransferStore.snapshot(app, TO);
        expect(again.data.items.size() == 1 && again.data.items.get(id).path.equals(expected));
        expect(saved.read(TO).size() == 1 && saved.read(TO).get(0).path.equals(expected));
        String current = BookmarkCollections.key(new SavedList.Item(Kind.ARTICLE, expected, "", "", 123, 0), "123");
        expect(TransferStore.bindings(directory, TO).items.values().stream()
            .anyMatch(x -> x.explicitEdition && current.equals(x.binding)) == manual);
        expect(!new String(again.data.encode(false), java.nio.charset.StandardCharsets.UTF_8).contains("explicitEdition"));
        for (BookmarkCollections.Group group : again.data.groups) expect(group.members.equals(java.util.Set.of(id)));
        for (TransferFile repeat : List.of(file, february, earlier)) expect(!again.review(repeat, missing).changed);
    }

    private static void reimport() throws Exception {
        Context app = profile("pending-remove", TO);
        File directory = app.getNoBackupFilesDir();
        Item video = new Item(Kind.VIDEO, "Missing", "TED");
        video.path = VIDEO;
        video.archiveId = "ted";
        TransferFile file = one(video);
        file.groups.clear();
        TransferStore initial = TransferStore.snapshot(app, TO);
        expect(initial.commit(initial.review(file, TransferChecks::partial)));
        Item saved = TransferStore.bindings(directory, TO).items.get(video.id);
        BookmarkCollections collections = new BookmarkCollections(directory, TO);
        collections.create("Only here").members.add(saved.member());
        collections.save();
        TransferStore.changePending(directory, TO, saved, false);
        TransferStore.changePending(directory, TO, saved, true);
        expect(TransferStore.snapshot(app, TO).data.groups.get(0).members.contains(video.id));
        TransferStore.changePending(directory, TO, saved, false);
        TransferStore removed = TransferStore.snapshot(app, TO);
        expect(removed.commit(removed.review(TransferFile.parse(file.encode(false), false), TransferChecks::partial)));
        expect(TransferStore.snapshot(app, TO).data.groups.get(0).members.isEmpty());
        Item fresh = TransferStore.bindings(directory, TO).items.get(video.id);
        expect(fresh.id.equals(saved.id) && !fresh.member().equals(saved.member()));
        rejected(() -> TransferStore.changePending(directory, TO, saved, false));
        expect(!new String(TransferStore.snapshot(app, TO).data.encode(false), StandardCharsets.UTF_8).contains(fresh.generation));
    }

    private static void limit(String test) throws Exception {
        Context app = profile("limit-" + test, TO);
        BookmarkCollections groups = new BookmarkCollections(app.getNoBackupFilesDir(), TO);
        TransferFile file = new TransferFile();
        if (test.equals("count")) {
            groups.create("Local");
            for (int i = 0; i < 1024; i++) file.groups.add(new BookmarkCollections.Group(UUID.randomUUID().toString(), "Incoming " + i));
        } else if (test.equals("members") || test.equals("items")) {
            int n = test.equals("items") ? 10000 : 100;
            List<ArticleBookmarks.Entry> local = new ArrayList<>();
            List<String> members = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                String path = ARTICLE + i;
                local.add(new ArticleBookmarks.Entry(path, "Water", "Wiki", 1));
                members.add(BookmarkCollections.key(new SavedList.Item(Kind.ARTICLE, path, "", "", 1, i), "1"));
            }
            app.getSharedPreferences("article-bookmarks", 0).edit().putString(TO, ArticleBookmarks.encode(local)).commit();
            if (test.equals("items")) {
                Item incoming = new Item(Kind.ARTICLE, "Water", "Wiki");
                incoming.path = ARTICLE;
                file = one(incoming);
            } else {
                file = TransferStore.snapshot(app, TO).data;
                for (int i = 0; i < 500; i++) groups.create("Local " + i).members.addAll(members);
                for (int i = 0; i < 501; i++) {
                    BookmarkCollections.Group incoming = new BookmarkCollections.Group(UUID.randomUUID().toString(), "Other " + i);
                    incoming.members.addAll(file.items.keySet());
                    file.groups.add(incoming);
                }
            }
        } else if (test.equals("suffix")) {
            String name = "a".repeat(8192);
            groups.create(name);
            file.groups.add(new BookmarkCollections.Group(UUID.randomUUID().toString(), name));
        } else if (test.equals("bytes")) {
            String text = "ž".repeat(8000);
            for (int i = 0; i < 270; i++) {
                groups.create("Local " + i + text);
                file.groups.add(new BookmarkCollections.Group(UUID.randomUUID().toString(), "Other " + i + text));
            }
        }
        groups.save();
        TransferStore initial = TransferStore.snapshot(app, TO);
        byte[] before = initial.data.encode(false);
        TransferFile valid = TransferFile.parse(file.encode(false), false);
        rejected(() -> initial.commit(initial.review(valid, TransferChecks::verified)));
        expect(Arrays.equals(before, TransferStore.snapshot(app, TO).data.encode(false)));
    }

    private static void laterLabel() throws Exception {
        TransferLookup lookup = new TransferLookup(new NomadLibrary(), () -> false);
        Item item = new Item(Kind.MEDICINE, "Aspirin", "First");
        item.set = "verified-set";
        item.row = "1";
        NomadLibrary.verifiedRow = 11;
        Match match = lookup.find(item);
        expect(match.exact != null && match.exact.row.equals("11") && match.exact.set.equals(item.set));
        expect(NomadLibrary.offsets.equals(Arrays.asList(0, 10)));
        expect(NomadLibrary.details.equals(Arrays.asList(1,2,3,4,5,6,7,8,9,11)));
        NomadLibrary.verifiedRow = -1;
        expect(lookup.find(item).exact == null);
        NomadLibrary.fail = true;
        rejected(() -> lookup.find(item));
        NomadLibrary.fail = false;
        NomadLibrary.cancel = true;
        try { rejected(() -> lookup.find(item)); }
        finally { Thread.interrupted(); NomadLibrary.cancel = false; }
        NomadLibrary.verifiedRow = 11;
        NomadLibrary.offsets.clear();
        TransferLookup cancelled = new TransferLookup(new NomadLibrary(), () -> !NomadLibrary.offsets.isEmpty());
        rejected(() -> cancelled.find(item));
        expect(NomadLibrary.offsets.equals(List.of(0)));
        expect(lookup.find(item).exact.row.equals("11"));
    }

    public static void main(String[] args) throws Exception {
        root = new File(args[0]);
        editions(false);
        editions(true);
        reimport();
        limit("count");
        limit("members");
        limit("items");
        limit("suffix");
        limit("bytes");
        laterLabel();
        byte[] bytes = source();
        invalid(bytes);
        full(bytes);
        localizedNames(bytes);
        mixed(bytes);
        failure(bytes);
        filter();
        System.out.println("PASS: " + checks + " bookmark transfer assertions");
    }
}
