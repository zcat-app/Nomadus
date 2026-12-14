package io.github.zcat_app.nomadus;

import java.util.List;

public final class AboutChecks {
    private static int assertions;

    public static void main(String[] args) {
        check(!AboutLinks.available(false, false), "no network or local-only connection");
        check(!AboutLinks.available(true, false), "internet advertised but not validated");
        check(!AboutLinks.available(false, true), "validation alone is insufficient");
        check(AboutLinks.available(true, true), "validated internet");
        check(AboutLinks.PROJECT.equals("https://github.com/zcat-app/Nomadus"), "confirmed project");
        check(AboutLinks.CONTACT.equals("https://bsky.app/profile/zcat-app.bsky.social"), "confirmed contact");
        String version = "0.1.0";
        ReaderText.select("en");
        List<ReleaseNotes> installed = ReleaseNotes.bundled(version, 1);
        check(installed.size() == 1, "only the reviewed build");
        ReleaseNotes first = installed.get(0);
        check(first.title().equals("Version 0.1.0 · Build\u00a01"), "installed title");
        check(first.date == null, "no invented release date");
        check(first.changes.length == 4, "four reviewed changes");
        check(first.changes[0].startsWith("Continue reading"), "English notes");
        ReaderText.select("cs");
        ReleaseNotes czech = ReleaseNotes.bundled(version, 1).get(0);
        check(czech.title().equals("Verze 0.1.0 · Sestavení\u00a01"), "Czech title");
        check(czech.changes.length == first.changes.length, "same releases in both languages");
        for (int i = 0; i < first.changes.length; i++)
            check(!czech.changes[i].equals(first.changes[i]) && !czech.changes[i].isEmpty(), "Czech note " + i);
        for (String key : new String[]{"About Nomadus", "Changelog", "What’s new", "Release date unavailable",
                "Project and contact", "Project on GitHub", "Contact on Bluesky", "Version unavailable",
                "No release notes are available for this build.", "Connect to the internet to open this link.",
                "No browser is available to open this link."})
            check(!ReaderText.tr(key).equals(key), "Czech " + key);

        check(ReleaseNotes.bundled("different", 1).get(0).changes.length == 0, "same code, different version");
        check(ReleaseNotes.bundled(version, 2).get(0).changes.length == 0, "same version, different code");
        check(ReleaseNotes.history(version, 1).get(0).changes.length == 0, "empty catalog");
        ReleaseNotes second = new ReleaseNotes("test", 2, "date", "second");
        ReleaseNotes third = new ReleaseNotes("test", 3, null, "third");
        ReleaseNotes fourth = new ReleaseNotes("test", 4, null, "fourth");
        List<ReleaseNotes> sorted = ReleaseNotes.history("test", 3, first, fourth, third, second);
        check(sorted.size() == 3 && sorted.get(0) == third && sorted.get(1) == second
            && sorted.get(2) == first, "newest first, future builds excluded");
        check("date".equals(sorted.get(1).date), "per-release date preserved");
        List<ReleaseNotes> missing = ReleaseNotes.history("test", 4, second, first);
        check(missing.size() == 3 && missing.get(0).changes.length == 0 && missing.get(1) == second,
            "missing current notes preserve history");
        int[] expected = {2, 3, 1, 2, 3, 1};
        for (int i = 0; i < expected.length; i++)
            check(ReleaseNotes.panelColor(i, 1, 2, 3) == expected[i], "Saved color at position " + i);
        System.out.println("About checks passed: " + assertions);
    }

    private static void check(boolean passed, String label) {
        if (!passed) throw new AssertionError(label);
        assertions++;
    }
}
