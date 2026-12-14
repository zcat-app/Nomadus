package io.github.zcat_app.nomadus;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;

final class NomadAddress {
    private NomadAddress() {}

    static URI parse(String input) throws URISyntaxException {
        String text = input.trim();
        boolean explicit = text.contains("://");
        URI uri = new URI(explicit ? text : "http://" + text);
        if (!isHttp(uri) || uri.getRawQuery() != null || uri.getRawFragment() != null || uri.getPort() == 0) {
            throw new URISyntaxException(text, "Invalid NOMAD address");
        }
        String path = uri.getRawPath().replaceFirst("/+$", "");
        String host = uri.getHost().toLowerCase(Locale.ROOT);
        int port = explicit || uri.getPort() != -1 ? uri.getPort() : 8080;
        if (port == 80 && uri.getScheme().equalsIgnoreCase("http")
            || port == 443 && uri.getScheme().equalsIgnoreCase("https")) port = -1;
        return new URI(uri.getScheme().toLowerCase(Locale.ROOT) + "://" + host
            + (port == -1 ? "" : ":" + port) + path);
    }

    static boolean isHttp(URI uri) {
        return ("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))
            && uri.getHost() != null && uri.getRawUserInfo() == null && uri.getPort() <= 65535;
    }

    static URI endpoint(URI base, String suffix) {
        return URI.create(base.toString() + suffix);
    }

    static URI service(URI server, String value) {
        String address = value.trim();
        if (address.isEmpty()) return null;
        if (address.matches("(?i)https?:[0-9]+")) {
            String[] parts = address.split(":");
            address = parts[0] + "://" + server.getHost() + ":" + parts[1];
        } else if (address.matches("[0-9]+")) {
            address = "http://" + server.getHost() + ":" + address;
        } else if (!address.contains("://") && !address.startsWith("/")) {
            address = "http://" + address;
        }
        try {
            URI resolved = server.resolve(address);
            return isHttp(resolved) ? parse(resolved.toString()) : null;
        } catch (IllegalArgumentException | URISyntaxException invalid) {
            return null;
        }
    }

    static boolean sameOrigin(URI a, URI b) {
        return isHttp(a) && isHttp(b) && a.getScheme().equalsIgnoreCase(b.getScheme())
            && a.getHost().equalsIgnoreCase(b.getHost()) && port(a) == port(b);
    }

    private static int port(URI uri) {
        if (uri.getPort() >= 0) return uri.getPort();
        return "https".equalsIgnoreCase(uri.getScheme()) ? 443 : 80;
    }
}
