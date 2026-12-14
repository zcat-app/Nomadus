package io.github.zcat_app.nomadus;

import static io.github.zcat_app.nomadus.ReaderText.tr;

import java.io.Serializable;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** One installed map region, read from its PMTiles header. No Android classes. */
final class Region implements Serializable {
    private static final long serialVersionUID = 1L;
    private static final Pattern CODE = Pattern.compile("^([a-z]{2})(?:_|$)", Pattern.CASE_INSENSITIVE);

    final String id, name, url;
    /** west, south, east, north */
    final double[] bounds;
    final int maxZoom;
    /** Whether the tiles cover the whole world. */
    final boolean global;

    Region(String id, String url, double[] bounds, int maxZoom, boolean global) {
        this.id = id;
        this.name = name(id, global);
        this.url = url;
        this.bounds = bounds;
        this.maxZoom = maxZoom;
        this.global = global;
    }

    String displayName() { return name(id, global); }

    static String savedLabel(Iterable<Region> available, String id, String fallback) {
        for (Region region : available) if (region.id.equals(id)) return region.displayName();
        return fallback;
    }

    /** The name the reader sees: "World overview" for world coverage, else the country, else the source id. */
    static String name(String id, boolean global) {
        if (global) return tr("World overview");
        Matcher code = CODE.matcher(id);
        if (code.find()) {
            String country = Locale.forLanguageTag("und-" + code.group(1).toUpperCase(Locale.ROOT))
                .getDisplayCountry(ReaderText.locale());
            if (!country.isEmpty()) return country;
        }
        return id.replace('_', ' ').replace('-', ' ');
    }
}
