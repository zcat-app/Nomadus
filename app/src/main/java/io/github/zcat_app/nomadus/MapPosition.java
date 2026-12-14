package io.github.zcat_app.nomadus;

import java.math.BigDecimal;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** The map renderer's unrounded geographic center and zoom. */
final class MapPosition {
    final double longitude, latitude, zoom;

    MapPosition(double longitude, double latitude, double zoom) {
        this.longitude = longitude;
        this.latitude = latitude;
        this.zoom = zoom;
    }

    static MapPosition read(String json) {
        if (json == null || json.length() > 200) return null;
        try {
            JSONObject value = new JSONObject(json);
            JSONArray center = value.getJSONArray("center");
            if (center.length() != 2) return null;
            double longitude = center.getDouble(0), latitude = center.getDouble(1), zoom = value.getDouble("zoom");
            if (Math.abs(longitude) <= 180 && Math.abs(latitude) <= 90 && zoom >= -1 && zoom <= 31)
                return new MapPosition(longitude, latitude, zoom);
        } catch (JSONException invalid) {
            return null;
        }
        return null;
    }

    JSONObject json() throws JSONException {
        return new JSONObject().put("center", new JSONArray().put(longitude).put(latitude)).put("zoom", zoom);
    }

    String state() {
        try {
            return json().toString();
        } catch (JSONException invalid) {
            throw new IllegalStateException("Invalid map position", invalid);
        }
    }

    MapPosition atZoom(double level) {
        return new MapPosition(longitude, latitude, level);
    }

    String coordinatesForSearch() {
        return BigDecimal.valueOf(latitude).toPlainString() + ", " + BigDecimal.valueOf(longitude).toPlainString();
    }

    String coordinates() {
        return String.format(Locale.US, "%.5f, %.5f", latitude, longitude);
    }
}
