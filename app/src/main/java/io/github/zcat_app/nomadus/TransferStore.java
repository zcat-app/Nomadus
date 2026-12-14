package io.github.zcat_app.nomadus;

import android.content.Context;
import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import io.github.zcat_app.nomadus.SavedList.Availability;
import io.github.zcat_app.nomadus.SavedList.Kind;
import io.github.zcat_app.nomadus.TransferFile.Item;

/** One consistent snapshot of live saves, unresolved entries and generation-aware joins. */
final class TransferStore {
    private final Context context;
    private final String server;
    private final BookmarkFiles files;
    private final List<ArticleBookmarks.Entry> articles;
    private final List<VideoBookmarks.Entry> videos;
    private final List<SavedMapPlaces.Place> places;
    private final List<MedicineBookmarks.Entry> labels;
    private final MedicineBookmarks medicines;
    private final BookmarkCollections collections;
    private final TransferFile bindings;
    private final Map<String,String> aliases = new HashMap<>();
    private final Map<String,String> keys = new HashMap<>();
    private final Map<String,String> byMember = new HashMap<>();
    final TransferFile data = new TransferFile();

    private interface Operation<T> { T run() throws Exception; }

    /** Existing editors use the same monitors. Never wait for the server with these held. */
    private static <T> T locked(Operation<T> op) throws Exception {
        synchronized (ArticleBookmarks.class) {
            synchronized (VideoBookmarks.class) {
                synchronized (SavedMapPlaces.class) {
                    synchronized (MedicineBookmarks.class) {
                        synchronized (BookmarkCollections.class) {
                            return op.run();
                        }
                    }
                }
            }
        }
    }

    static TransferStore snapshot(Context context, String server) throws Exception {
        return locked(() -> new TransferStore(context, server));
    }

    static TransferFile bindings(File root, String server) throws IOException {
        synchronized (BookmarkCollections.class) {
            File active = new BookmarkFiles(root, server).current();
            if (active == null) return new TransferFile();
            return TransferFile.parse(Files.readAllBytes(new File(active, "bindings").toPath()), true);
        }
    }

    private TransferStore(Context context, String server) throws Exception {
        this.context = context;
        this.server = server;
        File root = context.getNoBackupFilesDir();
        files = new BookmarkFiles(root, server);
        collections = new BookmarkCollections(root, server);
        articles = new ArticleBookmarks(context).read(server);
        videos = new VideoBookmarks(context).list(server);
        places = new SavedMapPlaces(context, URI.create(server)).read();
        medicines = new MedicineBookmarks(root, server);
        labels = medicines.read();
        bindings = bindings(root, server);
        data.origin = TransferFile.fingerprint(server);
        index();
    }

    private void index() throws IOException {
        data.items.clear();
        data.groups.clear();
        keys.clear();
        byMember.clear();
        aliases.clear();
        for (ArticleBookmarks.Entry entry : articles) {
            Item item = new Item(Kind.ARTICLE, entry.title, entry.source);
            item.path = entry.path;
            add(item, entry.path, Long.toString(entry.savedAt));
        }
        for (VideoBookmarks.Entry entry : videos) {
            Item item = new Item(Kind.VIDEO, entry.title, entry.source);
            item.path = entry.path;
            item.archiveId = entry.archiveId;
            add(item, entry.key(), entry.saveId == null ? Long.toString(entry.savedAt) : entry.saveId);
        }
        for (SavedMapPlaces.Place entry : places) {
            Item item = new Item(Kind.PLACE, entry.name, entry.regionName);
            item.region = entry.regionId;
            item.longitude = entry.position.longitude;
            item.latitude = entry.position.latitude;
            item.zoom = entry.position.zoom;
            add(item, entry.id, entry.id);
        }
        for (MedicineBookmarks.Entry entry : labels) {
            Item item = new Item(Kind.MEDICINE, entry.title, entry.manufacturer);
            item.set = entry.set;
            item.row = entry.row;
            add(item, entry.set, Long.toString(entry.savedAt));
        }
        // A fresh save after removal must never inherit an obsolete destination mapping.
        bindings.items.values().removeIf(x -> x.binding != null && !byMember.containsKey(x.binding));
        for (Item entry : bindings.items.values()) {
            if (entry.binding == null) {
                remember(entry, entry.member());
            } else {
                aliases.put(entry.identity(), byMember.get(entry.binding));
            }
        }
        for (BookmarkCollections.Group group : collections.groups) {
            BookmarkCollections.Group result = new BookmarkCollections.Group(group.id, group.name);
            for (String member : group.members) {
                String id = byMember.get(member);
                if (id != null) result.members.add(id);
            }
            data.groups.add(result);
        }
    }

