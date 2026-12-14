package io.github.zcat_app.nomadus;

/** The two public sites require internet access even when the local library is reachable. */
final class AboutLinks {
    static final String PROJECT = "https://github.com/zcat-app/Nomadus";
    static final String CONTACT = "https://bsky.app/profile/zcat-app.bsky.social";

    private AboutLinks() {}

    static boolean available(boolean internet, boolean validated) {
        return internet && validated;
    }
}
