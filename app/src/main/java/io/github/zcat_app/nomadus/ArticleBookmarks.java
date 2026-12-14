package io.github.zcat_app.nomadus;

import android.content.Context;
import android.content.SharedPreferences;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Bookmarks belong to the NOMAD library, independent of its discovered Kiwix endpoint. */
final class ArticleBookmarks {
    private final SharedPreferences store;
    private final File directory;

    ArticleBookmarks(Context context) {
        directory = context.getNoBackupFilesDir();
        store = context.getSharedPreferences("article-bookmarks", Context.MODE_PRIVATE);
    }

    List<Entry> list(String server) {
        try {
            return read(server);
        } catch (JSONException unreadable) {
            return Collections.emptyList();
        }
    }

    boolean change(String server, Entry entry, int position, boolean save) {
        synchronized (ArticleBookmarks.class) {
            try {
                List<Entry> rows = read(server);
                int existing = indexOf(rows, entry.path);
                if (save == (existing >= 0)) return true;
                if (save) rows.add(Math.min(Math.max(0, position), rows.size()), entry);
                else rows.remove(existing);
                String encoded = encode(rows);
                File active = new BookmarkFiles(directory, server).current();
                if (active == null) return store.edit().putString(server, encoded).commit();
                BookmarkFiles.replace(new File(active, "articles"), encoded.getBytes(StandardCharsets.UTF_8));
                return true;
            } catch (JSONException | IOException unreadable) {
                return false;
            }
        }
    }

    static String encode(List<Entry> rows) throws JSONException {
        JSONArray json = new JSONArray();
        for (Entry row : rows) {
            json.put(new JSONObject().put("path", row.path).put("title", row.title).put("source", row.source).put("savedAt", row.savedAt));
        }
        return json.toString();
    }

    // Mixed Saved must distinguish an unreadable source from a successfully read empty one.
    List<Entry> read(String server) throws JSONException {
        JSONArray json;
        synchronized (ArticleBookmarks.class) {
            try {
                File active = new BookmarkFiles(directory, server).current();
                json = new JSONArray(active == null ? store.getString(server, "[]") : BookmarkFiles.read(new File(active, "articles")));
            } catch (IOException failure) { throw new JSONException("Unreadable article bookmarks"); }
        }
        List<Entry> rows = new ArrayList<>();
        for (int i = 0; i < json.length(); i++) {
            JSONObject row = json.getJSONObject(i);
            String path = row.getString("path");
            if (NativeArticleActivity.archivePath(path) != null)
                rows.add(new Entry(path, row.getString("title"), row.optString("source", "Wikipedia"), row.optLong("savedAt", 0)));
        }
        return rows;
    }

    static int indexOf(List<Entry> rows, String path) {
        for (int i = 0; i < rows.size(); i++) if (rows.get(i).path.equals(path)) return i;
        return -1;
    }

    static final class Entry {
        final String path, title, source;
        final long savedAt;

        Entry(String path, String title, String source) {
            this(path, title, source, System.currentTimeMillis());
        }

        Entry(String path, String title, String source, long savedAt) {
            this.savedAt = savedAt;
            this.path = path;
            this.title = title;
            this.source = source;
        }
    }
}
