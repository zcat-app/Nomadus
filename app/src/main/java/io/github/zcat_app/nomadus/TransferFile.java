package io.github.zcat_app.nomadus;

import android.util.JsonReader;
import android.util.JsonToken;
import android.util.JsonWriter;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import io.github.zcat_app.nomadus.SavedList.Kind;
import io.github.zcat_app.nomadus.SavedList.Availability;

/** Version 1 is an allowlist. Internal bindings, timestamps and status never leave the device. */
final class TransferFile {
    static final int LIMIT = 8 * 1024 * 1024;
    static final class Version extends IOException { private static final long serialVersionUID = 1; }

    String origin = "";
    final Map<String, Item> items = new LinkedHashMap<>();
    final List<BookmarkCollections.Group> groups = new ArrayList<>();

    static final class Item {
        final Kind kind;
        final String title, source;
        String id, path, archiveId, set, row, region;
        double longitude, latitude, zoom;
        // Internal fields. A binding is the destination's generation-aware membership key.
        String binding, generation;
        boolean explicitEdition;
        long savedAt;
        Availability status = Availability.AVAILABLE;

        Item(Kind kind, String title, String source) {
            this.kind = kind;
            this.title = title;
            this.source = source;
        }

        String identity() {
            switch (kind) {
                case ARTICLE: return "article:" + path;
                case VIDEO: return "video:" + archiveId.length() + ":" + archiveId + path;
                case MEDICINE: return "medicine:" + set;
                default: return "place:" + region.length() + ":" + region + ":" +
                    (longitude == 0 ? 0 : longitude) + ":" + (latitude == 0 ? 0 : latitude) + ":" + title;
            }
        }

        // Preserve the exact path above for verification. Only a verified target joins the
        // edition-independent row that Saved actually displays.
        String verifiedKey() {
            return kind == Kind.ARTICLE ? "article:" + WikiArchive.key(path) : identity();
        }

        // Old pending rows lack a generation. Undo keeps the original join key, whereas
        // importing the same portable ID after removal gets a new local generation.
        String member() { return "transfer:" + (generation == null ? id : generation); }

        SavedList.Item pending() {
            return new SavedList.Item(kind, member(), title, source, savedAt, 0, status);
        }

        String archive() { return path.substring(0, path.indexOf('/', 9)); }

        Item edition(Book book) {
            Item result = new Item(kind, title, book.title);
            result.path = book.path + path.substring(archive().length());
            if (kind == Kind.VIDEO) result.archiveId = book.id;
            return result;
        }

        void validate() throws IOException {
            check(kind != null && title != null && source != null && !title.trim().isEmpty());
            check(title.length() <= 8192 && source.length() <= 8192);
            if (kind == Kind.ARTICLE || kind == Kind.VIDEO) {
                check(path != null && path.length() < 8192 && path.startsWith("/content/"));
                URI uri = URI.create(path);
                check(uri.getRawQuery() == null && uri.getRawFragment() == null && path.indexOf('/', 9) > 9
                    && path.indexOf('/', 9) < path.length() - 1);
                String decoded = uri.getPath();
                check(!decoded.contains("\\") && decoded.indexOf('\0') < 0 && !decoded.contains("//"));
                for (String part : decoded.split("/")) check(!part.equals(".") && !part.equals(".."));
                check(!decoded.toLowerCase(java.util.Locale.ROOT).matches(".*%(?:2e|2f|5c|25).*"));
                if (kind == Kind.VIDEO) check(validToken(archiveId));
            } else if (kind == Kind.MEDICINE) {
                check(validToken(set) && set.length() <= 64 && row != null && row.matches("[1-9][0-9]{0,15}"));
                set = MedicineBookmarks.canonical(set);
            } else {
                check(validToken(region) && Math.abs(latitude) <= 90 && Math.abs(longitude) <= 180 && zoom >= -1 && zoom <= 31);
            }
        }

        private boolean validToken(String text) {
            return text != null && !text.trim().isEmpty() && text.length() <= 1024 && !text.contains("://") && !text.startsWith("/");
        }
    }

