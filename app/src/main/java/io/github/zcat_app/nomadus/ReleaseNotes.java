package io.github.zcat_app.nomadus;

import java.util.ArrayList;
import java.util.List;
import static io.github.zcat_app.nomadus.ReaderText.tr;

/** Each entry belongs to one exact package version and build. Dates are optional. */
final class ReleaseNotes {
    final String version;
    final long build;
    final String date;
    final String[] changes;

    ReleaseNotes(String version, long build, String date, String... changes) {
        this.version = version;
        this.build = build;
        this.date = date;
        this.changes = changes;
    }

    String title() {
        return ReaderText.format("Version %1$s · Build\u00a0%2$d", version, build);
    }

    static List<ReleaseNotes> bundled(String version, long build) {
        return history(version, build,
            new ReleaseNotes("0.1.0", 1, null,
                tr("Continue reading your last article from the Library."),
                tr("Filter saved items by library category."),
                tr("Organize bookmarks into your own collections."),
                tr("Transfer bookmarks and collections to another device.")));
    }

    /** Keep the installed version first even when it has no notes. Never show a future build. */
    static List<ReleaseNotes> history(String version, long build, ReleaseNotes... catalog) {
        List<ReleaseNotes> entries = new ArrayList<>();
        ReleaseNotes current = new ReleaseNotes(version, build, null);
        for (ReleaseNotes entry : catalog) {
            if (entry.build == build && entry.version.equals(version)) current = entry;
            else if (entry.build < build) entries.add(entry);
        }
        entries.sort((a,b) -> Long.compare(b.build, a.build));
        entries.add(0, current);
        return entries;
    }

    /** Same visible order as NativeReaderActivity.mixedCard in Saved. */
    static int panelColor(int index, int shelfOne, int shelfTwo, int shelfThree) {
        return index % 3 == 0 ? shelfTwo : index % 3 == 1 ? shelfThree : shelfOne;
    }
}
