package io.github.zcat_app.nomadus;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import io.github.zcat_app.nomadus.MedicineComparison.Block;
import io.github.zcat_app.nomadus.MedicineComparison.Kind;
import io.github.zcat_app.nomadus.MedicineComparison.Label;
import io.github.zcat_app.nomadus.MedicineComparison.Topic;

public final class ComparisonChecks {
    private static int assertions;

    public static void main(String[] args) throws Exception {
        sourceIdentity();
        pickerPaging();
        layout();
        formatting();
        for (String file : args) lossless(Files.readString(Paths.get(file)));
        System.out.println("PASS: " + assertions + " comparison assertions, including " + args.length + " supplied fields");
    }

    private static Map<String, String> fields(String brand, String source) {
        Map<String, String> fields = new HashMap<>();
        for (Topic topic : Topic.values()) for (String key : topic.fields) fields.put(key, null);
        fields.put("set_id", "stable-" + brand);
        fields.put("brand_name", brand);
        fields.put("generic_name", "Generic " + brand);
        fields.put("manufacturer", "Manufacturer " + brand);
        fields.put("product_type", "Type");
        fields.put("drug_interactions", source);
        return fields;
    }

    private static void sourceIdentity() throws IOException {
        eq("/api/drug-reference/interactions?ids=42%2C7", MedicineComparison.interactionPath("42", "7"));
        eq("/api/drug-reference/interactions?ids=7%2C42", MedicineComparison.interactionPath("7", "42"));
        reject(() -> MedicineComparison.interactionPath("42", "42"));
        for (String bad : Arrays.asList(null, "0", "7,8", "7&", "-1", "12a", "01", "12345678901234567"))
            reject(() -> MedicineComparison.interactionPath("42", bad));
        Map<String, String> a = fields("Alpha", "  Published text.  ");
        Map<String, String> b = fields("Beta", null);
        Label first = new Label("42", a), second = new Label("7", b);
        eq("  Published text.  ", first.value("drug_interactions"));
        eq("", second.value("drug_interactions"));
        eq(6, Topic.values().length);
        eq(Arrays.asList("boxed_warning", "warnings", "when_using", "stop_use"), Arrays.asList(Topic.WARNINGS.fields));
        first.verifySelection("ALPHA", "generic ALPHA", "Manufacturer Alpha", "stable-Alpha");
        first.verifySelection("Alpha", "Generic Alpha", "", "");
        second.verifySelection("Beta", "Generic Beta", "Manufacturer Beta", "stable-Beta");
        reject(() -> first.verifySelection("Beta", "Generic Alpha", "", ""));
        reject(() -> first.verifySelection("Alpha", "Generic Alpha", "Manufacturer Beta", ""));
        reject(() -> first.verifySelection("Alpha", "Generic Beta", "Manufacturer Alpha", ""));
        reject(() -> first.verifySelection("Alpha", "Generic Alpha", "Manufacturer Alpha", "new-set"));
        Map<String, String> replaced = new HashMap<>(a);
        replaced.put("brand_name", null);
        replaced.put("generic_name", null);
        reject(() -> new Label("42", replaced).verifySelection("Alpha", "Generic Alpha", "Manufacturer Alpha", ""));
        replaced.put("set_id", null);
        reject(() -> new Label("42", replaced));
        replaced.remove("set_id");
        reject(() -> new Label("42", replaced));
        SearchSession.Row localized = SearchSession.medicinePage(Arrays.asList(
            new SearchSession.Label("42", "ALPHA", "A,B"))).rows.get(0).localized();
        eq("Generic name · A, B", localized.detail);
        eq("A,B", localized.medicine.generic);
        Map<String, String> comma = new HashMap<>(a);
        comma.put("generic_name", "a,b");
        new Label("42", comma).verifySelection(localized.medicine.brand, localized.medicine.generic, "", "");
        eq(0.68f, MedicineComparison.EXCLUDED_ALPHA);
        int offset = 291;
        if (MedicineComparison.canRememberOverview(true, false, true)) offset = 0;
        eq(291, offset); // Delayed detail or retry screen.
        if (MedicineComparison.canRememberOverview(true, true, false)) offset = 0;
        eq(291, offset); // Before the restored list's first draw.
        if (MedicineComparison.canRememberOverview(true, true, true)) offset = 194;
        eq(194, offset); // A later user scroll is remembered.
        check(MedicineComparison.canRememberOverview(false, false, true), "single-picker offset");
        Map<String, Map<String, String>> entries = new LinkedHashMap<>();
        entries.put("7", b);
        reject(() -> MedicineComparison.reconcile(first, second, entries));
        entries.put("42", a);
        MedicineComparison.reconcile(first, second, entries);
        eq("Alpha", first.name());
        eq("Beta", second.name());
        entries.put("99", b);
        reject(() -> MedicineComparison.reconcile(first, second, entries));
        entries.remove("7");
        reject(() -> MedicineComparison.reconcile(first, second, entries));
        entries.remove("99");
        entries.put("7", b);
        for (String key : MedicineComparison.INTERACTION_FIELDS) {
            String old = b.remove(key);
            reject(() -> MedicineComparison.reconcile(first, second, entries));
            b.put(key, "Unexpected");
            reject(() -> MedicineComparison.reconcile(first, second, entries));
            b.put(key, old);
        }
        for (Topic topic : Topic.values()) for (String key : topic.fields) {
            String old = a.remove(key);
            reject(() -> new Label("42", a));
            a.put(key, old);
        }
        b.put("brand_name", null);
        eq("Generic Beta", new Label("7", b).name());
        ReaderText.select("cs");
        eq("Porovnat léčiva", ReaderText.tr("Compare medicines"));
        eq("Lékové interakce", ReaderText.tr(Topic.INTERACTIONS.title));
        eq("  Published text.  ", first.value("drug_interactions"));
        ReaderText.select("en");
    }

