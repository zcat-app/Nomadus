package io.github.zcat_app.nomadus;

import android.content.Context;
import android.util.AtomicFile;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/** A video is identified by its library, archive ID and item path, even if its stream URL changes. */
final class VideoBookmarks {
    private final File directory, root;

    VideoBookmarks(Context context) {
        directory = context.getFilesDir();
        root = context.getNoBackupFilesDir();
    }

    List<Entry> list(String server) throws IOException {
        synchronized (VideoBookmarks.class) {
            return new ArrayList<>(read(file(server)).values());
        }
    }

    boolean save(String server, Entry entry) throws IOException {
        synchronized (VideoBookmarks.class) {
            AtomicFile file = file(server);
            LinkedHashMap<String, Entry> bookmarks = read(file);
            if (bookmarks.containsKey(entry.key())) return true;
            LinkedHashMap<String, Entry> withNew = new LinkedHashMap<>();
            withNew.put(entry.key(), entry.newSave());
            withNew.putAll(bookmarks);
            write(file, withNew.values());
            return true;
        }
    }

    Removal remove(String server, Collection<String> keys) throws IOException {
        synchronized (VideoBookmarks.class) {
            AtomicFile file = file(server);
            LinkedHashMap<String, Entry> bookmarks = read(file);
            Map<String, String> originalSaves = new LinkedHashMap<>();
            for (Entry entry : bookmarks.values()) originalSaves.put(entry.key(), entry.saveId);
            Map<String, Entry> removed = new LinkedHashMap<>();
            for (String key : keys) {
                Entry entry = bookmarks.remove(key);
                if (entry != null) removed.put(key, entry);
            }
            if (!removed.isEmpty()) write(file, bookmarks.values());
            return new Removal(server, originalSaves, removed);
        }
    }

    void undo(String server, Removal removal) throws IOException {
        if (!server.equals(removal.server) || removal.entries.isEmpty()) return;
        synchronized (VideoBookmarks.class) {
            AtomicFile file = file(server);
            LinkedHashMap<String, Entry> current = read(file);
            if (current.keySet().containsAll(removal.entries.keySet())) return;
            LinkedHashMap<String, Entry> merged = new LinkedHashMap<>(current);
            // An intervening save or re-save stays in its current place. Restore the rest in batch order.
            for (Map.Entry<String, String> saved : removal.originalSaves.entrySet()) {
                String key = saved.getKey();
                Entry row = current.get(key);
                if (row != null && !Objects.equals(row.saveId, saved.getValue())) continue;
                if (row == null) row = removal.entries.get(key);
                if (row != null) {
                    merged.remove(key);
                    merged.put(key, row);
                }
            }
            write(file, merged.values());
        }
    }

    // Home removes one row. Retain its identity and date across activity recreation.
    void restoreOne(String server, Entry entry, int index) throws IOException {
        synchronized (VideoBookmarks.class) {
            AtomicFile file = file(server);
            LinkedHashMap<String, Entry> current = read(file);
            if (current.containsKey(entry.key())) return;
            List<Entry> rows = new ArrayList<>(current.values());
            rows.add(Math.min(index, rows.size()), entry);
            write(file, rows);
        }
    }

    static void stage(File directory, List<Entry> entries) throws IOException {
        write(new AtomicFile(new File(directory, "videos")), entries);
    }

    private AtomicFile file(String server) throws IOException {
        File active = new BookmarkFiles(root, server).current();
        if (active != null) return new AtomicFile(new File(active, "videos"));
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(server.getBytes(StandardCharsets.UTF_8));
            String suffix = Base64.encodeToString(digest, Base64.NO_PADDING | Base64.NO_WRAP | Base64.URL_SAFE);
            return new AtomicFile(new File(directory, "video-bookmarks-" + suffix + ".json"));
        } catch (NoSuchAlgorithmException unavailable) {
            throw new AssertionError(unavailable);
        }
    }

    private static LinkedHashMap<String, Entry> read(AtomicFile file) throws IOException {
        LinkedHashMap<String, Entry> rows = new LinkedHashMap<>();
        try {
            JSONArray data = new JSONArray(new String(file.readFully(), StandardCharsets.UTF_8));
            for (int i = 0; i < data.length(); i++) {
                JSONObject row = data.getJSONObject(i);
                Entry entry = new Entry(row.getString("archiveId"), row.getString("path"),
                    row.getString("title"), row.getString("source"), row.optString("saveId", null), row.optLong("savedAt", 0));
                rows.put(entry.key(), entry);
            }
        } catch (FileNotFoundException missing) {
            if (file.getBaseFile().exists()) throw missing;
        } catch (JSONException | IllegalArgumentException badData) {
            throw new IOException("Could not read Saved videos", badData);
        }
        return rows;
    }

    private static void write(AtomicFile file, Collection<Entry> rows) throws IOException {
        byte[] bytes;
        try {
            JSONArray data = new JSONArray();
            for (Entry entry : rows) {
                data.put(new JSONObject().put("archiveId", entry.archiveId).put("path", entry.path)
                    .put("title", entry.title).put("source", entry.source).put("saveId", entry.saveId)
                    .put("savedAt", entry.savedAt));
            }
            bytes = data.toString().getBytes(StandardCharsets.UTF_8);
        } catch (JSONException invalid) {
            throw new IOException("Could not write Saved videos", invalid);
        }
        FileOutputStream output = file.startWrite();
        try {
            output.write(bytes);
            output.getFD().sync();
        } catch (IOException failure) {
            file.failWrite(output);
            throw failure;
        }
        file.finishWrite(output);
        if (!Arrays.equals(bytes, file.readFully())) throw new IOException("Could not update Saved videos");
    }

    static String key(String archiveId, String path) {
        // Length prefix keeps the key unambiguous with any server catalog ID.
        return archiveId.length() + ":" + archiveId + path;
    }

    static final class Entry {
        final String archiveId, path, title, source;
        final String saveId;
        final long savedAt;

        Entry(String archiveId, String path, String title, String source) {
            this(archiveId, path, title, source, null, 0);
        }

        Entry(String archiveId, String path, String title, String source, String saveId, long savedAt) {
            if (archiveId.isEmpty() || NativeArticleActivity.archivePath(path) == null)
                throw new IllegalArgumentException("Invalid video identity");
            this.archiveId = archiveId;
            this.path = path;
            this.title = title;
            this.source = source;
            this.saveId = saveId;
            this.savedAt = savedAt;
        }

        private Entry newSave() {
            return new Entry(archiveId, path, title, source, UUID.randomUUID().toString(), System.currentTimeMillis());
        }

        String key() { return VideoBookmarks.key(archiveId, path); }
    }

    static final class Removal {
        final String server;
        final Map<String, String> originalSaves;
        final Map<String, Entry> entries;

        Removal(String server, Map<String, String> originalSaves, Map<String, Entry> entries) {
            this.server = server;
            this.originalSaves = originalSaves;
            this.entries = entries;
        }
    }
}
