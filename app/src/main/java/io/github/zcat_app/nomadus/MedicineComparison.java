package io.github.zcat_app.nomadus;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Only published label fields. A null value in a complete response is a missing field. */
final class MedicineComparison {
    // NOMAD's relevance ties can reorder across SQL pages. Use its largest permitted
    // window to minimize skipped labels. The reader still publishes three rows per More.
    static final int PICKER_PAGE = 200;
    static final float EXCLUDED_ALPHA = 0.68f;

    // A loading/error page has no topic rows. Its clamped offset cannot replace their position.
    static boolean canRememberOverview(boolean hasPair, boolean topicsVisible, boolean restored) {
        return restored && (!hasPair || topicsVisible);
    }

    enum Topic {
        DETAILS("Medicine details", "generic_name", "manufacturer"),
        USES("Uses", "indications"),
        DOSAGE("Dosage and administration", "dosage"),
        WARNINGS("Warnings", "boxed_warning", "warnings", "when_using", "stop_use"),
        CONTRAINDICATIONS("Contraindications", "contraindications"),
        INTERACTIONS("Drug interactions", "drug_interactions");

        final String title;
        final String[] fields;

        Topic(String title, String... fields) {
            this.title = title;
            this.fields = fields;
        }
    }

    static String fieldHeading(String field) {
        switch (field) {
            case "generic_name": return "Generic name";
            case "manufacturer": return "Manufacturer";
            case "when_using": return "When using";
            case "stop_use": return "Stop use";
            default: return "";
        }
    }

    static final class Label {
        final String id;
        private final Map<String, String> values;

        Label(String id, Map<String, String> fields) throws IOException {
            this.id = id;
            values = new HashMap<>(fields);
            require("brand_name");
            if (value("set_id").isEmpty()) throw new IOException("Missing label identity");
            require("product_type");
            for (Topic topic : Topic.values()) for (String field : topic.fields) require(field);
        }

        private void require(String field) throws IOException {
            if (!values.containsKey(field)) throw new IOException("Incomplete label");
        }

        String value(String field) {
            String text = values.get(field);
            return text == null || text.trim().isEmpty() ? "" : text;
        }

        String name() {
            String brand = value("brand_name");
            return brand.isEmpty() ? value("generic_name") : brand;
        }

        void verifySelection(String brand, String generic, String manufacturer, String setId) throws IOException {
            // Search groups by both raw names, ignoring case. The exact detail supplies set_id.
            if (!value("brand_name").equalsIgnoreCase(brand)
                    || !value("generic_name").equalsIgnoreCase(generic)
                    || (!setId.isEmpty() && !setId.equals(value("set_id")))
                    || (!manufacturer.isEmpty() && !manufacturer.equals(value("manufacturer"))))
                throw new IOException("Selected label changed");
        }
    }

    static final String[] INTERACTION_FIELDS = {"brand_name", "generic_name", "product_type", "drug_interactions"};

    static String interactionPath(String first, String second) throws IOException {
        if (first == null || second == null || !first.matches("[1-9][0-9]{0,15}")
                || !second.matches("[1-9][0-9]{0,15}") || first.equals(second))
            throw new IOException("Two distinct label IDs required");
        return "/api/drug-reference/interactions?ids=" + first + "%2C" + second;
    }

    /** Reconcile by ID, never by row position or by a grouped search name. */
    static void reconcile(Label first, Label second, Map<String, Map<String, String>> entries) throws IOException {
        interactionPath(first.id, second.id);
        if (entries.size() != 2) throw new IOException("Missing comparison entry");
        for (Label label : new Label[]{first, second}) {
            Map<String, String> row = entries.get(label.id);
            if (row == null) throw new IOException("Wrong comparison entry");
            for (String field : INTERACTION_FIELDS) {
                if (!row.containsKey(field) || !java.util.Objects.equals(row.get(field), label.values.get(field)))
                    throw new IOException("Inconsistent comparison field");
            }
        }
    }

    enum Kind { BOXED, HEADING, SUBHEADING, BULLET, PARAGRAPH }

    static final class Block {
        final Kind kind;
        final String source;
        Block(Kind kind, String source) {
            this.kind = kind;
            this.source = source;
        }
    }

    private static final Pattern MARKER = Pattern.compile(
        "(BOXED WARNING)|(WARNING: LACTIC ACIDOSIS|^Warnings:?)"
        + "|(Allergy alert:|Stomach bleeding warning:|Heart attack and stroke warning:|Reye[’']s syndrome:)"
        + "|(?=[•■]\\s|If an allergic reaction occurs)|(?<=\\. )(?=[A-Z])|(?<=\\n)(?=\\S)");

    /** Keep each character in order, even whitespace adjacent to a recognized heading. */
    static List<Block> blocks(String source) {
        List<Block> result = new ArrayList<>();
        Matcher matcher = MARKER.matcher(source);
        int start = 0;
        while (matcher.find()) {
            if (start < matcher.start()) paragraph(result, source.substring(start, matcher.start()));
            if (matcher.end() > matcher.start()) {
                Kind kind = matcher.group(1) != null ? Kind.BOXED
                    : matcher.group(2) != null ? Kind.HEADING : Kind.SUBHEADING;
                result.add(new Block(kind, matcher.group()));
            }
            start = matcher.end();
        }
        if (start < source.length()) paragraph(result, source.substring(start));
        return result;
    }

    private static void paragraph(List<Block> out, String text) {
        String body = text.trim();
        out.add(new Block(body.startsWith("•") || body.startsWith("■") ? Kind.BULLET : Kind.PARAGRAPH, text));
    }

    static int headerLimit(int paneHeight, int minimumBody) {
        // Even a multi-line trade name cannot consume the entire reading viewport.
        return Math.max(1, Math.min(paneHeight * 2 / 3, paneHeight - Math.min(paneHeight / 2, minimumBody)));
    }

    /** Short labels use their natural height. The other label gets the remaining reading space. */
    static int[] heights(int space, int first, int second, int focus, int firstHeader, int secondHeader) {
        int half = space / 2;
        if (focus == 0) return new int[]{space - secondHeader, secondHeader};
        if (focus == 1) return new int[]{firstHeader, space - firstHeader};
        return new int[]{Math.min(first, space - Math.min(half, second)),
            Math.min(second, space - Math.min(space - half, first))};
    }
}
