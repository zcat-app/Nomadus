package io.github.zcat_app.nomadus;

import java.io.IOException;
import java.net.URI;
import java.util.HashMap;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Load both full records and the read-only comparison API from the same connected library. */
final class NomadComparison {
    static MedicineComparison.Label read(URI server, String id, String brand, String generic,
                                         String maker, String setId) throws IOException {
        NomadMedicineLabel detail = NomadMedicineLabel.read(server, id);
        if (detail == null) throw new IOException("Label no longer available");
        MedicineComparison.Label label = detail.comparison(id);
        label.verifySelection(brand, generic, maker, setId);
        return label;
    }

    static void verify(URI server, MedicineComparison.Label first, MedicineComparison.Label second) throws IOException {
        String path = MedicineComparison.interactionPath(first.id, second.id);
        String body = NomadLibrary.text(NomadAddress.endpoint(server, path));
        try {
            JSONArray entries = new JSONObject(body).getJSONArray("entries");
            if (entries.length() != 2) throw new IOException("Incomplete comparison");
            Map<String, Map<String, String>> byId = new HashMap<>();
            for (int i = 0; i < entries.length(); i++) {
                JSONObject entry = entries.getJSONObject(i);
                String id = String.valueOf(entry.get("id"));
                Map<String, String> fields = new HashMap<>();
                if (byId.put(id, fields) != null) throw new IOException("Duplicate comparison entry");
                for (String key : MedicineComparison.INTERACTION_FIELDS) fields.put(key, field(entry, key));
            }
            MedicineComparison.reconcile(first, second, byId);
        } catch (JSONException invalid) {
            throw new IOException("Invalid comparison", invalid);
        }
    }

    static String field(JSONObject row, String key) throws IOException {
        Object value = row.opt(key);
        if (value == JSONObject.NULL) return null;
        if (!(value instanceof String)) throw new IOException("Missing or invalid label field");
        return (String) value;
    }
}
