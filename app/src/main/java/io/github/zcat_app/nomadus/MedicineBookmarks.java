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
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/** A label set belongs to one NOMAD library. Its numeric row is only a lookup address. */
final class MedicineBookmarks {
    private static final int VERSION = 1;
    private final String server;
    private final File file;
    private final BookmarkFiles files;

    MedicineBookmarks(File directory, String server) {
        this.server = server;
        files = new BookmarkFiles(directory, server);
        file = new File(directory, "medicine-bookmarks-" + UUID.nameUUIDFromBytes(server.getBytes(StandardCharsets.UTF_8)));
    }

    // NOMAD folds FDA set IDs to lowercase during ingest. Numeric row IDs stay exact.
    static String canonical(String set) { return set.toLowerCase(Locale.ROOT); }

    static final class Entry {
        final String set, row, title, manufacturer;
        final long savedAt;

        Entry(String set, String row, String title, String manufacturer, long savedAt) {
            this.set = canonical(set);
            this.row = row;
            this.title = title;
            this.manufacturer = manufacturer;
            this.savedAt = savedAt;
        }

        boolean matches(String id, String labelSet) {
            return row.equals(id) && labelSet != null && set.equals(canonical(labelSet));
        }

        private boolean sameSave(Entry other) {
            return other != null && savedAt == other.savedAt && matches(other.row, other.set);
        }

        private void validate() throws IOException {
            if (set.isEmpty() || set.length() > 64 || !set.equals(set.trim())
                    || !row.matches("[1-9][0-9]{0,15}") || title.trim().isEmpty())
                throw new IOException("Invalid medicine bookmark");
        }
    }

    private File current() throws IOException {
        File active = files.current();
        return active == null ? file : new File(active, "medicines");
    }

    List<Entry> read() throws IOException {
        synchronized (MedicineBookmarks.class) {
            List<Entry> entries = new ArrayList<>();
            File file = current();
            if (!file.exists()) return entries;
            try (DataInputStream in = new DataInputStream(new BufferedInputStream(new FileInputStream(file)))) {
                if (in.readInt() != VERSION || !server.equals(in.readUTF()))
                    throw new IOException("Unexpected medicine bookmark file");
                int count = in.readInt();
                if (count < 0) throw new IOException("Invalid medicine bookmark count");
                Set<String> seen = new HashSet<>();
                for (int i = 0; i < count; i++) {
                    Entry entry = new Entry(in.readUTF(), in.readUTF(), in.readUTF(), in.readUTF(), in.readLong());
                    entry.validate();
                    if (seen.add(entry.set)) entries.add(entry);
                }
                if (in.read() != -1) throw new IOException("Unexpected medicine bookmark data");
            }
            return entries;
        }
    }

    /** Cold start can still offer All saved when there are no offline copies. */
    boolean hasEntries() {
        try {
            return !read().isEmpty();
        } catch (IOException unreadable) {
            return false;
        }
    }

    Entry find(String set) throws IOException {
        String key = canonical(set);
        for (Entry entry : read()) if (entry.set.equals(key)) return entry;
        return null;
    }

    /** Begin before requesting a search result. Its set ID is unknown until detail arrives.
     * Only replace a row that was still the same save throughout this exact lookup. */
    final class Lookup {
        private final String requested;
        private final List<Entry> before;

        Lookup(String requested) throws IOException {
            this.requested = requested;
            before = read();
        }

        void verified(Entry detail) throws IOException {
            detail.validate();
            if (!requested.equals(detail.row)) return;
            Entry original = null;
            for (Entry entry : before) if (entry.set.equals(detail.set)) original = entry;
            if (original == null || original.row.equals(detail.row)) return;
            synchronized (MedicineBookmarks.class) {
                List<Entry> entries = read();
                for (int i = 0; i < entries.size(); i++) {
                    if (!original.sameSave(entries.get(i))) continue;
                    entries.set(i, new Entry(detail.set, detail.row, detail.title, detail.manufacturer, original.savedAt));
                    write(entries);
                    return;
                }
            }
        }
    }

    /** Preserve order and timestamp on Undo. Never replace a newer save with an older one. */
    void change(Entry entry, int index, boolean save) throws IOException {
        entry.validate();
        synchronized (MedicineBookmarks.class) {
            List<Entry> entries = read();
            int position = 0;
            while (position < entries.size() && !entries.get(position).set.equals(entry.set)) position++;
            if (save == (position < entries.size())) return;
            if (save) entries.add(Math.min(Math.max(0, index), entries.size()), entry);
            else {
                if (!entry.sameSave(entries.get(position))) throw new IOException("Bookmark has changed");
                entries.remove(position);
            }
            write(entries);
        }
    }

    private void write(List<Entry> entries) throws IOException {
        writeTo(current(), entries);
    }

    void writeTo(File file, List<Entry> entries) throws IOException {
        File temporary = File.createTempFile("medicine-bookmarks-", ".tmp", file.getParentFile());
        try {
            try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(temporary)))) {
                out.writeInt(VERSION);
                out.writeUTF(server);
                out.writeInt(entries.size());
                for (Entry saved : entries) {
                    out.writeUTF(saved.set);
                    out.writeUTF(saved.row);
                    out.writeUTF(saved.title);
                    out.writeUTF(saved.manufacturer);
                    out.writeLong(saved.savedAt);
                }
            }
            Files.move(temporary.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            temporary.delete();
        }
    }
}