    static String fingerprint(String server) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(server.getBytes(StandardCharsets.UTF_8));
            StringBuilder result = new StringBuilder();
            for (byte b : digest) result.append(Integer.toHexString((b & 255) + 256).substring(1));
            return result.toString();
        } catch (java.security.NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }

    static void check(boolean ok) throws IOException {
        if (!ok) throw new IOException("Invalid bookmark data");
    }

    static String uuid(String text) throws IOException {
        check(text != null && text.length() == 36 && UUID.fromString(text).toString().equals(text));
        return text;
    }

    private static String text(JsonReader reader) throws IOException {
        check(reader.peek() == JsonToken.STRING);
        String value = reader.nextString();
        check(value.length() <= 8192 && value.indexOf('\0') < 0 && StandardCharsets.UTF_8.newEncoder().canEncode(value));
        return value;
    }

    private static double number(JsonReader reader) throws IOException {
        check(reader.peek() == JsonToken.NUMBER);
        return reader.nextDouble();
    }

    private static Item item(JsonReader reader, boolean internal) throws IOException {
        Map<String,String> fields = new LinkedHashMap<>();
        reader.beginObject();
        while (reader.hasNext()) {
            String name = reader.nextName();
            check(!fields.containsKey(name) && fields.size() < 14);
            switch (name) {
                case "latitude": case "longitude": case "zoom":
                    fields.put(name, Double.toString(number(reader)));
                    break;
                case "savedAt": case "binding": case "generation": case "status": case "explicitEdition":
                    check(internal);
                    fields.put(name, text(reader));
                    break;
                default: fields.put(name, text(reader));
            }
        }
        reader.endObject();
        check(fields.containsKey("kind"));
        Item value = new Item(Kind.valueOf(fields.remove("kind")), fields.remove("title"), fields.remove("source"));
        value.id = uuid(fields.remove("id"));
        switch (value.kind) {
            case ARTICLE: value.path = fields.remove("path"); break;
            case VIDEO: value.path = fields.remove("path"); value.archiveId = fields.remove("archiveId"); break;
            case MEDICINE: value.set = fields.remove("set"); value.row = fields.remove("row"); break;
            case PLACE:
                check(fields.containsKey("latitude") && fields.containsKey("longitude") && fields.containsKey("zoom"));
                value.region = fields.remove("region");
                value.longitude = Double.parseDouble(fields.remove("longitude"));
                value.latitude = Double.parseDouble(fields.remove("latitude"));
                value.zoom = Double.parseDouble(fields.remove("zoom"));
                break;
        }
        if (internal) {
            check(fields.containsKey("status") && fields.containsKey("savedAt"));
            value.status = Availability.valueOf(fields.remove("status"));
            value.savedAt = Long.parseLong(fields.remove("savedAt"));
            if (fields.containsKey("binding")) value.binding = uuid(fields.remove("binding"));
            if (fields.containsKey("explicitEdition")) {
                check(value.kind == Kind.ARTICLE && value.binding != null && "true".equals(fields.remove("explicitEdition")));
                value.explicitEdition = true;
            }
            if (fields.containsKey("generation")) value.generation = uuid(fields.remove("generation"));
            check((value.status == Availability.AVAILABLE) == (value.binding != null));
        }
        check(fields.isEmpty());
        value.validate();
        return value;
    }

    static byte[] read(InputStream input) throws IOException {
        if (input == null) throw new IOException("Missing document");
        try (InputStream stream = input) {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int n;
            while ((n = stream.read(buffer)) != -1) {
                check(bytes.size() + n <= LIMIT && !Thread.currentThread().isInterrupted());
                bytes.write(buffer, 0, n);
            }
            return bytes.toByteArray();
        }
    }

    static TransferFile parse(byte[] bytes, boolean internal) throws IOException {
        check(bytes.length <= LIMIT);
        TransferFile data = new TransferFile();
        Set<String> seen = new HashSet<>(), ids = new HashSet<>();
        int members = 0;
        try (JsonReader reader = new JsonReader(new InputStreamReader(new ByteArrayInputStream(bytes), StandardCharsets.UTF_8.newDecoder()))) {
            reader.beginObject();
            while (reader.hasNext()) {
                String name = reader.nextName();
                check(seen.add(name));
                switch (name) {
                    case "format": check(text(reader).equals(internal ? "nomadus-bindings" : "nomadus-bookmarks")); break;
                    case "version": if (number(reader) != 1) throw new Version(); break;
                    case "origin":
                        data.origin = text(reader);
                        check(data.origin.matches("[0-9a-f]{64}"));
                        break;
                    case "bookmarks":
                        reader.beginArray();
                        while (reader.hasNext()) {
                            Item entry = item(reader, internal);
                            check(data.items.size() < 10000 && data.items.put(entry.id, entry) == null);
                        }
                        reader.endArray();
                        break;
                    case "collections":
                        reader.beginArray();
                        while (reader.hasNext()) {
                            check(data.groups.size() < 1024);
                            reader.beginObject();
                            String id = null, title = null;
                            Set<String> refs = null;
                            while (reader.hasNext()) {
                                switch (reader.nextName()) {
                                    case "id": check(id == null); id = uuid(text(reader)); break;
                                    case "name": check(title == null); title = BookmarkCollections.normalizeName(text(reader)); break;
                                    case "members":
                                        check(refs == null);
                                        refs = new LinkedHashSet<>();
                                        reader.beginArray();
                                        while (reader.hasNext()) check(++members <= 100000 && refs.add(uuid(text(reader))));
                                        reader.endArray();
                                        break;
                                    default: throw new IOException("Unexpected collection field");
                                }
                            }
                            reader.endObject();
                            check(id != null && ids.add(id) && title != null && !title.isEmpty() && refs != null);
                            BookmarkCollections.Group group = new BookmarkCollections.Group(id, title);
                            group.members.addAll(refs);
                            data.groups.add(group);
                        }
                        reader.endArray();
                        break;
                    default: throw new IOException("Unexpected field");
                }
            }
            reader.endObject();
            check(reader.peek() == JsonToken.END_DOCUMENT && seen.contains("format") && seen.contains("version")
                && seen.contains("bookmarks") && seen.contains("collections"));
            for (BookmarkCollections.Group group : data.groups) check(data.items.keySet().containsAll(group.members));
            return data;
        } catch (IllegalArgumentException | IllegalStateException bad) {
            throw new IOException("Invalid bookmark data", bad);
        }
    }

    byte[] encode(boolean internal) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (JsonWriter out = new JsonWriter(new OutputStreamWriter(bytes, StandardCharsets.UTF_8))) {
            out.beginObject().name("format").value(internal ? "nomadus-bindings" : "nomadus-bookmarks").name("version").value(1);
            if (!origin.isEmpty()) out.name("origin").value(origin);
            out.name("bookmarks").beginArray();
            for (Item value : items.values()) {
                value.validate();
                out.beginObject().name("id").value(value.id).name("kind").value(value.kind.name())
                    .name("title").value(value.title).name("source").value(value.source);
                switch (value.kind) {
                    case ARTICLE: out.name("path").value(value.path); break;
                    case VIDEO: out.name("path").value(value.path).name("archiveId").value(value.archiveId); break;
                    case MEDICINE: out.name("set").value(value.set).name("row").value(value.row); break;
                    case PLACE:
                        out.name("region").value(value.region).name("longitude").value(value.longitude)
                            .name("latitude").value(value.latitude).name("zoom").value(value.zoom);
                        break;
                }
                if (internal) {
                    out.name("status").value(value.status.name()).name("savedAt").value(Long.toString(value.savedAt));
                    if (value.binding != null) out.name("binding").value(value.binding);
                    if (value.explicitEdition) out.name("explicitEdition").value("true");
                    if (value.generation != null) out.name("generation").value(value.generation);
                }
                out.endObject();
                check(bytes.size() <= LIMIT);
            }
            out.endArray().name("collections").beginArray();
            for (BookmarkCollections.Group group : groups) {
                out.beginObject().name("id").value(group.id).name("name").value(group.name).name("members").beginArray();
                for (String member : new java.util.TreeSet<>(group.members)) out.value(member);
                out.endArray().endObject();
                check(bytes.size() <= LIMIT);
            }
            out.endArray().endObject();
        }
        byte[] result = bytes.toByteArray();
        parse(result, internal);
        return result;
    }
}