    private static String transferId(Item item) {
        return UUID.nameUUIDFromBytes(("nomadus:" + item.identity()).getBytes(StandardCharsets.UTF_8)).toString();
    }

    private void add(Item item, String id, String generation) throws IOException {
        SavedList.Item saved = new SavedList.Item(item.kind, id, item.title, item.source, 0, 0);
        String member = BookmarkCollections.key(saved, generation);
        item.id = transferId(item);
        // A reader may have independently saved the very item an older transfer is waiting for.
        if (bindings.items.containsKey(item.id) && bindings.items.get(item.id).binding == null)
            item.id = member;
        remember(item, member);
    }

    private void remember(Item item, String member) throws IOException {
        TransferFile.check(data.items.put(item.id, item) == null);
        keys.put(item.id, member);
        byMember.put(member, item.id);
    }

    TransferPlan review(TransferFile input, TransferPlan.Lookup lookup) throws Exception {
        for (Item item : input.items.values()) {
            Item known = bindings.items.get(item.id);
            if (known != null) TransferFile.check(known.identity().equals(item.identity()));
        }
        return new TransferPlan(input, data, aliases, lookup);
    }

    private void active() throws IOException {
        TransferFile.check(server.equals(context.getSharedPreferences("reader", Context.MODE_PRIVATE).getString("server", "")));
    }

    boolean commit(TransferPlan plan) throws Exception {
        return locked(() -> {
            active();
            TransferStore now = new TransferStore(context, server);
            if (!Arrays.equals(now.data.encode(false), plan.snapshot) || !now.keys.equals(keys)
                    || !now.aliases.equals(aliases)) return false;
            for (Map.Entry<String,TransferPlan.Match> add : plan.additions.entrySet()) {
                Item original = plan.input.items.get(add.getKey());
                TransferPlan.Match result = add.getValue();
                String key;
                if (result.exact == null) {
                    original.status = result.status;
                    original.savedAt = System.currentTimeMillis();
                    original.generation = UUID.randomUUID().toString();
                    now.bindings.items.put(original.id, original);
                    key = original.member();
                } else {
                    TransferFile.check(original.identity().equals(result.exact.identity()));
                    key = now.insert(result.exact);
                    if (!original.id.equals(transferId(original))) {
                        original.binding = key;
                        now.bindings.items.put(original.id, original);
                    }
                }
                now.keys.put(original.id, key);
            }
            for (Item matched : plan.matchedEditions) {
                matched.binding = now.keys.get(plan.references.get(matched.id));
                TransferFile.check(matched.binding != null);
                now.bindings.items.put(matched.id, matched);
            }
            plan.memberships(now.collections, now.keys);
            now.publish();
            return true;
        });
    }

    private String insert(Item item) throws IOException {
        String verified = item.verifiedKey();
        for (Item saved : data.items.values())
            if (saved.status == Availability.AVAILABLE && saved.verifiedKey().equals(verified)) return keys.get(saved.id);
        long now = System.currentTimeMillis();
        String id, generation = Long.toString(now);
        switch (item.kind) {
            case ARTICLE:
                id = item.path;
                articles.add(new ArticleBookmarks.Entry(id, item.title, item.source, now));
                break;
            case VIDEO:
                generation = UUID.randomUUID().toString();
                VideoBookmarks.Entry video = new VideoBookmarks.Entry(item.archiveId, item.path, item.title,
                    item.source, generation, now);
                id = video.key();
                videos.add(video);
                break;
            case MEDICINE:
                id = item.set;
                labels.add(new MedicineBookmarks.Entry(id, item.row, item.title, item.source, now));
                break;
            default:
                id = UUID.randomUUID().toString();
                places.add(new SavedMapPlaces.Place(id, item.title, item.region, item.source,
                    new MapPosition(item.longitude, item.latitude, item.zoom), Double.NaN));
        }
        return BookmarkCollections.key(new SavedList.Item(item.kind, id, item.title, item.source, now, 0), generation);
    }

