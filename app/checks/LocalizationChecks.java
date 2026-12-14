package io.github.zcat_app.nomadus;

import com.sun.source.tree.ConditionalExpressionTree;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.LiteralTree;
import com.sun.source.tree.MethodInvocationTree;
import com.sun.source.tree.ParenthesizedTree;
import com.sun.source.util.JavacTask;
import com.sun.source.util.TreeScanner;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.tools.JavaCompiler;
import javax.tools.ToolProvider;
import static io.github.zcat_app.nomadus.ReaderLanguage.ENGLISH;
import static io.github.zcat_app.nomadus.ReaderText.Count;

/** Offline checks against both the actual catalogs and the Android callers' Java syntax trees. */
public final class LocalizationChecks {
    private static final Pattern SLOT = Pattern.compile("%([1-9][0-9]*)\\$(?:\\.\\d+)?([sdf])");
    private static int calls;

    private static void require(boolean valid, Object reason) {
        if (!valid) throw new AssertionError(reason);
    }

    private static Map<Integer, String> signature(String text) {
        Map<Integer, String> types = new HashMap<>();
        Matcher matcher = SLOT.matcher(text);
        require(!matcher.replaceAll("").contains("%"), text);
        matcher.reset();
        while (matcher.find()) {
            int id = Integer.parseInt(matcher.group(1));
            String type = matcher.group(2);
            String previous = types.put(id, type);
            require(previous == null || type.equals(previous), text);
        }
        for (int i = 1; i <= types.size(); i++) require(types.containsKey(i), text);
        return types;
    }

    private static void message(String key, String translation) {
        require(!translation.isBlank(), key);
        Map<Integer, String> signature = signature(key);
        require(signature.equals(signature(translation)), key + " => " + translation);
        Object[] args = new Object[signature.size()];
        signature.forEach((index, type) -> args[index - 1] = switch (type) {
            case "d" -> 42;
            case "f" -> 12.5;
            default -> "50% · %1$s · 東京";
        });
        String.format(ReaderText.locale(), translation, args);
    }

    private static void keys(String... keys) {
        for (String key : keys) require(ENGLISH.catalog.containsKey(key), "Missing key: " + key);
    }

    private static void inspect(ExpressionTree expression, int arguments) {
        if (expression instanceof ConditionalExpressionTree choice) {
            inspect(choice.getTrueExpression(), arguments);
            inspect(choice.getFalseExpression(), arguments);
        } else if (expression instanceof ParenthesizedTree wrapper) {
            inspect(wrapper.getExpression(), arguments);
        } else if (expression instanceof LiteralTree literal && literal.getValue() instanceof String key) {
            keys(key);
            if (arguments >= 0) require(signature(key).size() == arguments, key + " takes " + arguments);
            calls++;
        }
    }

    private static void callers(Path root) throws Exception {
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        try (var manager = compiler.getStandardFileManager(null, null, null);
                var paths = Files.list(root)) {
            var sources = manager.getJavaFileObjectsFromPaths(paths.filter(p -> p.toString().endsWith(".java")).toList());
            JavacTask task = (JavacTask) compiler.getTask(null, manager, null, List.of("-proc:none"), null, sources);
            new TreeScanner<Void, Void>() {
                @Override public Void visitMethodInvocation(MethodInvocationTree call, Void unused) {
                    String name = call.getMethodSelect().toString();
                    var arguments = call.getArguments();
                    if (name.equals("tr") || name.equals("ReaderText.tr")) inspect(arguments.get(0), -1);
                    if (name.equals("ReaderText.format")) inspect(arguments.get(0), arguments.size() - 1);
                    return super.visitMethodInvocation(call, unused);
                }
            }.scan(task.parse(), null);
        }
        require(calls > 500, "Wrong source directory");
        for (var shelf : BrowseCatalog.Shelf.values()) keys(shelf.title, shelf.description);
        for (var type : SearchSession.Type.values()) keys(type.label, type.one);
        for (var kind : SavedList.Kind.values()) keys(kind.label, kind.plural);
        for (var state : SavedList.Availability.values()) keys(state.label);
        for (var category : SavedCategories.Category.values()) keys(category.label);
        for (var order : SavedList.Order.values()) keys(order.label, order.description);
        for (var topic : MedicineComparison.Topic.values()) keys(topic.title);
        keys("More %1$s", "No %1$s found in the sources that responded.");
        keys("Relevance", "A–Z", "Z–A", "%1$s is still unavailable.", "Original", "Daylight", "Night");
    }

