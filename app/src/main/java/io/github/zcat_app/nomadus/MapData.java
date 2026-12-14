package io.github.zcat_app.nomadus;

import java.io.ByteArrayOutputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Bounds the map reads and maps the selected server's style onto the viewer's local origin. */
final class MapData {
    private static final int LIMIT = 4 * 1024 * 1024;
    private static final Pattern RANGE = Pattern.compile("bytes=([0-9]+)-([0-9]+)");
    private static final Pattern RETURNED = Pattern.compile("bytes ([0-9]+)-([0-9]+)/([0-9]+)");
    private static final Pattern TILE = Pattern.compile("/maps/archive[.]pmtiles/([0-9]+)-([0-9]+)");
    private static final Pattern GLYPH = Pattern.compile("/maps/fonts/[^/]+/[0-9]+-[0-9]+[.]pbf");
    private static final Pattern SPRITE = Pattern.compile("/maps/sprite(@[1-4]x)?[.](json|png)");

    private final URI server;
    private final Region region;
    private final String origin;
    private volatile Style style;

    MapData(URI server, Region region, String origin) {
        this.server = server;
        this.region = region;
        this.origin = origin;
    }

    private static final class Style {
        final URI archive, sprite;
        final String glyphs;
        final byte[] json;

        Style(URI archive, URI sprite, String glyphs, byte[] json) {
            this.archive = archive;
            this.sprite = sprite;
            this.glyphs = glyphs;
            this.json = json;
        }
    }

    static final class Resource {
        final byte[] bytes;
        final String mime, contentRange, etag;

        Resource(byte[] bytes, String mime, String contentRange, String etag) {
            this.bytes = bytes;
            this.mime = mime;
            this.contentRange = contentRange;
            this.etag = etag;
        }
    }

    Resource resource(URI request) throws IOException, JSONException {
        String path = request.getPath();
        if ("/maps/style.json".equals(path)) {
            Style data = loadStyle();
            return new Resource(data.json, "application/json", null, null);
        }
        Style data = style;
        if (data == null) throw new FileNotFoundException("Map style has not loaded");
        Matcher tile = TILE.matcher(path);
        if (tile.matches()) {
            String range = "bytes=" + tile.group(1) + "-" + tile.group(2);
            return read(data.archive, range, "application/octet-stream", true);
        }
        if (data.sprite != null && SPRITE.matcher(path).matches()) {
            String suffix = path.substring("/maps/sprite".length());
            return read(URI.create(data.sprite + suffix), null,
                suffix.endsWith(".json") ? "application/json" : "image/png", false);
        }
        if (data.glyphs != null && GLYPH.matcher(path).matches()) {
            // Keep the advertised font directory. Only replace its font stack and range tokens.
            String[] parts = request.getRawPath().substring("/maps/fonts/".length()).split("/", 2);
            String font = parts[0];
            if (font.equals(".") || font.equals("..") || request.getPath().contains("\\"))
                throw new FileNotFoundException("Invalid font path");
            URI address = checked(data.glyphs.replace("{fontstack}", font)
                .replace("{range}.pbf", parts[1]));
            return read(address, null, "application/octet-stream", false);
        }
        throw new FileNotFoundException("Unknown map resource");
    }

