package io.github.zcat_app.nomadus;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The read-only detail contract for a label returned by NOMAD's JSON name search. */
final class NomadMedicineLabel {
    private static final String COMPONENT = "drug-reference/show";
    private static final Pattern ID = Pattern.compile("[1-9][0-9]{0,15}");
    private static final Pattern APP_TAG = Pattern.compile(
        "(?is)<!--.*?-->|<(script|style|template)\\b[^>]*>.*?</\\1\\s*>|(<div\\b(?:[^'\"<>]++|'[^']*+'|\"[^\"]*+\")*+>)");
    private static final Pattern ATTRIBUTE = Pattern.compile(
        "\\s+([^\\s\"'<>/=]+)(?:\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s>]+)))?");
    private static final Pattern ENTITY = Pattern.compile("&(#(?:[0-9]{1,8}|[xX][0-9a-fA-F]{1,6})|amp|quot|apos|lt|gt);");

    enum Section {
        BOXED_WARNING("boxed_warning", "Boxed Warning"),
        INDICATIONS("indications", "Indications & Usage"),
        DOSAGE("dosage", "Dosage & Administration"),
        WARNINGS("warnings", "Warnings"),
        INTERACTIONS("drug_interactions", "Drug Interactions"),
        CONTRAINDICATIONS("contraindications", "Contraindications"),
        WHEN_USING("when_using", "When Using"),
        STOP_USE("stop_use", "Stop Use");

        final String key, title;

        Section(String key, String title) {
            this.key = key;
            this.title = title;
        }

        boolean warning() {
            return this == BOXED_WARNING || this == WARNINGS;
        }
    }

    private final JSONObject label;

    private NomadMedicineLabel(JSONObject label) {
        this.label = label;
    }

    static boolean validId(String id) {
        return id != null && ID.matcher(id).matches();
    }

    /** Null denotes a missing label. Transport and payload failures are reported separately. */
    static NomadMedicineLabel read(URI server, String id) throws IOException {
        if (server == null || !validId(id)) throw new IOException("Invalid medicine label request");
        try {
            return fromPage(NomadLibrary.medicineLabelText(NomadAddress.endpoint(server, "/drug-reference/" + id)), id);
        } catch (NomadLibrary.HttpStatus failure) {
            if (failure.code == 404 && isMissingLabel(failure.body)) return null;
            throw failure;
        }
    }

    private static boolean isMissingLabel(String body) {
        try {
            return "Drug label not found".equals(new JSONObject(body).opt("error"));
        } catch (JSONException invalid) {
            return false;
        }
    }

    static NomadMedicineLabel fromPage(String html, String id) throws IOException {
        JSONObject label = pageProps(html, COMPONENT).optJSONObject("label");
        if (label == null || !id.equals(String.valueOf(label.opt("id"))) || !validLabel(label)) throw unreadable();
        return new NomadMedicineLabel(label);
    }

    static JSONObject pageProps(String html, String component) throws IOException {
        String data = null;
        Matcher tags = APP_TAG.matcher(html);
        while (tags.find()) {
            String tag = tags.group(2);
            if (tag == null) continue;
            Matcher attributes = ATTRIBUTE.matcher(tag);
            String elementId = null, page = null;
            while (attributes.find()) {
                String value = attributes.group(2);
                if (value == null) value = attributes.group(3);
                if (value == null) value = attributes.group(4);
                String name = attributes.group(1);
                if ("id".equalsIgnoreCase(name)) elementId = value;
                if ("data-page".equalsIgnoreCase(name)) page = value;
            }
            if (!"app".equals(elementId)) continue;
            if (data != null || page == null) throw unreadable();
            data = page;
        }
        if (data == null) throw unreadable();
        try {
            JSONObject envelope = new JSONObject(decodeAttribute(data));
            JSONObject props = envelope.optJSONObject("props");
            if (!component.equals(envelope.opt("component")) || props == null) throw unreadable();
            return props;
        } catch (JSONException invalid) {
            throw new IOException("Invalid medicine label detail", invalid);
        }
    }

    private static boolean validLabel(JSONObject label) {
        boolean hasKnownFields = false;
        for (Section section : Section.values()) {
            if (!label.has(section.key)) continue;
            hasKnownFields = true;
            if (!label.isNull(section.key) && !(label.opt(section.key) instanceof String)) return false;
        }
        return hasKnownFields;
    }

