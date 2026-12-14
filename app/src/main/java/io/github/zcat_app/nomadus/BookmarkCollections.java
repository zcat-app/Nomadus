package io.github.zcat_app.nomadus;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Library-local personal collections. A membership only exists for a live bookmark.
 * Undo restores the original save, whereas a fresh save of the same item starts Unfiled.
 * The join key contains neither a readable title nor a path, even during the Undo window. */
final class BookmarkCollections {
    static final String UNFILED = "unfiled";
    private static final int VERSION = 1;
    private final String server;
    private final File file, directory;
    private long revision;
    final List<Group> groups = new ArrayList<>();

    static final class Group {
        final String id;
        String name;
        final Set<String> members = new HashSet<>();

        Group(String id, String name) {
            this.id = id;
            rename(name);
        }

        void rename(String value) { name = normalizeName(value); }
    }

    private static String token(String text) {
        return UUID.nameUUIDFromBytes(text.getBytes(StandardCharsets.UTF_8)).toString();
    }

    static String key(SavedList.Item item, String generation) {
        if (item.index < 0) return null;
        // SavedMapPlaces keeps the UUID when it refreshes zoom and savedAt. Only a
        // new save after removal gets a new UUID. Undo restores the original one.
        if (item.kind == SavedList.Kind.PLACE) return token(item.key());
        return token(generation.length() + ":" + generation + item.key());
    }

    BookmarkCollections(File directory, String server) throws IOException {
        this.server = server;
        this.directory = directory;
        synchronized (BookmarkCollections.class) {
            File active = new BookmarkFiles(directory, server).current();
            file = active == null ? new File(directory, "bookmark-collections-" + token(server)) : new File(active, "collections");
            if (!file.exists()) return;
            try (DataInputStream in = new DataInputStream(new BufferedInputStream(new FileInputStream(file)))) {
                if (in.readInt() != VERSION || !server.equals(in.readUTF())) throw new IOException("Wrong library");
                revision = in.readLong();
                int count = in.readInt();
                if (count < 0) throw new IOException("Invalid collection count");
                for (int i = 0; i < count; i++) {
                    Group group = new Group(in.readUTF(), in.readUTF());
                    if (find(group.id) != null || UNFILED.equals(group.id)) throw new IOException("Invalid collection ID");
                    int size = in.readInt();
                    if (size < 0) throw new IOException("Invalid member count");
                    for (int j = 0; j < size; j++) group.members.add(in.readUTF());
                    groups.add(group);
                }
                if (in.read() != -1) throw new IOException("Unexpected collection data");
            }
        }
    }

    Group find(String id) {
        for (Group group : groups) if (group.id.equals(id)) return group;
        return null;
    }

    boolean matches(String id, String key) {
        if (id == null) return true;
        if (key == null) return false;
        if (UNFILED.equals(id)) {
            for (Group group : groups) if (group.members.contains(key)) return false;
            return true;
        }
        Group group = find(id);
        return group != null && group.members.contains(key);
    }

    List<SavedList.Item> scope(List<SavedList.Item> items, Map<String, String> keys, String id) {
        if (id == null) return items;
        List<SavedList.Item> scoped = new ArrayList<>();
        for (SavedList.Item item : items)
            if (item.index >= 0 && matches(id, keys.get(item.key()))) scoped.add(item);
        return scoped;
    }

    // Match the preview's trim(), including non-breaking spaces and the byte order mark.
    // Interior whitespace is part of the reader's chosen name.
    static String normalizeName(String value) {
        int start = 0, end = value.length();
        while (start < end && spacing(value.charAt(start))) start++;
        while (end > start && spacing(value.charAt(end - 1))) end--;
        return value.substring(start, end);
    }

    private static boolean spacing(char c) {
        return Character.isWhitespace(c) || Character.isSpaceChar(c) || c == 0xfeff;
    }

    String error(Group editing, String name) {
        name = normalizeName(name);
        if (name.isEmpty()) return "Enter a collection name.";
        // A collection created before a language was added may already use its label.
        if (editing == null || !editing.name.equalsIgnoreCase(name)) {
            for (ReaderLanguage language : ReaderLanguage.values())
                if (name.equalsIgnoreCase(language.catalog.get("Unfiled")))
                    return "Unfiled is automatic. Choose another name.";
        }
        for (Group group : groups)
            if (group != editing && group.name.equalsIgnoreCase(name)) return "That name is already in use.";
        return null;
    }

    Group create(String name) {
        Group group = new Group(UUID.randomUUID().toString(), name);
        groups.add(group);
        return group;
    }

    void save() throws IOException {
        synchronized (BookmarkCollections.class) {
            if (new BookmarkCollections(directory, server).revision != revision)
                throw new IOException("Collections changed");
            writeTo(file);
            revision++;
        }
    }

    void writeTo(File file) throws IOException {
        File tmp = File.createTempFile("collections-", ".tmp", file.getParentFile());
        try {
            try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(tmp)))) {
                out.writeInt(VERSION);
                out.writeUTF(server);
                out.writeLong(revision + 1);
                out.writeInt(groups.size());
                for (Group group : groups) {
                    out.writeUTF(group.id);
                    out.writeUTF(group.name);
                    out.writeInt(group.members.size());
                    for (String key : group.members) out.writeUTF(key);
                }
            }
            Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            tmp.delete();
        }
    }
}
