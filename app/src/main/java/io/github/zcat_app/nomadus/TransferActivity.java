package io.github.zcat_app.nomadus;

import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.IOException;
import java.io.OutputStream;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import static io.github.zcat_app.nomadus.ReaderText.tr;
import io.github.zcat_app.nomadus.SavedList.Availability;
import io.github.zcat_app.nomadus.SavedList.Kind;
import io.github.zcat_app.nomadus.TransferFile.Item;

/** Export and import use temporary document grants only. Transfer state stays out of Binder. */
public final class TransferActivity extends ReaderFormActivity {
    private static final int CREATE = 1, OPEN = 2;
    private static final class InvalidFile extends IOException {
        private static final long serialVersionUID = 1;
    }
    private enum Page { BOOKMARKS, EXPORT, REVIEW, SUCCESS, DETAIL, MATCH, CONFIRM, ERROR }
    private LinearLayout page;
    private ScrollView scroll;
    private Session s;

    private static final class Session {
        final ExecutorService worker = Executors.newSingleThreadExecutor();
        final Context app;
        final String server;
        final String pending;
        TransferActivity owner;
        Future<?> work;
        volatile int generation;
        volatile boolean checking;

        // A read-only probe can be cancelled even during a confirmed import. Once the
        // writer owns the operation, Back must not claim that nothing changed.
        synchronized void beginWrite(int operation) throws IOException {
            if (generation != operation || Thread.currentThread().isInterrupted()) throw new IOException("Cancelled");
            checking = false;
        }
        String message = "", error = "", busy = "", filename = "", collections = "";
        Page screen = Page.BOOKMARKS;
        TransferPlan plan;
        TransferFile data;
        byte[] export;
        Item item, choice;
        TransferPlan.Match matches;
        NomadLibrary library;
        boolean writing, exportError;

        Session(TransferActivity activity) {
            app = activity.getApplicationContext();
            server = activity.getSharedPreferences("reader", MODE_PRIVATE).getString("server", "");
            pending = activity.getIntent().getStringExtra("pending");
        }

