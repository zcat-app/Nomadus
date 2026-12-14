package io.github.zcat_app.nomadus;

import java.io.IOException;
import java.io.Serializable;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Only the three reader questions in NOMAD's docs/show Markdoc document. */
final class FaqPage {
    static final int LIMIT = 512 * 1024;
    static final String PATH = "/docs/faq";
    static final String TITLE = "Frequently Asked Questions";
    private static final String[] QUESTIONS = {
        "What is NOMAD?", "Do I need internet to use NOMAD?", "How current is the content?"
    };

    static final class Question implements Serializable {
        private static final long serialVersionUID = 1L;
        final String title, paragraph;
        final ArrayList<String> bullets = new ArrayList<>();

        Question(String title, String paragraph) {
            this.title = title;
            this.paragraph = paragraph;
        }
    }

    // Consume the server's actual root node. Do not collect snippets in scripts or links.
    private static final Pattern ROOT = Pattern.compile(
        "(?is)</head>\\s*<body\\b[^<>]*+>\\s*<div\\s+id=\"app\"\\s+data-page=\"([^\"]++)\"\\s*>"
            + "\\s*</div>\\s*</body>\\s*</html>\\s*\\z");

    static Question[] parse(byte[] response) throws IOException {
        if (response.length > LIMIT) throw invalid();
        String html = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(response)).toString();
        Matcher app = ROOT.matcher(html);
        if (!app.find()) throw invalid();
        // One HTML attribute decoding pass. Decode ampersands last so nested text stays literal.
        String data = app.group(1).replace("&quot;", "\"").replace("&apos;", "'").replace("&#39;", "'")
            .replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&");
        Map<?, ?> page = object(new Json(data).read());
        if (!"docs/show".equals(page.get("component")) || !PATH.equals(page.get("url"))) throw invalid();
        Map<?, ?> root = object(object(page.get("props")).get("content"));
        List<?> blocks = children(root, "article");
        if (blocks.isEmpty() || !TITLE.equals(heading(blocks.get(0), 1))) throw invalid();
        Question[] selected = new Question[QUESTIONS.length];
        for (int i = 1; i < blocks.size(); i++) {
            Map<?, ?> block = object(blocks.get(i));
            if (!"Heading".equals(block.get("name"))) continue;
            String title = heading(block, 3);
            for (int index = 0; index < QUESTIONS.length; index++) {
                if (!QUESTIONS[index].equals(title)) continue;
                if (selected[index] != null || ++i >= blocks.size()) throw invalid();
                Question entry = new Question(title, text(blocks.get(i), "Paragraph"));
                if (index == 1) {
                    if (++i >= blocks.size()) throw invalid();
                    Map<?, ?> list = object(blocks.get(i));
                    if (!Boolean.FALSE.equals(object(list.get("attributes")).get("ordered"))) throw invalid();
                    for (Object item : children(list, "List")) entry.bullets.add(text(item, "li"));
                    if (entry.bullets.size() != 3) throw invalid();
                }
                // Refuse to truncate a changed answer or include a neighbouring admin section.
                if (i + 1 < blocks.size() && !"Heading".equals(object(blocks.get(i + 1)).get("name"))) throw invalid();
                selected[index] = entry;
                break;
            }
        }
        for (Question entry : selected) if (entry == null) throw invalid();
        return selected;
    }

    private static Map<?, ?> object(Object value) throws IOException {
        if (!(value instanceof Map)) throw invalid();
        return (Map<?, ?>) value;
    }

    private static List<?> children(Map<?, ?> node, String tag) throws IOException {
        Object children = node.get("children");
        if (!"Tag".equals(node.get("$$mdtype")) || !tag.equals(node.get("name"))
                || !(children instanceof List)) throw invalid();
        return (List<?>) children;
    }

    private static String heading(Object value, int level) throws IOException {
        Map<?, ?> node = object(value);
        if (!Integer.valueOf(level).equals(object(node.get("attributes")).get("level"))) return "";
        return text(node, "Heading");
    }

    private static String text(Object value, String tag) throws IOException {
        List<?> children = children(object(value), tag);
        if (children.size() != 1 || !(children.get(0) instanceof String)) throw invalid();
        String text = (String) children.get(0);
        if (text.trim().isEmpty() || text.length() > 4096) throw invalid();
        return text;
    }

    private static IOException invalid() { return new IOException("Invalid NOMAD FAQ"); }

    /** Strict bounded JSON for the Inertia envelope. Reject duplicate keys and excessive nesting. */
    private static final class Json {
        private static final Pattern NUMBER = Pattern.compile("-?(?:0|[1-9][0-9]*)(?:\\.[0-9]+)?(?:[eE][+-]?[0-9]+)?");
        private final String data;
        private int cursor, values;
        Json(String data) { this.data = data; }

        Object read() throws IOException {
            Object root = value(0);
            skipSpace();
            if (cursor != data.length()) throw invalid();
            return root;
        }

        private Object value(int depth) throws IOException {
            if (depth > 32 || ++values > 24000) throw invalid();
            if (take('{')) {
                Map<String, Object> object = new LinkedHashMap<>();
                if (take('}')) return object;
                do {
                    String key = string();
                    if (object.containsKey(key) || !take(':')) throw invalid();
                    object.put(key, value(depth + 1));
                } while (take(','));
                if (!take('}')) throw invalid();
                return object;
            }
            if (take('[')) {
                List<Object> array = new ArrayList<>();
                if (take(']')) return array;
                do { array.add(value(depth + 1)); } while (take(','));
                if (!take(']')) throw invalid();
                return array;
            }
            if (cursor >= data.length()) throw invalid();
            if (data.charAt(cursor) == '"') return string();
            if (data.startsWith("true", cursor)) { cursor += 4; return true; }
            if (data.startsWith("false", cursor)) { cursor += 5; return false; }
            if (data.startsWith("null", cursor)) { cursor += 4; return null; }
            Matcher number = NUMBER.matcher(data).region(cursor, data.length());
            if (!number.lookingAt()) throw invalid();
            cursor = number.end();
            // The only numbers consulted are heading levels.
            try { return Integer.valueOf(number.group()); }
            catch (NumberFormatException otherNumber) { return null; }
        }

        private void skipSpace() {
            while (cursor < data.length() && " \r\n\t".indexOf(data.charAt(cursor)) >= 0) cursor++;
        }

        private boolean take(char ch) {
            skipSpace();
            if (cursor >= data.length() || data.charAt(cursor) != ch) return false;
            cursor++;
            return true;
        }

        private String string() throws IOException {
            if (!take('"')) throw invalid();
            StringBuilder result = new StringBuilder();
            while (cursor < data.length()) {
                char ch = data.charAt(cursor++);
                if (ch == '"') return result.toString();
                if (ch < 32) throw invalid();
                if (ch == '\\') {
                    if (cursor >= data.length()) throw invalid();
                    ch = data.charAt(cursor++);
                    if (ch == 'u') {
                        int code = 0;
                        for (int i = 0; i < 4; i++) {
                            if (cursor >= data.length()) throw invalid();
                            int digit = Character.digit(data.charAt(cursor++), 16);
                            if (digit < 0) throw invalid();
                            code = 16 * code + digit;
                        }
                        ch = (char) code;
                    } else {
                        int code = "\"\\/bfnrt".indexOf(ch);
                        if (code < 0) throw invalid();
                        ch = "\"\\/\b\f\n\r\t".charAt(code);
                    }
                }
                result.append(ch);
            }
            throw invalid();
        }
    }
}
