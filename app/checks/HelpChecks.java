package io.github.zcat_app.nomadus;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;

public final class HelpChecks {
    private static int assertions;

    public static void main(String[] args) throws Exception {
        String first = heading(3, "What is NOMAD?");
        String second = heading(3, "Do I need internet to use NOMAD?");
        String last = heading(3, "How current is the content?");
        String list = tag("List", "\"ordered\":false", item("One") + "," + item("Two") + "," + item("Three"));
        String admin = heading(3, "How to administer NOMAD?") + "," + paragraph("Unrelated server controls");
        String blocks = String.join(",", heading(1, "Frequently Asked Questions"), admin, first,
            paragraph("It's a server & reader."), second, paragraph("Use it offline."), list, admin, last,
            paragraph("Check the date."), admin);
        String page = html(blocks);
        ReaderText.select("cs");
        FaqPage.Question[] result = parse(page);
        check(result.length == 3, "only reader questions");
        check("Nápověda".equals(ReaderText.tr("Help")), "Czech screen name");
        check("Zkusit znovu".equals(ReaderText.tr("Try again")), "Czech retry");
        check("What is NOMAD?".equals(result[0].title), "English source retained");
        check("It's a server & reader.".equals(result[0].paragraph), "HTML attribute decoded once");
        check(result[1].bullets.equals(Arrays.asList("One", "Two", "Three")), "list order and isolation");
        check(result[2].paragraph.equals("Check the date."), "answer stops before admin section");
        check(parse(page.replace("Check the date.", "New \\u0064ate. "))[2].paragraph.equals("New date. "),
            "read current source and unescape JSON");
        URI server = NomadAddress.parse("http://nomad.local:8080/reader");
        check(NomadAddress.endpoint(server, FaqPage.PATH).toString().equals("http://nomad.local:8080/reader/docs/faq"),
            "connected address and base path");
        reject("", "empty reply");
        reject(page.substring(0, page.length() / 2), "truncated HTML");
        reject(page.replace("docs/show", "admin/show"), "different component");
        reject(page.replace("/docs/faq", "/docs/home"), "unrelated document");
        reject(page.replace("id=\"app\"", "id=\"other\""), "not the Inertia root");
        reject(page.replace("Frequently Asked Questions", "Other page"), "wrong title");
        reject(page.replace("What is NOMAD?", "Different question"), "missing question");
        reject(html(blocks.replace(first, heading(2, "What is NOMAD?"))), "wrong heading level");
        reject(html(blocks + "," + last + "," + paragraph("Ambiguous")),"duplicate question");
        reject(html(blocks.replace(paragraph("Check the date."), paragraph(""))), "empty answer");
        reject(html(blocks.replace(paragraph("Check the date."), tag("Link", "", "\"Admin\""))), "link in answer");
        reject(html(blocks.replace(paragraph("Check the date.") + ",", "")), "missing answer");
        reject(html(blocks.replace(list + ",", "")), "missing list");
        reject(html(blocks.replace("," + item("Three"), "")), "partial list");
        reject(html(blocks.replace("\"ordered\":false", "\"ordered\":true")), "unexpected list type");
        reject(page.replace("Check the date.", "oops\\q"), "bad JSON escape");
        reject(page.replace("data-page=\"{", "data-page=\"{\""), "invalid JSON");
        reject(page.replace("data-page=\"{", "data-page=\"{&quot;url&quot;:null,"), "duplicate JSON key");
        reject(page.replace("data-page=\"{", "data-page=\"{&quot;x&quot;:" + "[".repeat(40) + "0"
            + "]".repeat(40) + ","), "excessive nesting");
        reject(page.replace("Check the date.", "x".repeat(4097)), "oversized text");
        reject(page + " ".repeat(FaqPage.LIMIT), "oversized document");
        if (args.length == 1) {
            FaqPage.Question[] live = FaqPage.parse(Files.readAllBytes(Paths.get(args[0])));
            check(live.length == 3 && live[1].bullets.size() == 3, "live questions and list");
            for (FaqPage.Question entry : live)
                System.out.println(entry.title + "\n" + entry.paragraph + "\n" + entry.bullets);
        }
        System.out.println("PASS: " + assertions + " Help assertions");
    }

    private static String tag(String name, String attributes, String children) {
        return "{\"$$mdtype\":\"Tag\",\"name\":\"" + name + "\",\"attributes\":{" + attributes
            + "},\"children\":[" + children + "]}";
    }

    private static String heading(int level, String text) {
        return tag("Heading", "\"level\":" + level, "\"" + text + "\"");
    }

    private static String paragraph(String text) { return tag("Paragraph", "", "\"" + text + "\""); }
    private static String item(String text) { return tag("li", "", "\"" + text + "\""); }

    private static String html(String blocks) {
        String json = "{\"component\":\"docs/show\",\"url\":\"/docs/faq\",\"props\":{\"content\":"
            + tag("article", "", blocks) + "}}";
        return "<html><head></head><body><div id=\"app\" data-page=\""
            + json.replace("&", "&amp;").replace("\"", "&quot;").replace("'", "&apos;")
            + "\"></div></body></html>";
    }

    private static void reject(String page, String reason) throws IOException {
        try {
            parse(page);
            throw new AssertionError("accepted " + reason);
        } catch (IOException expected) {
            assertions++;
        }
    }

    private static FaqPage.Question[] parse(String page) throws IOException {
        return FaqPage.parse(page.getBytes(StandardCharsets.UTF_8));
    }

    private static void check(boolean passed, String reason) {
        if (!passed) throw new AssertionError(reason);
        assertions++;
    }
}
