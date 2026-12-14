package io.github.zcat_app.nomadus;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/** Read-only catalogue and selected-situation results from the connected NOMAD library. */
final class NomadSituations {
    private static final Pattern SLUG = Pattern.compile("[a-z0-9]+(?:-[a-z0-9]+)*");

    static final class Situation {
        final String slug, title, category;

        Situation(String slug, String title, String category) {
            this.slug = slug;
            this.title = title;
            this.category = category;
        }
    }

    private NomadSituations() {}

    static List<Situation> catalogue(URI server) throws IOException {
        String page = NomadLibrary.medicineLabelText(NomadAddress.endpoint(server, "/drug-reference"));
        JSONObject props = NomadMedicineLabel.pageProps(page, "drug-reference/index");
        JSONArray conditions = props.optJSONArray("conditions");
        if (conditions == null || !(props.opt("rowCount") instanceof Number) || !props.has("ingestStatus")
            || (conditions.length() == 0 && props.isNull("ingestStatus") && props.optLong("rowCount") == 0)) {
            throw unreadable();
        }
        Map<String, Situation> result = new LinkedHashMap<>();
        for (int i = 0; i < conditions.length(); i++) {
            JSONObject row = conditions.optJSONObject(i);
            String slug = field(row, "slug"), title = field(row, "label"), category = field(row, "category");
            if (!SLUG.matcher(slug).matches() || title.isEmpty() || category.isEmpty()
                || result.put(slug, new Situation(slug, title, category)) != null) throw unreadable();
        }
        return new ArrayList<>(result.values());
    }

    /** Null identifies a removed situation. A successful empty match list is an empty list. */
    static List<SearchSession.Row> matches(URI server, String slug) throws IOException {
        if (!SLUG.matcher(slug).matches()) throw unreadable();
        try {
            URI request = NomadAddress.endpoint(server, "/api/conditions/drugs?slug=" + slug);
            JSONObject envelope = new JSONObject(NomadLibrary.medicineLabelText(request));
            JSONArray drugs = envelope.optJSONArray("drugs");
            if (!slug.equals(field(envelope.optJSONObject("condition"), "slug")) || drugs == null) throw unreadable();
            List<SearchSession.Label> rows = new ArrayList<>();
            Map<String, String> manufacturers = new LinkedHashMap<>();
            for (int i = 0; i < drugs.length(); i++) {
                JSONObject drug = drugs.optJSONObject(i);
                String id = drug == null ? "" : String.valueOf(drug.opt("id"));
                if (!NomadMedicineLabel.validId(id) || manufacturers.containsKey(id)) throw unreadable();
                rows.add(new SearchSession.Label(id, field(drug, "brand_name"), field(drug, "generic_name")));
                // NOMAD aggregates ID and manufacturer independently. A single-record group has no ambiguity.
                String manufacturer = drug.optInt("labelCount") == 1 ? field(drug, "manufacturer") : "";
                manufacturers.put(id, manufacturer);
            }
            List<SearchSession.Row> matches = new ArrayList<>();
            for (SearchSession.Row row : SearchSession.medicinePage(rows).rows) {
                matches.add(new SearchSession.Row(row.id, row.title, row.detail, manufacturers.get(row.id), row.icon));
            }
            return matches;
        } catch (NomadLibrary.HttpStatus problem) {
            if (problem.code == 404 && isRemoved(problem.body)) return null;
            throw problem;
        } catch (JSONException invalid) {
            throw new IOException("Invalid medicine situations response", invalid);
        }
    }

    private static String field(JSONObject row, String name) {
        Object value = row == null ? null : row.opt(name);
        return value instanceof String ? ((String) value).trim() : "";
    }

    private static boolean isRemoved(String body) {
        try {
            return "Condition not found".equals(new JSONObject(body).opt("error"));
        } catch (JSONException invalid) {
            return false;
        }
    }

    private static IOException unreadable() {
        return new IOException("Invalid medicine situations response");
    }
}
