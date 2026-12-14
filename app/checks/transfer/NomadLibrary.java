package io.github.zcat_app.nomadus;

import java.io.IOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;

/** Host transport only. The real transfer lookup, search URLs and label parser run unchanged. */
final class NomadLibrary {
    final URI server = URI.create("http://labels.example");
    final boolean labels = true, labelsUnchecked = false, catalogUnavailable = false;
    final List<Book> books = new ArrayList<>();
    final List<Region> regions = new ArrayList<>();
    final List<String> problems = new ArrayList<>();
    URI resolveArticleBase() { throw new AssertionError("Unexpected content probe"); }

    static final class HttpStatus extends IOException {
        private static final long serialVersionUID = 1L;
        final String body = "";
        final int code = 503;
    }

    static final List<Integer> offsets = new ArrayList<>(), details = new ArrayList<>();
    static int verifiedRow;
    static boolean fail, cancel;
    static String text(URI uri) throws IOException {
        String query = uri.getQuery();
        if (!query.startsWith("q=Aspirin&limit=10&offset=")) throw new AssertionError(query);
        int offset = Integer.parseInt(query.substring(query.lastIndexOf('=') + 1));
        offsets.add(offset);
        if (offset == 10 && fail) throw new HttpStatus();
        if (offset == 0 && cancel) Thread.currentThread().interrupt();
        int[] rows = offset == 0 ? new int[]{1,2,2,3,4,5,6,7,8,9} : offset == 10 ? new int[]{11,12} : new int[]{};
        List<String> results = new ArrayList<>();
        for (int row : rows) results.add("{\"id\":" + row + ",\"brand_name\":\"Aspirin\"}");
        return "{\"results\":[" + String.join(",", results) + "]}";
    }

    static String medicineLabelText(URI uri) {
        int row = Integer.parseInt(uri.getPath().substring("/drug-reference/".length()));
        details.add(row);
        String set = row == verifiedRow ? "Verified-Set" : "different-" + row;
        return "<div id='app' data-page='{\"component\":\"drug-reference/show\",\"props\":{\"label\":{\"id\":"
            + row + ",\"brand_name\":\"Aspirin\",\"warnings\":\"\",\"set_id\":\"" + set + "\"}}}'></div>";
    }
}
