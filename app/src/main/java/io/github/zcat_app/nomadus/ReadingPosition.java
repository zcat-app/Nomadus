package io.github.zcat_app.nomadus;

import java.io.*;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.UUID;

/** One private checkpoint per NOMAD origin. Never use WikiArchive.key: it strips release dates. */
final class ReadingPosition {
    final String path, title, source, passage, anchor;
    final boolean wikipedia;

    ReadingPosition(String path, String title, String source, String passage, String anchor, boolean wikipedia) {
        this.path = path;
        this.title = title;
        this.source = source;
        this.passage = passage;
        this.anchor = anchor;
        this.wikipedia = wikipedia;
    }

    static WikiArchive.Copy displayCopy(String requested, WikiArchive.Copy installed, boolean exact, boolean server) {
        if (server || installed == null) return null;
        return !exact || samePath(requested, installed.path) ? installed : null;
    }

    boolean matches(String other) {
        return samePath(path, other);
    }

    private static boolean samePath(String path, String other) {
        if (other == null) return false;
        try {
            return URI.create(path).equals(URI.create(other));
        } catch (IllegalArgumentException invalid) {
            return false;
        }
    }

    private static File file(File root, String library) {
        return new File(root, "reading-" + UUID.nameUUIDFromBytes(library.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    }

    static ReadingPosition read(File root, String library) {
        try (DataInputStream in = new DataInputStream(new FileInputStream(file(root, library)))) {
            if (in.readInt() != 1 || !library.equals(in.readUTF())) return null;
            return new ReadingPosition(in.readUTF(), in.readUTF(), in.readUTF(), in.readUTF(), in.readUTF(), in.readBoolean());
        } catch (IOException missing) {
            return null;
        }
    }

    void save(File root, String library) throws IOException {
        File target = file(root, library);
        File tmp = File.createTempFile("reading-", ".tmp", root);
        try {
            try (DataOutputStream out = new DataOutputStream(new FileOutputStream(tmp))) {
                out.writeInt(1);
                out.writeUTF(library);
                out.writeUTF(path);
                out.writeUTF(title);
                out.writeUTF(source);
                out.writeUTF(passage);
                out.writeUTF(anchor);
                out.writeBoolean(wikipedia);
            }
            Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            tmp.delete();
        }
    }

    static boolean clear(File root, String library) {
        File target = file(root, library);
        return target.delete() || !target.exists();
    }
}