    public static void main(String[] args) throws Exception {
        Locale.setDefault(Locale.forLanguageTag("ar-EG"));
        callers(Path.of(args[0]));
        require(Arrays.equals(ReaderLanguage.names(), new String[]{
            "English", "Čeština", "Español", "Deutsch", "Français", "Русский", "Português (Brasil)",
            "ไทย", "日本語", "简体中文", "한국어"}), "reviewed choices");
        String[] tags = {"en", "cs", "es", "de", "fr", "ru", "pt-BR", "th", "ja", "zh-Hans", "ko"};
        String[] settings = {"Settings", "Nastavení", "Ajustes", "Einstellungen", "Paramètres", "Настройки", "Configurações",
            "การตั้งค่า", "設定", "设置", "설정"};
        for (ReaderLanguage language : ReaderLanguage.values()) {
            require(tags[language.ordinal()].equals(language.tag), language);
            ReaderText.select(language.tag);
            require(ReaderText.selected() == language && ReaderText.locale().toLanguageTag().equals(language.tag), language);
            require(ReaderText.tr("Settings").equals(settings[language.ordinal()]), language);
            require(ReaderText.format("Play %1$s", "Settings · %1$s").contains("Settings · %1$s"), language);
            require(ENGLISH.catalog.keySet().equals(language.catalog.keySet()), language);
            language.catalog.forEach(LocalizationChecks::message);
            require(language.quantities.keySet().equals(EnumSet.allOf(Count.class)), language);
            for (Count key : Count.values()) {
                var translations = language.quantities.get(key);
                for (String template : translations.values()) message("%1$d", template);
                for (int n : new int[]{0, 1, 2, 3, 4, 5, 11, 21, 22, 101, 1000000}) {
                    require(translations.containsKey(language.category(n)), key);
                    require(ReaderText.quantity(key, n).contains(ReaderText.number(n)), key);
                }
            }
        }
        for (String value : new String[]{null, "", "unknown", "cs-fake", "pt", "pt-PT", "pt_BR", "zh", "zh-Hant", "zh-CN", "ja-JP"}) {
            ReaderText.select("cs");
            ReaderText.select(value);
            require("en".equals(ReaderText.language()) && "Settings".equals(ReaderText.tr("Settings")), "fallback " + value);
        }
        Book book = new Book("id", "Settings", "", "", "", "", "/archive", "2026-03", false, false, false);
        ReaderText.select("de");
        require(SearchSession.Type.ARTICLES.message("More %1$s").equals("Weitere Artikel"), "German noun");
        ReaderText.select("fr");
        require(SearchSession.Type.ARTICLES.message("No %1$s found in the sources that responded.")
            .startsWith("Articles · "), "result category");
        ReaderText.select("ZH-hans");
        require(ReaderText.language().equals("zh-Hans"), "canonical script tag");
        for (String tag : new String[]{"th", "ja", "zh-Hans", "ko"}) {
            ReaderText.select(tag);
            require(ReaderText.selected().category(1) == ReaderLanguage.Form.OTHER, tag);
            String title = "น้ำ 日本語 简体中文 한글 · Settings";
            require(ReaderText.format("Play %1$s", title).contains(title), tag);
        }
        ReaderText.select("PT-br");
        require(ReaderText.language().equals("pt-BR"), "canonical Brazilian tag");
        require(book.edition().equals("mar. 2026"), book.edition());
        require(ReaderText.format("%1$.1f MB", 1.5).equals("1,5 MB"), "Brazilian decimal");
        for (String tag : new String[]{"fr", "pt-BR", "es", "de"}) {
            ReaderLanguage language = ReaderLanguage.resolve(tag);
            boolean zeroSingular = tag.equals("pt-BR") || tag.equals("fr");
            require(language.category(0) == (zeroSingular ? ReaderLanguage.Form.ONE : ReaderLanguage.Form.OTHER), tag);
            require(language.category(1) == ReaderLanguage.Form.ONE && language.category(2) == ReaderLanguage.Form.OTHER, tag);
        }
        ReaderText.select("ru");
        for (int n : new int[]{0, 5, 11, 12, 13, 14, 20, 111, 114})
            require(ReaderText.selected().category(n) == ReaderLanguage.Form.MANY, n);
        for (int n : new int[]{1, 21, 101, 121})
            require(ReaderText.selected().category(n) == ReaderLanguage.Form.ONE, n);
        for (int n : new int[]{2, 4, 22, 24, 102, 124})
            require(ReaderText.selected().category(n) == ReaderLanguage.Form.FEW, n);
        ReaderText.select("cs");
        require(ReaderText.tr("unknown message").equals("unknown message"), "missing key fallback");
        require(book.edition().equals("bře 2026"), book.edition());
        require(ReaderText.format("%1$.1f MB", 1.5).equals("1,5 MB"), "decimal comma");
        require(ReaderText.format("Play %1$s", "Settings · %1$s").equals("Přehrát Settings · %1$s"), "source unchanged");
        require(ReaderText.format("Delete “%1$s”?", "50%").equals("Smazat sbírku „50%“?"), "collection unchanged");
        require(ReaderText.quantity(Count.ITEMS, 1).equals("1 položka."), "one");
        require(ReaderText.quantity(Count.ITEMS, 4).equals("4 položky."), "few");
        require(ReaderText.quantity(Count.ITEMS, 22).equals("22 položek."), "other");
        ReaderText.select("en");
        require(book.edition().equals("Mar 2026"), book.edition());
        require(ReaderText.format("%1$.1f MB", 1.5).equals("1.5 MB"), "decimal point");
        require(ReaderText.quantity(Count.ITEMS, 1).equals("1 item."), "one");
        require(ReaderText.quantity(Count.ITEMS, 0).equals("0 items."), "zero");
        require(ReaderText.quantity(Count.ITEMS, 2).equals("2 items."), "other");
        require(book.title.equals("Settings") && book.id.equals("id"), "stable source");
        System.out.printf(Locale.ROOT, "PASS: %d messages, %d plural families, %d literal call sites/branches, %d languages%n",
            ENGLISH.catalog.size(), Count.values().length, calls, ReaderLanguage.values().length);
    }
}