    private static IOException unreadable() {
        return new IOException("Invalid medicine label detail");
    }

    String text(String key) {
        Object value = label.opt(key);
        if (value instanceof String) {
            String text = (String) value;
            if (!text.trim().isEmpty()) return text;
        }
        return "";
    }

    MedicineComparison.Label comparison(String id) throws IOException {
        if (!id.equals(String.valueOf(label.opt("id")))) throw unreadable();
        java.util.Map<String, String> fields = new java.util.HashMap<>();
        fields.put("set_id", NomadComparison.field(label, "set_id"));
        fields.put("brand_name", NomadComparison.field(label, "brand_name"));
        fields.put("product_type", NomadComparison.field(label, "product_type"));
        for (MedicineComparison.Topic topic : MedicineComparison.Topic.values())
            for (String key : topic.fields) fields.put(key, NomadComparison.field(label, key));
        return new MedicineComparison.Label(id, fields);
    }

    String version() {
        Object value = label.opt("version");
        return value instanceof Number ? value.toString() : text("version");
    }

    private static String decodeAttribute(String value) {
        Matcher entities = ENTITY.matcher(value);
        StringBuffer decoded = new StringBuffer();
        while (entities.find()) {
            String name = entities.group(1);
            String replacement;
            switch (name) {
                case "amp": replacement = "&"; break;
                case "quot": replacement = "\""; break;
                case "apos": replacement = "'"; break;
                case "lt": replacement = "<"; break;
                case "gt": replacement = ">"; break;
                default:
                    boolean hex = name.startsWith("#x") || name.startsWith("#X");
                    int codePoint = Integer.parseInt(name.substring(hex ? 2 : 1), hex ? 16 : 10);
                    replacement = Character.isValidCodePoint(codePoint)
                        ? new String(Character.toChars(codePoint)) : entities.group();
            }
            entities.appendReplacement(decoded, Matcher.quoteReplacement(replacement));
        }
        return entities.appendTail(decoded).toString();
    }

    private static final Pattern CAPTION = Pattern.compile("(^|\\s)(Reye[’']s syndrome\\s*:|Allergy alert:|"
        + "Stomach bleeding warning:|Do not use(?=\\s|$)|Ask a doctor before use(?: if)?\\b|"
        + "Ask a doctor or pharmacist before use(?: if)?\\b|Stop use and ask a doctor(?: before use)?(?: if)?\\b|"
        + "If pregnant or breast[ -]?feeding,|Keep out of reach of children\\.?)");
    private static final Pattern BULLET = Pattern.compile("(^|\\s)([■•])(?=\\s)");

    enum Kind { PARAGRAPH, CAPTION, BULLET }

    static final class Block {
        final Kind kind;
        final String text, marker;

        Block(Kind kind, String text, String marker) {
            this.kind = kind;
            this.text = text;
            this.marker = marker;
        }
    }

    /** Keep source wording and punctuation, splitting only recognizable captions and explicit markers. */
    static List<Block> warningBlocks(Section section, String source) {
        if (source.isEmpty()) return Collections.emptyList();
        String text = source.startsWith(section.title + " ") ? source.substring(section.title.length()) : source;
        List<Block> blocks = new ArrayList<>();
        Matcher captions = CAPTION.matcher(text);
        int start = 0;
        if (section == Section.WARNINGS) {
            while (captions.find()) {
                addWarningText(blocks, text.substring(start, captions.start()));
                blocks.add(new Block(Kind.CAPTION, captions.group(2), ""));
                start = captions.end();
            }
        }
        addWarningText(blocks, text.substring(start));
        return blocks;
    }

    private static void addWarningText(List<Block> blocks, String text) {
        Matcher bullets = BULLET.matcher(text);
        int start = 0;
        String marker = "";
        while (bullets.find()) {
            addText(blocks, marker, text.substring(start, bullets.start()));
            marker = bullets.group(2);
            start = bullets.end();
        }
        addText(blocks, marker, text.substring(start));
    }

    private static void addText(List<Block> blocks, String marker, String content) {
        String text = content.trim();
        if (!marker.isEmpty()) blocks.add(new Block(Kind.BULLET, text, marker));
        else if (!text.isEmpty()) blocks.add(new Block(Kind.PARAGRAPH, text, ""));
    }
}