    // A verified duplicate normally keeps the local edition. Only a reader's explicit
    // choice moves the row and its generation-aware joins to a different archive.
    private String chooseEdition(String member, Item target) throws IOException {
        Item old = data.items.get(byMember.get(member));
        if (old == null || old.path.equals(target.path)) return member;
        TransferFile.check(old.kind == Kind.ARTICLE && old.verifiedKey().equals(target.verifiedKey()));
        int index = ArticleBookmarks.indexOf(articles, old.path);
        TransferFile.check(index >= 0);
        ArticleBookmarks.Entry entry = articles.get(index);
        articles.set(index, new ArticleBookmarks.Entry(target.path, entry.title, entry.source, entry.savedAt));
        String next = BookmarkCollections.key(new SavedList.Item(Kind.ARTICLE, target.path, entry.title,
            entry.source, entry.savedAt, index), Long.toString(entry.savedAt));
        for (BookmarkCollections.Group group : collections.groups)
            if (group.members.remove(member)) group.members.add(next);
        for (Item alias : bindings.items.values())
            if (member.equals(alias.binding)) alias.binding = next;
        // A later import of the previous edition must still merge if its archive is gone.
        old.binding = next;
        bindings.items.putIfAbsent(old.id, old);
        return next;
    }

    static List<String> resolve(Context context, String server, Item item, TransferPlan.Match result, Item choice) throws Exception {
        return locked(() -> {
            TransferStore now = new TransferStore(context, server);
            Item original = now.bindings.items.get(item.id);
            TransferFile.check(original != null && original.binding == null && original.savedAt == item.savedAt
                && original.member().equals(item.member()) && original.identity().equals(item.identity()));
            Item target = result.exact;
            if (choice != null) {
                TransferFile.check(item.kind != Kind.MEDICINE);
                target = null;
                for (Item edition : result.choices) if (edition.identity().equals(choice.identity())) target = edition;
                TransferFile.check(target != null);
            }
            String member = original.member();
            if (target == null) {
                original.status = result.status;
            } else {
                if (choice == null) TransferFile.check(target.identity().equals(original.identity()));
                member = now.insert(target);
                original.explicitEdition = choice != null && target.kind == Kind.ARTICLE;
                if (original.explicitEdition) member = now.chooseEdition(member, target);
                for (BookmarkCollections.Group group : now.collections.groups)
                    if (group.members.remove(original.member())) group.members.add(member);
                String destinationId = now.byMember.get(member);
                boolean sameEdition = destinationId == null || now.data.items.get(destinationId).identity().equals(original.identity());
                if (!original.explicitEdition && sameEdition && target.identity().equals(original.identity()) && original.id.equals(transferId(original)))
                    now.bindings.items.remove(item.id);
                else {
                    original.status = Availability.AVAILABLE;
                    original.binding = member;
                }
            }
            List<String> names = new ArrayList<>();
            for (BookmarkCollections.Group group : now.collections.groups)
                if (group.members.contains(member)) names.add(group.name);
            now.publish();
            return names;
        });
    }

    static void changePending(File root, String server, Item item, boolean restore) throws IOException {
        synchronized (BookmarkCollections.class) {
            TransferFile current = bindings(root, server);
            Item previous = current.items.get(item.id);
            if (restore) {
                TransferFile.check(previous == null);
                current.items.put(item.id, item);
            } else {
                TransferFile.check(previous != null && previous.binding == null && previous.savedAt == item.savedAt
                    && previous.member().equals(item.member()));
                current.items.remove(item.id);
            }
            BookmarkFiles.replace(new File(new BookmarkFiles(root, server).current(), "bindings"), current.encode(true));
        }
    }

    private void publish() throws Exception {
        active();
        // Validate the actual merged export, including renamed collections, live memberships
        // and the encoded byte limit. Both individual files may be valid while their union is not.
        index();
        data.encode(false);
        files.publish(slot -> {
            BookmarkFiles.replace(new File(slot, "articles"), ArticleBookmarks.encode(articles).getBytes(StandardCharsets.UTF_8));
            BookmarkFiles.replace(new File(slot, "places"), SavedMapPlaces.encode(places).getBytes(StandardCharsets.UTF_8));
            VideoBookmarks.stage(slot, videos);
            medicines.writeTo(new File(slot, "medicines"), labels);
            collections.writeTo(new File(slot, "collections"));
            BookmarkFiles.replace(new File(slot, "bindings"), bindings.encode(true));
            active();
        });
    }
}
