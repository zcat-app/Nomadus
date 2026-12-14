#!/usr/bin/env bash
# Framework JSON streams from existing Android SDK sources. No APK or emulator needed.
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd)
scratch=$(mktemp -d "${TMPDIR:-/tmp}/nomadus-transfer.XXXXXX")
trap 'rm -rf "$scratch"' EXIT
sdk=${ANDROID_HOME:-$HOME/Android/Sdk}/sources/android-36
for file in "$sdk"/android/util/{JsonReader,JsonWriter,JsonScope,JsonToken,MalformedJsonException}.java "$sdk"/com/android/internal/util/StringPool.java; do
    sed '/^@android.ravenwood.annotation.RavenwoodKeepWholeClass/d' "$file" > "$scratch/$(basename "$file")"
done
# Exercise the real serializers and stores with isolated directories, memory preferences,
# and the SDK's own JSON implementation. No production shim or third-party jar.
for file in "$sdk"/org/json/*.java; do
    sed -E '/^import (static )?(android|libcore)\./d; /@SystemApi|@UnsupportedAppUsage/d; s/@(NonNull|Nullable) //g' "$file" > "$scratch/$(basename "$file")"
done
cat > "$scratch/Context.java" <<'JAVA'
package android.content;
import java.io.File;
public class Context {
    public static final int MODE_PRIVATE = 0;
    private final File root;
    private final java.util.Map<String,SharedPreferences> data = new java.util.HashMap<>();
    public Context(File root) { this.root = root; root.mkdirs(); }
    public File getFilesDir() { return root; }
    public File getNoBackupFilesDir() { return root; }
    public SharedPreferences getSharedPreferences(String name, int mode) {
        return data.computeIfAbsent(name, n -> new SharedPreferences());
    }
}
JAVA
cat > "$scratch/SharedPreferences.java" <<'JAVA'
package android.content;
public class SharedPreferences {
    private final java.util.Map<String,String> values = new java.util.HashMap<>();
    public String getString(String key, String fallback) { return values.getOrDefault(key, fallback); }
    public Editor edit() { return new Editor(); }
    public class Editor {
        public Editor putString(String key, String value) { values.put(key, value); return this; }
        public Editor remove(String key) { values.remove(key); return this; }
        public boolean commit() { return true; }
    }
}
JAVA
cat > "$scratch/AtomicFile.java" <<'JAVA'
package android.util;
import java.io.*;
public class AtomicFile {
    private final File file;
    public AtomicFile(File file) { this.file = file; }
    public File getBaseFile() { return file; }
    public byte[] readFully() throws IOException {
        try (FileInputStream in = new FileInputStream(file)) { return in.readAllBytes(); }
    }
    public FileOutputStream startWrite() throws IOException { return new FileOutputStream(file); }
    public void finishWrite(FileOutputStream out) throws IOException { out.close(); }
    public void failWrite(FileOutputStream out) throws IOException { out.close(); }
}
JAVA
cat > "$scratch/Base64.java" <<'JAVA'
package android.util;
public class Base64 {
    public static final int NO_PADDING=1, NO_WRAP=2, URL_SAFE=4;
    public static String encodeToString(byte[] data, int flags) {
        return java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(data);
    }
}
JAVA
cat > "$scratch/NativeArticleActivity.java" <<'JAVA'
package io.github.zcat_app.nomadus;
final class NativeArticleActivity {
JAVA
sed -n '/^    static String archivePath(/,/^    }/p' "$here/../src/main/java/io/github/zcat_app/nomadus/NativeArticleActivity.java" >> "$scratch/NativeArticleActivity.java"
echo '}' >> "$scratch/NativeArticleActivity.java"
javac -d "$scratch" "$scratch"/*.java
javac -Xlint:all -Werror -Xprefer:newer -cp "$scratch" -d "$scratch" -sourcepath "$here/../src/main/java" "$here/transfer/NomadLibrary.java" "$here/TransferChecks.java"
java -cp "$scratch" io.github.zcat_app.nomadus.TransferChecks "$scratch"
