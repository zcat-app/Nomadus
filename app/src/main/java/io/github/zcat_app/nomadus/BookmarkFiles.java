package io.github.zcat_app.nomadus;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.UUID;

/**
 * Each library has two metadata slots. No pointer means the original, pre-transfer stores.
 * Never edit the current slot while importing. A crash before the atomic rename leaves
 * the complete old generation selected. A crash after it leaves the complete new one.
 * A subsequent transfer clears any abandoned staging slot before reuse.
 */
final class BookmarkFiles {
    interface Stage { void write(File directory) throws Exception; }
    private final File root, pointer;

    BookmarkFiles(File directory, String server) {
        root = new File(directory, "transfer-" + UUID.nameUUIDFromBytes(server.getBytes(StandardCharsets.UTF_8)));
        pointer = new File(root, "active");
    }

    File current() throws IOException {
        if (!pointer.exists()) return null;
        byte[] bytes = Files.readAllBytes(pointer.toPath());
        if (bytes.length != 1 || (bytes[0] != 0 && bytes[0] != 1)) throw new IOException("Invalid bookmark generation");
        File selected = new File(root, Integer.toString(bytes[0]));
        if (!selected.isDirectory()) throw new IOException("Missing bookmark generation");
        return selected;
    }

    static String read(File file) throws IOException {
        return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
    }

    static void replace(File file, byte[] bytes) throws IOException {
        File tmp = File.createTempFile("writing", ".tmp", file.getParentFile());
        try {
            try (FileOutputStream stream = new FileOutputStream(tmp)) {
                stream.write(bytes);
                stream.getFD().sync();
            }
            Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            tmp.delete();
        }
    }

    private static void syncDirectory(File directory) throws IOException {
        try (FileChannel channel = FileChannel.open(directory.toPath())) { channel.force(true); }
    }

    private static void clear(File slot) throws IOException {
        File[] files = slot.listFiles();
        if (files == null) throw new IOException("Cannot read bookmark slot");
        for (File file : files) Files.delete(file.toPath());
    }

    void publish(Stage stage) throws Exception {
        File before = current();
        byte next = (byte) (before == null || before.getName().equals("1") ? 0 : 1);
        File slot = new File(root, Integer.toString(next));
        Files.createDirectories(slot.toPath());
        clear(slot);
        stage.write(slot);
        File[] files = slot.listFiles();
        if (files == null || files.length == 0) throw new IOException("Incomplete bookmark generation");
        for (File file : files) {
            try (FileOutputStream out = new FileOutputStream(file, true)) { out.getFD().sync(); }
        }
        syncDirectory(slot);
        syncDirectory(root);
        syncDirectory(root.getParentFile());
        if (Thread.currentThread().isInterrupted()) throw new IOException("Cancelled");
        replace(pointer, new byte[]{next});
        // Only obsolete metadata is cleaned. The pointer already makes this commit final.
        try {
            syncDirectory(root);
            if (before != null) clear(before);
        } catch (IOException ignored) {
            // Leave the previous complete generation intact if durability is uncertain.
        }
    }
}