        boolean active() {
            return server.equals(app.getSharedPreferences("reader", MODE_PRIVATE).getString("server", ""));
        }
    }


    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        theme = ReaderTheme.fromLabel(getSharedPreferences("reader", MODE_PRIVATE).getString("theme", "Original"));
        s = (Session) getLastNonConfigurationInstance();
        boolean fresh = s == null;
        if (fresh) s = new Session(this);
        s.owner = this;
        if (s.server.isEmpty() || !s.active()) { finish(); return; }
        if (Build.VERSION.SDK_INT >= 33)
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(0, this::onBackPressed);
        if (fresh && s.pending != null) {
            try {
                TransferStore store = TransferStore.snapshot(this, s.server);
                s.item = store.data.items.get(s.pending);
                if (s.item == null || s.item.status == Availability.AVAILABLE) { finish(); return; }
                List<String> groups = new ArrayList<>();
                for (BookmarkCollections.Group group : store.data.groups)
                    if (group.members.contains(s.pending)) groups.add(group.name);
                s.collections = groups.isEmpty() ? tr("Unfiled") : String.join(", ", groups);
                s.screen = Page.DETAIL;
            } catch (Exception failure) {
                android.widget.Toast.makeText(this, tr("Couldn’t update Saved. Try again."), android.widget.Toast.LENGTH_SHORT).show();
                finish();
                return;
            }
        }
        draw();
        if (state != null && !fresh) scroll.post(() -> scroll.scrollTo(0, state.getInt("scroll")));
    }

    @Override public Object onRetainNonConfigurationInstance() { return s; }
    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (scroll != null) out.putInt("scroll", scroll.getScrollY());
    }
    @Override protected void onDestroy() {
        s.owner = null;
        if (!isChangingConfigurations()) {
            synchronized (s) {
                s.generation++;
                if (s.writing && !s.checking) s.worker.shutdown();
                else s.worker.shutdownNow();
            }
        }
        super.onDestroy();
    }

    @Override public void onBackPressed() {
        if (s.work != null) {
            synchronized (s) {
                if (s.writing && !s.checking) return;
                s.generation++;
                s.checking = s.writing = false;
            }
            s.work.cancel(true);
            s.work = null;
            s.busy = "";
            s.message = tr("Cancelled. Nothing changed.");
            draw();
            return;
        }
        switch (s.screen) {
            case DETAIL: case BOOKMARKS: finish(); break;
            case CONFIRM: show(Page.MATCH); break;
            case MATCH: show(Page.DETAIL); break;
            default: show(Page.BOOKMARKS);
        }
    }

    private void show(Page screen) {
        s.screen = screen;
        s.message = "";
        draw();
    }

    private String title() {
        switch (s.screen) {
            case EXPORT: return tr("Export bookmarks");
            case REVIEW: return tr("Review import");
            case SUCCESS: return tr("Import complete");
            case DETAIL: case MATCH: case CONFIRM: return s.item.title;
            case ERROR: return s.error;
            default: return tr("Bookmarks");
        }
    }

    private void draw() {
        LinearLayout root = column(), header = column();
        root.setBackgroundColor(theme.paper);
        header.setBackgroundColor(theme.mast);
        String parent = s.screen == Page.BOOKMARKS ? tr("Settings") : s.pending == null ? tr("Bookmarks")
            : s.screen == Page.DETAIL ? tr("Saved") : s.item.title;
        Button back = control(parent, theme.mast, theme.brand, theme.mark, theme.mast);
        back.setContentDescription(ReaderText.format("Back to %1$s", parent));
        back.setTypeface(Typeface.DEFAULT_BOLD);
        back.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        back.setMinHeight(dp(60));
        back.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.article_back, 0, 0, 0);
        back.setCompoundDrawableTintList(ColorStateList.valueOf(theme.brand));
        back.setCompoundDrawablePadding(dp(6));
        back.setEnabled(!s.writing || s.checking);
        back.setOnClickListener(v -> onBackPressed());
        add(header, back, 0);
        if (theme == ReaderTheme.DAYLIGHT) {
            View edge = new View(this);
            edge.setBackgroundColor(theme.seam);
            header.addView(edge, MATCH, dp(1));
        }
        add(root, header, 0);
        scroll = new ScrollView(this);
        root.addView(scroll, new LinearLayout.LayoutParams(MATCH, 0, 1));
        page = column();
        page.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        int width = getResources().getConfiguration().screenWidthDp;
        int padding = dp(width <= 350 ? 12 : 16);
        page.setPadding(padding, dp(16), padding, dp(24));
        scroll.addView(page, new android.widget.FrameLayout.LayoutParams(width > 608 ? dp(608) : MATCH, WRAP, Gravity.CENTER_HORIZONTAL));
        TextView heading = label(title(), 26, theme.ink);
        heading.setTypeface(Typeface.create(theme.titleFont, Typeface.NORMAL));
        if (Build.VERSION.SDK_INT >= 28) heading.setAccessibilityHeading(true);
        add(page, heading, 0);
        if (!s.busy.isEmpty()) {
            body(s.busy);
            if (!s.writing) action(tr("Cancel"), false, this::onBackPressed);
        } else {
            switch (s.screen) {
                case BOOKMARKS:
                    bold(tr("Current library"));
                    address();
                    if (!s.message.isEmpty()) body(s.message);
                    body(tr("Move your bookmarks and collections between devices using a file."));
                    next(tr("Export bookmarks"), this::prepare);
                    next(tr("Import bookmarks"), () -> picker(OPEN));
                    note(tr("Downloads and reading history stay on this device."));
                    break;
                case EXPORT:
                    body(s.server);
                    int[] counts = new int[Kind.values().length];
                    boolean pending = false;
                    for (Item item : s.data.items.values()) {
                        counts[item.kind.ordinal()]++;
                        pending |= item.status != Availability.AVAILABLE;
                    }
                    for (Kind kind : Kind.values()) row(tr(kind.plural), counts[kind.ordinal()], kind.ordinal() != 0);
                    row(tr("Collections"), s.data.groups.size(), true);
                    if (pending) note(tr("Includes unresolved bookmarks with their original sources and collections."));
                    bold(tr("Keep this file private"));
                    body(tr("Anyone with the file can read titles, medicine names and saved locations. Choose a trusted folder."));
                    note(tr("No passwords, downloads, reading history or device paths are included."));
                    action(tr("Choose where to save"), true, () -> picker(CREATE));
                    cancel();
                    break;
                case REVIEW: case SUCCESS: plan(); break;
                case ERROR:
                    add(page, label(tr("No bookmarks or collections changed."), 16, theme.error), 16);
                    body(s.message);
                    if (s.exportError) action(tr("Try again"), true, this::prepare);
                    else action(tr("Choose another file"), true, () -> picker(OPEN));
                    cancel();
                    break;
                default: detail();
            }
        }
        setContentView(root);
        readerBars(root, header, theme);
        heading.post(() -> heading.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null));
    }

    private void plan() {
        TransferPlan p = s.plan;
        boolean done = s.screen == Page.SUCCESS;
        bold(tr("Destination"));
        address();
        if (!s.message.isEmpty()) body(s.message);
        if (!done) {
            String hint = p.input.origin.isEmpty() ? "" : p.input.origin.equals(TransferFile.fingerprint(s.server))
                ? tr("Same NOMAD address") : tr("Different NOMAD address");
            note(hint.isEmpty() ? s.filename : hint + " · " + s.filename);
        }
        int existing = p.input.items.size() - p.additions.size();
        if (done || !p.changed) {
            if (done) {
                row(tr("Bookmarks added"), p.additions.size(), false);
                row(tr("Collections added"), p.newGroups.size(), true);
            }
            row(tr("Already saved"), existing, done);
            if (!done) {
                row(tr("New collections"), 0, true);
                note(tr("Nothing new to merge. Your matches and collections stay as they are."));
            } else if (p.counts[1] + p.counts[2] > 0) {
                note(ReaderText.format("Unavailable · %1$d   Needs review · %2$d", p.counts[1], p.counts[2]));
                note(tr("Existing bookmarks keep their collections and gain the new ones."));
            } else note(tr("All bookmarks imported."));
            action(tr("View Saved"), true, this::saved);
            action(tr("Done"), false, () -> show(Page.BOOKMARKS));
            return;
        }
        bold(ReaderText.format("Bookmarks · %1$d     Collections · %2$d", p.input.items.size(), p.input.groups.size()));
        int[] totals = new int[Kind.values().length];
        for (Item item : p.input.items.values()) totals[item.kind.ordinal()]++;
        List<String> summary = new ArrayList<>();
        for (Kind k : Kind.values()) summary.add(ReaderText.format("%1$s (%2$d)", tr(k.plural), totals[k.ordinal()]));
        note(String.join(", ", summary));
        row(tr("Available"), p.counts[0], false);
        row(tr("Already saved"), existing, true);
        row(tr("Unavailable"), p.counts[1], true);
        row(tr("Needs review"), p.counts[2], true);
        int shown = 0;
        for (String id : p.additions.keySet()) {
            TransferPlan.Match m = p.additions.get(id);
            if (m.exact != null || shown++ >= 3) continue;
            Item x = p.input.items.get(id);
            note(x.title + " · " + (x.kind == Kind.MEDICINE && m.status == Availability.REVIEW
                ? tr("Needs a verified label ID.") : tr(m.status.label)));
        }
        if (shown != 0) body(tr("All bookmarks will be imported. You can resolve unavailable or uncertain matches later in Saved."));
        if (existing != 0) note(tr("Add memberships to existing bookmarks."));
        if (!p.conflicts.isEmpty()) {
            note(tr("Keep collections separate"));
            for (String conflict : p.conflicts) note(conflict);
        }
        note(tr("No media will be downloaded."));
        action(tr("Import all bookmarks"), true, () -> review(null));
        cancel();
    }

    private void detail() {
        note(s.item.source + " · " + s.server);
        bold(tr(s.item.status.label));
        body(ReaderText.format("Collections · %1$s", s.collections));
        if (!s.message.isEmpty()) body(s.message);
        if (s.screen == Page.MATCH) {
            note(tr("Choose the edition you want."));
            for (Item item : s.matches.choices) next(s.matches.edition(item), () -> { s.choice = item; show(Page.CONFIRM); });
            action(tr("Cancel"), false, () -> show(Page.DETAIL));
        } else if (s.screen == Page.CONFIRM) {
            bold(s.matches.edition(s.choice));
            note(tr("Link this bookmark to the selected edition? Your collections will stay the same."));
            action(tr("Link bookmark"), true, () -> check(false, s.choice));
            action(tr("Cancel"), false, () -> show(Page.DETAIL));
        } else {
            if (s.item.status != Availability.AVAILABLE) {
                boolean medicine = s.item.kind == Kind.MEDICINE;
                boolean review = !medicine && s.item.status == Availability.REVIEW;
                note(medicine ? tr("Only a verified label set ID can reconnect this bookmark.")
                    : review ? tr("Choose a matching edition.")
                    : tr("This item is missing from this library."));
                if (review) action(tr("Review matches"), true, () -> check(true, null));
                action(tr("Check availability"), !review, () -> check(false, null));
            }
            action(tr("Back to Saved"), false, this::finish);
        }
    }

    private void saved() {
        if (!s.active()) { finish(); return; }
        if (s.library != null) ReaderSettingsActivity.refresh.publish(getTaskId(), URI.create(s.server), s.library);
        startActivity(new Intent(this, NativeReaderActivity.class).putExtra("connection-changed", true)
            .putExtra("transferred", true).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP));
        finish();
    }

    private void address() { add(page, label(s.server, 16, theme.ink), 0); }
    private void note(String text) { add(page, label(text, 14, theme.muted), 8); }
    private void body(String text) { add(page, label(text, 16, theme.ink), 12); }
    private void bold(String text) {
        TextView caption = label(text, 16, theme.ink);
        caption.setTypeface(Typeface.DEFAULT_BOLD);
        add(page, caption, 16);
    }
    private void row(String name, int count, boolean divider) {
        if (divider) {
            View rule = new View(this);
            rule.setBackgroundColor(theme.seam);
            page.addView(rule, MATCH, dp(1));
        }
        LinearLayout line = new LinearLayout(this);
        line.setPadding(0, dp(8), 0, dp(8));
        line.addView(label(name, 16, theme.ink), new LinearLayout.LayoutParams(0, WRAP, 1));
        TextView n = label(ReaderText.number(count), 16, theme.ink);
        n.setTypeface(Typeface.DEFAULT_BOLD);
        line.addView(n);
        add(page, line, 0);
    }
    private Button action(String name, boolean primary, Runnable click) {
        Button button = control(name, primary ? theme.action : theme.field, primary ? theme.onAction : theme.ink,
            theme.focus, primary ? theme.action : theme.edge);
        button.setGravity(Gravity.CENTER);
        button.setTypeface(Typeface.DEFAULT_BOLD);
        button.setOnClickListener(v -> click.run());
        add(page, button, 8);
        return button;
    }
    private void next(String name, Runnable click) {
        Button button = action(name, false, click);
        button.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        button.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, R.drawable.settings_forward, 0);
        button.setCompoundDrawableTintList(ColorStateList.valueOf(theme.action));
    }
    private void cancel() {
        action(tr("Cancel"), false, () -> {
            s.screen = Page.BOOKMARKS;
            s.message = tr("Cancelled. Nothing changed.");
            draw();
        });
    }

    private void picker(int request) {
        Intent picker = new Intent(request == CREATE ? Intent.ACTION_CREATE_DOCUMENT : Intent.ACTION_OPEN_DOCUMENT);
        picker.addCategory(Intent.CATEGORY_OPENABLE).setType("application/json");
        if (request == CREATE) picker.putExtra(Intent.EXTRA_TITLE, "nomadus-bookmarks.json");
        try { startActivityForResult(picker, request); }
        catch (android.content.ActivityNotFoundException failure) {
            s.message = tr("No file picker available.");
            s.screen = Page.BOOKMARKS;
            draw();
        }
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        Uri uri = data == null ? null : data.getData();
        if (result != RESULT_OK || uri == null || !"content".equals(uri.getScheme())) {
            s.screen = Page.BOOKMARKS;
            s.message = tr("Cancelled. Nothing changed.");
            draw();
        } else if (request == CREATE) {
            run(tr("Saving…"), true, true, operation -> {
                if (s.export == null || !s.active()) throw new IOException("Expired export");
                try (OutputStream out = s.app.getContentResolver().openOutputStream(uri, "wt")) {
                    if (out == null) throw new IOException("Cannot write destination");
                    out.write(s.export);
                }
                return () -> {
                    s.screen = Page.BOOKMARKS;
                    s.message = tr("File saved. Move it to your other device.");
                };
            });
        } else if (request == OPEN) review(uri);
    }

    private void prepare() {
        run(tr("Reading bookmarks…"), false, true, operation -> {
            TransferFile data = TransferStore.snapshot(s.app, s.server).data;
            byte[] export = data.encode(false);
            return () -> { s.export = export; s.data = data; s.screen = Page.EXPORT; };
        });
    }

    private void review(Uri document) {
        boolean commit = document == null;
        run(commit ? tr("Importing…") : tr("Checking bookmarks…"), commit, false, operation -> {
            TransferFile input;
            String name;
            if (commit) { input = s.plan.input; name = s.filename; }
            else {
                byte[] bytes = TransferFile.read(s.app.getContentResolver().openInputStream(document));
                try { input = TransferFile.parse(bytes, false); }
                catch (TransferFile.Version version) { throw version; }
                catch (IOException invalid) { throw new InvalidFile(); }
                name = tr("Bookmark file");
                try (android.database.Cursor cursor = s.app.getContentResolver().query(document,
                        new String[]{android.provider.OpenableColumns.DISPLAY_NAME}, null, null, null)) {
                    if (cursor != null && cursor.moveToFirst() && !cursor.isNull(0)) name = cursor.getString(0);
                } catch (RuntimeException ignored) { }
            }
            String filename = name;
            NomadLibrary library = NomadLibrary.discover(URI.create(s.server));
            TransferStore store = TransferStore.snapshot(s.app, s.server);
            TransferPlan plan = store.review(input, new TransferLookup(library, () -> s.generation != operation));
            if (commit) s.beginWrite(operation);
            boolean success = commit && plan.same(s.plan) && store.commit(plan);
            return () -> {
                s.filename = filename;
                s.library = library;
                s.plan = plan;
                s.screen = success ? Page.SUCCESS : Page.REVIEW;
                if (commit && !success) s.message = tr("Library changed. Review again.");
            };
        });
    }

    private void check(boolean choose, Item selection) {
        run(tr("Checking availability…"), true, false, operation -> {
            NomadLibrary library = NomadLibrary.discover(URI.create(s.server));
            TransferPlan.Match result = new TransferLookup(library, () -> s.generation != operation).find(s.item);
            s.beginWrite(operation);
            boolean connected = selection != null || result.exact != null;
            List<String> groups = connected || result.status != s.item.status
                ? TransferStore.resolve(s.app, s.server, s.item, result, selection) : null;
            return () -> {
                if (groups != null) s.collections = groups.isEmpty() ? tr("Unfiled") : String.join(", ", groups);
                s.matches = result;
                s.item.status = connected ? Availability.AVAILABLE : result.status;
                s.screen = choose && !connected && !result.choices.isEmpty() ? Page.MATCH : Page.DETAIL;
                s.message = connected ? tr("Bookmark reconnected.")
                    : tr("No verified match yet. Bookmark kept.");
                if (s.owner != null) ReaderSettingsActivity.refresh.publish(s.owner.getTaskId(), library.server, library);
            };
        });
    }

    private interface Task { Runnable execute(int generation) throws Exception; }
    private void run(String busy, boolean writing, boolean exporting, Task operation) {
        if (s.work != null) return;
        int generation = ++s.generation;
        s.writing = writing;
        s.checking = !exporting;
        s.busy = busy;
        s.message = "";
        draw();
        s.work = s.worker.submit(() -> {
            try {
                if (!s.active()) throw new IOException("Different destination");
                Runnable publish = operation.execute(generation);
                runOnUiThread(() -> complete(generation, publish));
            } catch (Exception failure) {
                runOnUiThread(() -> complete(generation, () -> {
                    if (s.pending != null) {
                        s.screen = Page.DETAIL;
                        s.message = tr("Couldn’t verify this item. Status unchanged. Try again.");
                        return;
                    }
                    s.screen = Page.ERROR;
                    s.exportError = exporting;
                    boolean version = failure instanceof TransferFile.Version;
                    boolean invalid = failure instanceof InvalidFile;
                    s.error = invalid ? tr("Incomplete or invalid file")
                        : exporting ? tr("Couldn’t save file")
                        : version ? tr("Unsupported version") : tr("Import failed");
                    s.message = invalid ? tr("Export the bookmarks again and choose the new file.")
                        : exporting ? tr("Discard any incomplete copy and choose a writable folder.")
                        : version ? tr("Choose a version 1 bookmark file.")
                        : tr("Check the file, connection and free space. Then choose the file again.");
                }));
            }
        });
    }
    private void complete(int generation, Runnable publish) {
        if (generation != s.generation) return;
        s.work = null;
        s.checking = s.writing = false;
        s.busy = "";
        publish.run();
        if (s.owner != null) s.owner.draw();
    }
}
