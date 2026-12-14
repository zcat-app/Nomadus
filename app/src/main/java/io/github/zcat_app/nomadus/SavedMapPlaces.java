package io.github.zcat_app.nomadus;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.IOException;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** The on-device address book. Each connected library has its own entries. */
final class SavedMapPlaces {
    static final class Place {
        final String id, name, regionId, regionName;
        final MapPosition position;
        final double accuracy;
        final long savedAt;

        Place(String id, String name, String regionId, String regionName, MapPosition position, double accuracy) {
            this(id, name, regionId, regionName, position, accuracy, System.currentTimeMillis());
        }

        private Place(String id, String name, String regionId, String regionName, MapPosition position,
                      double accuracy, long savedAt) {
            this.savedAt = savedAt;
            this.id = id;
            this.name = name;
            this.regionId = regionId;
            this.regionName = regionName;
            this.position = position;
            this.accuracy = accuracy;
        }

        String regionLabel(List<Region> available) {
            return Region.savedLabel(available, regionId, regionName);
        }

        JSONObject json() throws JSONException {
            JSONObject value = new JSONObject().put("id", id).put("name", name).put("region", regionId)
                .put("savedAt", savedAt).put("regionName", regionName).put("position", position.json());
            if (MapLocation.validAccuracy(accuracy)) value.put("accuracy", accuracy);
            return value;
        }
    }

    private final SharedPreferences preferences;
    private final String library;
    private final BookmarkFiles files;

    SavedMapPlaces(Context context, URI server) {
        preferences = context.getSharedPreferences("saved-map-places", Context.MODE_PRIVATE);
        library = server.toString();
        files = new BookmarkFiles(context.getNoBackupFilesDir(), library);
    }

    boolean hasEntries() {
        try { return !read().isEmpty(); } catch (JSONException failure) { return true; }
    }

    static String normalizeName(String value) {
        int start = 0, end = value.length();
        while (start < end) {
            int character = value.codePointAt(start);
            if (!nameSpacing(character)) break;
            start += Character.charCount(character);
        }
        while (end > start) {
            int character = value.codePointBefore(end);
            if (!nameSpacing(character)) break;
            end -= Character.charCount(character);
        }
        return value.substring(start, end);
    }

    private static boolean nameSpacing(int character) {
        return Character.isWhitespace(character) || Character.isSpaceChar(character) || character == 0xfeff;
    }

    List<Place> read() throws JSONException {
        JSONArray values;
        synchronized (SavedMapPlaces.class) {
            try {
                File active = files.current();
                values = new JSONArray(active == null ? preferences.getString(library, "[]") : BookmarkFiles.read(new File(active, "places")));
            } catch (IOException failure) { throw new JSONException("Unreadable saved places"); }
        }
        List<Place> places = new ArrayList<>(values.length());
        for (int i = 0; i < values.length(); i++) {
            JSONObject value = values.getJSONObject(i);
            places.add(decode(value));
        }
        return places;
    }

    static Place decode(JSONObject value) throws JSONException {
        MapPosition position = MapPosition.read(value.getJSONObject("position").toString());
        if (position == null) throw new JSONException("Invalid saved map position");
        return new Place(value.getString("id"), value.getString("name"), value.getString("region"),
            value.getString("regionName"), position, value.optDouble("accuracy"), value.optLong("savedAt", 0));
    }

    void change(Place entry, int index, boolean restore) throws IOException, JSONException {
        synchronized (SavedMapPlaces.class) {
            List<Place> places = read();
            boolean present = places.removeIf(place -> place.id.equals(entry.id));
            if (present == restore) return;
            if (restore) places.add(Math.min(index, places.size()), entry);
            write(places);
        }
    }

    private void write(List<Place> places) throws IOException, JSONException {
        String encoded = encode(places);
        File active = files.current();
        if (active != null) {
            BookmarkFiles.replace(new File(active, "places"), encoded.getBytes(StandardCharsets.UTF_8));
            return;
        }
        SharedPreferences.Editor editor = preferences.edit();
        if (places.isEmpty()) editor.remove(library);
        else editor.putString(library, encoded);
        if (!editor.commit()) throw new IOException("Could not update saved places on this device");
    }

    static String encode(List<Place> places) throws JSONException {
        JSONArray encoded = new JSONArray();
        for (Place place : places) encoded.put(place.json());
        return encoded.toString();
    }

    Place find(String id) throws JSONException {
        if (id == null) return null;
        for (Place place : read()) if (id.equals(place.id)) return place;
        return null;
    }

    Place save(Region region, String name, MapPosition position, double accuracy) throws IOException, JSONException {
        synchronized (SavedMapPlaces.class) {
            List<Place> places = read();
            int index = places.size();
            String id = UUID.randomUUID().toString();
            for (int i = 0; i < places.size(); i++) {
                Place existing = places.get(i);
                if (existing.regionId.equals(region.id) && existing.name.equals(name)
                        && existing.position.longitude == position.longitude
                        && existing.position.latitude == position.latitude) {
                    index = i;
                    id = existing.id;
                    places.remove(i);
                    break;
                }
            }
            Place saved = new Place(id, name, region.id, region.displayName(), position, accuracy);
            places.add(index, saved);
            write(places);
            return saved;
        }
    }
}
