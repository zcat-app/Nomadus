package io.github.zcat_app.nomadus;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URI;
import java.util.HashSet;
import java.util.Set;
import java.util.function.BooleanSupplier;
import org.json.JSONArray;
import org.json.JSONObject;
import io.github.zcat_app.nomadus.TransferFile.Item;
import io.github.zcat_app.nomadus.TransferPlan.Match;
import io.github.zcat_app.nomadus.SavedList.Kind;
import io.github.zcat_app.nomadus.SavedList.Availability;

/** Only discover services from the active destination. Never follow a link from an imported file. */
final class TransferLookup implements TransferPlan.Lookup {
    private final NomadLibrary library;
    private final BooleanSupplier abandoned;

    TransferLookup(NomadLibrary library, BooleanSupplier abandoned) {
        this.library = library;
        this.abandoned = abandoned;
    }

    @Override public Match find(Item item) throws Exception {
        cancelled();
        Match result = new Match();
        if (item.kind == Kind.MEDICINE) {
            if (library.labelsUnchecked) throw new IOException("Cannot check labels");
            if (!library.labels) return result;
            if (label(item, item.row, result)) return result;
            // Search supplies candidates only. A matching title or a reused numeric row proves nothing.
            String query = item.title.trim();
            if (query.length() > 200) query = query.substring(0, 200);
            Set<String> seen = new HashSet<>();
            seen.add(item.row);
            int offset = 0, limit = 10;
            String previous = null;
            while (true) {
                cancelled();
                JSONArray rows = new JSONObject(NomadLibrary.text(NomadAddress.endpoint(library.server,
                    SearchSession.medicineQuery(query, offset, limit)))).getJSONArray("results");
                cancelled();
                if (rows.length() > 0) result.status = Availability.REVIEW;
                String page = rows.toString();
                if (page.equals(previous)) throw new IOException("Repeated medicine page");
                previous = page;
                for (int i = 0; i < rows.length(); i++) {
                    cancelled();
                    String id = rows.getJSONObject(i).getString("id");
                    if (seen.add(id) && label(item, id, result)) return result;
                }
                if (rows.length() < limit) break;
                // NOMAD offsets are raw result positions, including repeated representative rows.
                offset = Math.addExact(offset, rows.length());
            }
        } else if (item.kind == Kind.PLACE) {
            for (Region region : library.regions) {
                if (item.region.equals(region.id) && MapLocation.inside(region, item.longitude, item.latitude)) {
                    result.verified(item);
                    return result;
                }
            }
            for (String problem : library.problems) if (problem.contains("maps") || problem.startsWith("Maps"))
                throw new IOException("Cannot check map coverage");
        } else {
            if (library.catalogUnavailable) throw new IOException("Cannot check catalog");
            String archive = item.archive();
            boolean video = item.kind == Kind.VIDEO;
            Set<String> seen = new HashSet<>();
            for (Book book : library.books) {
                if (book.path == null || book.video != video || !family(book.path).equals(family(archive))) continue;
                Item candidate = item.edition(book);
                if (!seen.add(candidate.identity()) || !exists(candidate.path)) continue;
                if (candidate.identity().equals(item.identity())) {
                    result.verified(item);
                    result.choices.clear();
                    break;
                }
                result.suggest(candidate, book);
            }
        }
        return result;
    }

    private static String family(String archive) {
        return archive.replaceFirst("_[0-9]{4}-[0-9]{2}$", "");
    }

    private void cancelled() throws IOException {
        if (abandoned.getAsBoolean() || Thread.currentThread().isInterrupted()) throw new IOException("Cancelled");
    }

    private boolean label(Item item, String id, Match result) throws IOException {
        cancelled();
        NomadMedicineLabel detail = NomadMedicineLabel.read(library.server, id);
        cancelled();
        if (detail == null) return false;
        result.status = Availability.REVIEW;
        if (!MedicineBookmarks.canonical(detail.text("set_id")).equals(item.set)) return false;
        Item verified = new Item(Kind.MEDICINE, item.title, item.source);
        verified.set = item.set;
        verified.row = id;
        result.verified(verified);
        return true;
    }

    private boolean exists(String path) throws IOException {
        cancelled();
        HttpURLConnection check = (HttpURLConnection) NomadAddress.endpoint(library.resolveArticleBase(), path).toURL().openConnection();
        check.setInstanceFollowRedirects(false);
        check.setConnectTimeout(4000);
        check.setReadTimeout(6000);
        check.setRequestMethod("HEAD");
        try {
            int code = check.getResponseCode();
            if (code == 404 || code == 410) return false;
            if (code != 200) throw new IOException("Cannot verify archive item");
            return true;
        } finally { check.disconnect(); }
    }
}
