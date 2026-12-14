package io.github.zcat_app.nomadus;

import static io.github.zcat_app.nomadus.ReaderText.tr;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Resolves the text against rendered labels and the connected library's address book. */
final class MapSearch {
    private static final String NUMBER = "([+-]?\\d+(?:\\.\\d+)?)";
    private static final Pattern COORDINATES = Pattern.compile(NUMBER + "\\s*,\\s*" + NUMBER);
    private static final Pattern ACCENTS = Pattern.compile("\\p{M}+");
    private static final double MAX_MERCATOR_LATITUDE = 85.051129;
    static final int RESULT_LIMIT = 50;

    static final class Result {
        final String name, description, term, pinTitle;
        final MapPosition position;
        final SavedMapPlaces.Place saved;

        Result(String name, String description, String term, String pinTitle, MapPosition position, SavedMapPlaces.Place saved) {
            this.name = name;
            this.description = description;
            this.term = normalized(term);
            this.pinTitle = pinTitle;
            this.position = position;
            this.saved = saved;
        }
    }

    static final class Matches {
        final List<Result> results;
        final String notice;
        final boolean warning;

        Matches(List<Result> results, String notice, boolean warning) {
            this.results = results;
            this.notice = notice;
            this.warning = warning;
        }
    }

    static List<Result> readLabels(JSONArray array, Region region) throws JSONException {
        List<Result> found = new ArrayList<>();
        for (int i = 0; i < array.length(); i++) {
            JSONObject row = array.getJSONObject(i);
            String local = row.getString("local");
            String name = row.getString("name");
            double latitude = row.getDouble("lat"), longitude = row.getDouble("lon");
            if (name.isEmpty() || !covered(region, latitude, longitude)) continue;
            String detail = name.equals(local) ? tr("On this map") : ReaderText.format("%1$s · On this map", local);
            found.add(new Result(name, detail, name + " " + local, name,
                new MapPosition(longitude, latitude, 0), null));
        }
        return found;
    }

    static Matches match(String query, Region region, List<Result> labels,
                         List<SavedMapPlaces.Place> saved, List<Region> regions, boolean partial) {
        String term = normalized(query);
        List<Result> results = new ArrayList<>();
        if (term.isEmpty()) return new Matches(results, tr("Search places in view, saved places, or latitude, longitude."), false);
        Matcher coordinate = COORDINATES.matcher(term);
        boolean coordinates = coordinate.matches();
        String coordinateWarning = "";
        if (coordinates) {
            double latitude = Double.parseDouble(coordinate.group(1)), longitude = Double.parseDouble(coordinate.group(2));
            if (Math.abs(latitude) > 90 || Math.abs(longitude) > 180) {
                coordinateWarning = tr("Check the values and enter latitude, longitude.");
            } else if (covered(region, latitude, longitude)) {
                MapPosition point = new MapPosition(longitude, latitude, 0);
                results.add(new Result(tr("Go to coordinates"), point.coordinates(), "", tr("Selected coordinates"), point, null));
            } else coordinateWarning = tr("Those coordinates are outside this map’s coverage.");
        }
        if (saved != null) {
            for (SavedMapPlaces.Place item : saved) {
                if (normalized(item.name).contains(term)) {
                    results.add(new Result(item.name, ReaderText.format("Saved place · %1$s", item.regionLabel(regions)),
                        item.name, item.name, item.position, item));
                }
            }
        }
        if (!coordinates && labels != null) {
            for (Result label : labels) if (label.term.contains(term)) results.add(label);
        }
        if (!coordinateWarning.isEmpty()) return new Matches(results, coordinateWarning, true);
        if (results.size() > RESULT_LIMIT) {
            return new Matches(results.subList(0, RESULT_LIMIT), tr("Showing the first 50 matches. Type to narrow the results."), false);
        }
        if (saved == null) return new Matches(results, tr("Saved places could not be read on this device."), true);
        if (partial) return new Matches(results, tr("Some map data could not be loaded."), true);
        if (!coordinates && labels == null) return new Matches(results, tr("Finding places in this view…"), false);
        return new Matches(results, results.isEmpty()
            ? tr("No matching places in this view. Pan and search again, or try a saved name or coordinates.") : "", false);
    }

    private static boolean covered(Region region, double latitude, double longitude) {
        double[] bounds = region.bounds;
        return Math.abs(latitude) <= MAX_MERCATOR_LATITUDE && longitude >= bounds[0] && longitude <= bounds[2]
            && latitude >= bounds[1] && latitude <= bounds[3];
    }

    private static String normalized(String text) {
        return ACCENTS.matcher(Normalizer.normalize(text, Normalizer.Form.NFD)).replaceAll("")
            .toLowerCase(Locale.ROOT).trim();
    }
}