    private Style loadStyle() throws IOException, JSONException {
        URI endpoint = NomadAddress.endpoint(server, "/api/maps/styles");
        JSONObject published = new JSONObject(new String(
            read(endpoint, null, "application/json", false).bytes, StandardCharsets.UTF_8));
        if (published.optInt("version") != 8) throw new IOException("Unknown map style");
        JSONObject selected = published.getJSONObject("sources").optJSONObject(region.id);
        String url = selected == null ? "" : selected.optString("url");
        String scheme = "pmtiles://";
        if (!url.startsWith(scheme) || !"vector".equals(selected.optString("type")))
            throw new FileNotFoundException("Map no longer advertised");
        URI archive = checked(url.substring(scheme.length()));
        if (!archive.equals(URI.create(region.url)) || !archive.getPath().matches(".*/pmtiles/[^/]+[.]pmtiles"))
            throw new FileNotFoundException("Map archive changed");

        JSONArray layers = published.getJSONArray("layers");
        JSONArray localLayers = new JSONArray();
        for (int i = 0; i < layers.length(); i++) {
            JSONObject layer = layers.getJSONObject(i);
            if (!layer.has("source") || region.id.equals(layer.optString("source"))) localLayers.put(layer);
        }
        JSONObject local = new JSONObject()
            .put("version", 8)
            .put("sources", new JSONObject().put(region.id, new JSONObject()
                .put("type", "vector").put("url", scheme + origin + "/maps/archive.pmtiles")))
            .put("layers", localLayers);
        URI sprite = null;
        String glyphs = null;
        String spriteValue = published.optString("sprite");
        if (!spriteValue.isEmpty()) {
            sprite = checked(spriteValue);
            if (!sprite.getPath().matches(".*/basemaps-assets/sprites/[^/]+/[A-Za-z0-9_-]+"))
                throw new IOException("Unexpected map sprite");
            local.put("sprite", origin + "/maps/sprite");
        }
        String glyphValue = published.optString("glyphs");
        if (!glyphValue.isEmpty()) {
            String tokens = glyphValue.replace("{fontstack}", "__FONTSTACK__").replace("{range}", "__RANGE__");
            URI glyphTemplate = checked(tokens);
            if (!glyphTemplate.getPath().matches(".*/basemaps-assets/fonts/__FONTSTACK__/__RANGE__[.]pbf"))
                throw new IOException("Unexpected map glyphs");
            glyphs = glyphTemplate.toASCIIString().replace("__FONTSTACK__", "{fontstack}").replace("__RANGE__", "{range}");
            local.put("glyphs", origin + "/maps/fonts/{fontstack}/{range}.pbf");
        }
        Style loaded = new Style(archive, sprite, glyphs, local.toString().getBytes(StandardCharsets.UTF_8));
        style = loaded;
        return loaded;
    }

    private URI checked(String address) throws IOException {
        try {
            URI uri = server.resolve(new URI(address));
            String path = uri.getPath();
            if (!NomadAddress.sameOrigin(server, uri) || uri.getRawQuery() != null
                    || uri.getRawFragment() != null || !uri.normalize().equals(uri)
                    || path.contains("..") || path.contains("\\"))
                throw new IOException("Invalid map resource");
            return uri;
        } catch (IllegalArgumentException | URISyntaxException invalid) {
            throw new IOException("Invalid map address", invalid);
        }
    }

    private static Resource read(URI uri, String range, String mime, boolean archive) throws IOException {
        long first = 0, last = 0;
        if (archive) {
            Matcher match = RANGE.matcher(range == null ? "" : range);
            if (!match.matches()) throw new IOException("Tile range required");
            first = Long.parseLong(match.group(1));
            last = Long.parseLong(match.group(2));
            if (last < first || last - first >= LIMIT) throw new IOException("Invalid tile range");
        }
        HttpURLConnection connection = (HttpURLConnection) uri.toURL().openConnection();
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(5000);
        connection.setReadTimeout(18000);
        if (archive) {
            connection.setRequestProperty("Range", range);
            connection.setRequestProperty("Accept-Encoding", "identity");
        }
        try {
            int status = connection.getResponseCode();
            if (status == 404 || status == 410) throw new FileNotFoundException("Map resource unavailable");
            if (status != (archive ? 206 : 200)) throw new IOException("Map resource unavailable");
            String returned = connection.getHeaderField("Content-Range");
            long expected = LIMIT;
            if (archive) {
                Matcher match = RETURNED.matcher(returned == null ? "" : returned);
                if (!match.matches()) throw new IOException("Missing tile range");
                long end = Long.parseLong(match.group(2)), total = Long.parseLong(match.group(3));
                if (Long.parseLong(match.group(1)) != first || end < first || total <= end
                        || end != Math.min(last, total - 1)) throw new IOException("Wrong tile range");
                expected = end - first + 1;
            }
            try (InputStream input = connection.getInputStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] chunk = new byte[8192];
                int size;
                while ((size = input.read(chunk)) != -1) {
                    if (out.size() + size > expected) throw new IOException("Map resource too large");
                    out.write(chunk, 0, size);
                }
                if (archive && out.size() != expected) throw new IOException("Incomplete tile range");
                return new Resource(out.toByteArray(), mime, archive ? returned : null,
                    connection.getHeaderField("ETag"));
            }
        } finally {
            connection.disconnect();
        }
    }
}