    private static void pickerPaging() {
        int limit = MedicineComparison.PICKER_PAGE;
        eq(200, limit);
        eq("/api/drug-reference/search?q=metformin+ER&limit=200&offset=0",
            SearchSession.medicineQuery("metformin ER", 0, limit));
        eq("/api/drug-reference/search?q=two&limit=12&offset=12", SearchSession.medicineQuery("two", 12));
        List<SearchSession.Label> rows = new ArrayList<>();
        for (int i = 1; i <= 258; i++) rows.add(new SearchSession.Label(String.valueOf(i), "Name " + i, "Generic"));
        SearchSession.Page first = SearchSession.medicinePage(rows.subList(0, limit), limit);
        eq(200, first.count);
        check(first.more, "full window offers more");
        eq("/api/drug-reference/search?q=two&limit=200&offset=200",
            SearchSession.medicineQuery("two", first.count, limit));
        SearchSession.Page last = SearchSession.medicinePage(rows.subList(first.count, rows.size()), limit);
        eq(58, last.count);
        eq("258", last.rows.get(57).id);
        check(!last.more, "partial window ends");
        check(!SearchSession.medicinePage(rows.subList(0, 12), limit).more, "old page size is a partial window");
        eq(3, SearchSession.BATCH);
    }

    private static void layout() {
        eq("[320, 320]", heights(640, 800, 900, -1));
        eq("[321, 320]", heights(641, 800, 900, -1));
        eq("[520, 120]", heights(640, 800, 120, -1));
        eq("[120, 520]", heights(640, 120, 800, -1));
        eq("[190, 220]", heights(640, 190, 220, -1));
        eq("[580, 60]", heights(640, 800, 900, 0));
        eq("[58, 582]", heights(640, 800, 900, 1));
        for (int height : new int[]{64, 96, 128, 169, 256, 360, 560}) {
            int header = MedicineComparison.headerLimit(height, 64);
            check(header > 0 && height - header >= Math.min(64, height / 2), "reading area " + height);
            check(header * 3 <= height * 2, "pinned header constraint " + height);
        }
    }

    private static String heights(int area, int first, int second, int focus) {
        return Arrays.toString(MedicineComparison.heights(area, first, second, focus, 58, 60));
    }

    private static void formatting() {
        eq(Arrays.asList(Kind.BOXED, Kind.HEADING, Kind.PARAGRAPH),
            lossless("BOXED WARNING WARNING: LACTIC ACIDOSIS Source."));
        eq(Arrays.asList(Kind.HEADING, Kind.SUBHEADING, Kind.PARAGRAPH, Kind.BULLET, Kind.BULLET),
            lossless("Warnings: Allergy alert: Original • First ■ Second"));
        eq(Arrays.asList(Kind.PARAGRAPH, Kind.PARAGRAPH), lossless("Original text. Another sentence."));
        eq(Arrays.asList(Kind.PARAGRAPH), lossless("No recognized markers"));
        eq(Arrays.asList(Kind.PARAGRAPH), lossless("a. lowercase; 1.5, 3.2, A.B."));
        eq(Arrays.asList(Kind.BULLET, Kind.BULLET), lossless("• First\n• Second"));
        eq(Arrays.asList(Kind.PARAGRAPH, Kind.PARAGRAPH), lossless("Unmodified  \ntext\u00ad with  spaces "));
        eq(0, lossless("").size());
        eq(0, lossless("  \n ").size());
        eq("", MedicineComparison.fieldHeading("warnings"));
        eq("Manufacturer", MedicineComparison.fieldHeading("manufacturer"));
    }

    private static List<Kind> lossless(String source) {
        StringBuilder text = new StringBuilder();
        List<Kind> kinds = new ArrayList<>();
        for (Block block : MedicineComparison.blocks(source)) {
            text.append(block.source);
            if (!block.source.trim().isEmpty()) kinds.add(block.kind);
        }
        check(source.contentEquals(text), "source text retained in order");
        return kinds;
    }

    private interface Read { void run() throws IOException; }

    private static void reject(Read action) {
        try {
            action.run();
            throw new AssertionError("invalid input accepted");
        } catch (IOException expected) {
            assertions++;
        }
    }

    private static void eq(Object expected, Object actual) {
        check(expected.equals(actual), "expected " + expected + ", got " + actual);
    }

    private static void check(boolean passed, String message) {
        if (!passed) throw new AssertionError(message);
        assertions++;
    }
}
