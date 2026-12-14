package io.github.zcat_app.nomadus;

import static io.github.zcat_app.nomadus.ReaderText.tr;

import android.content.Context;
import android.content.Intent;
import android.graphics.Rect;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.util.AtomicFile;
import android.view.Gravity;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.accessibility.AccessibilityManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.window.OnBackInvokedDispatcher;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static io.github.zcat_app.nomadus.MedicineBrowseViews.MATCH;
import static io.github.zcat_app.nomadus.MedicineBrowseViews.WRAP;

/** One reader route from the Health shelf to name search, curated situations, and source labels. */
public final class NativeMedicinesActivity extends ReaderActivity {
    private static final int OPEN_LABEL = 1, OPEN_COMPARISON = 2;
    private static final String COMPARE = "compare";
    private int picker = -1;
    private String excludedId;
    private static final String MEDICINES = "medicines", NAME = "name", SITUATIONS = "situations";
    private static final String RETRY = "retry", MORE = "more";
    private static final int MATCH_MANUFACTURER_LIMIT = 50;
    private static final ExecutorService SOURCES = Executors.newCachedThreadPool();

    private enum Screen {
        HEALTH("Back to library"),
        MEDICINES("Back to Health & medicine"),
        NAME("Back to Medicines"),
        SITUATIONS("Back to Medicines"),
        MATCHES("Back to situations");

        final String back;

        Screen(String back) { this.back = back; }
    }

    private final ExecutorService details = Executors.newFixedThreadPool(3);
    private final SearchLoader loader = new SearchLoader(SOURCES, this::runOnUiThread);
    private final Map<String, String> pickerSets = new HashMap<>();
    private final Map<String, String> manufacturers = new HashMap<>();
    private final Set<String> readingManufacturer = new HashSet<>();
    private final Set<String> unavailableManufacturer = new HashSet<>();
    private final Map<String, View> controls = new LinkedHashMap<>();
    private final Map<String, MedicineBrowseViews.Card> visibleLabels = new LinkedHashMap<>();
    private Bundle positions = new Bundle();
    private Bundle deferredPosition;
    private Screen screen = Screen.HEALTH;
    private URI server;
    private ReaderTheme theme;
    private MedicineBrowseViews views;
    private TextView heading, nameStatus;
    private EditText nameInput;
    private LinearLayout results, browseContent;
    private Button more, nameRetry;
    private SearchSession nameSearch;
    private String nameDraft = "", situationSlug = "", situationTitle = "";
    private List<NomadSituations.Situation> catalogue;
    private int generation;
    private boolean openingLabel, labelReturning, browseLoading;
    private String cacheKey;

    static Intent intent(Context context, URI server, ReaderTheme theme) {
        return new Intent(context, NativeMedicinesActivity.class)
            .putExtra("server", server.toString()).putExtra("theme", theme.label);
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        String address = getIntent().getStringExtra("server");
        if (address == null) {
            finish();
            return;
        }
        server = URI.create(address);
        picker = getIntent().getIntExtra("picker", -1);
        excludedId = getIntent().getStringExtra("excluded");
        if (picker >= 0) screen = Screen.NAME;
        else if (getIntent().getBooleanExtra("direct", false)) screen = Screen.MEDICINES;
        theme = ReaderTheme.fromLabel(getIntent().getStringExtra("theme"));
        cacheKey = state == null ? null : state.getString("cache");
        if (cacheKey == null) cacheKey = UUID.randomUUID().toString();
        if (state != null) {
            screen = Screen.valueOf(state.getString("screen", Screen.HEALTH.name()));
            positions = state.getBundle("positions");
            if (positions == null) positions = new Bundle();
            nameDraft = state.getString("draft", "");
            situationSlug = state.getString("slug", "");
            situationTitle = state.getString("title", "");
            openingLabel = state.getBoolean("label");
            labelReturning = state.getBoolean("returned");
            Bundle savedManufacturers = state.getBundle("match-manufacturers");
            if (savedManufacturers != null) {
                for (String id : savedManufacturers.keySet()) {
                    manufacturers.put(id, savedManufacturers.getString(id));
                }
            }
            try (FileInputStream source = searchFile().openRead()) {
                nameSearch = SearchSession.readFrom(source);
            } catch (IOException absent) {
                // A missing cache just leaves the submitted query available to run again.
            }
            if (nameSearch != null) {
                nameSearch.reconnect(Collections.emptyList(), medicineFeed(nameSearch.query()));
            }
        }
        draw();
        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::onBackPressed);
        }
        if (screen == Screen.NAME) resumeNameRequest();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        if (!openingLabel && !labelReturning && deferredPosition == null && views != null) {
            String focused = null;
            View inputFocus = getCurrentFocus();
            for (Map.Entry<String, View> control : controls.entrySet()) {
                if (control.getValue() == inputFocus) {
                    focused = control.getKey();
                    break;
                }
            }
            remember(focused);
        }
        saveDraft();
        state.putString("screen", screen.name());
        state.putBundle("positions", positions);
        state.putString("draft", nameDraft);
        state.putString("slug", situationSlug);
        state.putString("title", situationTitle);
        state.putBoolean("label", openingLabel);
        state.putBoolean("returned", labelReturning);
        state.putString("cache", cacheKey);
        if (screen == Screen.MATCHES) state.putBundle("match-manufacturers", confirmedMatchManufacturers());
        AtomicFile file = searchFile();
        if (nameSearch == null) {
            file.delete();
        } else {
            FileOutputStream output = null;
            try {
                output = file.startWrite();
                nameSearch.writeTo(output);
                file.finishWrite(output);
            } catch (IOException unavailable) {
                if (output != null) file.failWrite(output);
            }
        }
    }

    /** Keep confirmed result lines stable while the active Match list rebuilds after recreation. */
    private Bundle confirmedMatchManufacturers() {
        Bundle saved = new Bundle();
        Set<String> ids = visibleLabels.isEmpty() ? manufacturers.keySet() : visibleLabels.keySet();
        for (String id : ids) {
            String manufacturer = manufacturers.get(id);
            // NOMAD returns 50 matches by default. Keep the saved instance state small.
            if (id.length() <= 20 && manufacturer != null && manufacturer.length() <= 512) {
                saved.putString(id, manufacturer);
                if (saved.size() == MATCH_MANUFACTURER_LIMIT) break;
            }
        }
        return saved;
    }

    private AtomicFile searchFile() {
        return new AtomicFile(new File(getCacheDir(), "medicine-search-" + cacheKey));
    }

    @Override protected void onDestroy() {
        details.shutdownNow();
        if (isFinishing() && cacheKey != null) searchFile().delete();
        super.onDestroy();
    }

    private void draw() {
        controls.clear();
        visibleLabels.clear();
        nameInput = null;
        views = new MedicineBrowseViews(this, theme, picker >= 0 ? tr("Back to comparison") : tr(screen.back),
            this::onBackPressed);
        heading = views.heading(title(), 28);
        heading.setFocusableInTouchMode(true);
        views.content.addView(heading, MATCH, WRAP);
        setContentView(views);
        views.installInsets(getWindow());
        views.requestApplyInsets();
        views.scroll.setOnScrollChangeListener((v, x, y, oldX, oldY) -> queueVisibleManufacturers());
        deferredPosition = positions.getBundle(screen.name());
        switch (screen) {
            case HEALTH:
                addChoice(MEDICINES, tr("Medicines"), tr("Find and read medicine labels"),
                    MedicineBrowseViews.Artwork.HEALTH, 0, Screen.MEDICINES);
                break;
            case MEDICINES:
                addChoice(NAME, tr("Search by name"), tr("Look up a brand or generic name"),
                    MedicineBrowseViews.Artwork.LOOKUP, 0, Screen.NAME);
                addChoice(SITUATIONS, tr("Browse by situation"), tr("Choose a topic to find matching labels"),
                    MedicineBrowseViews.Artwork.CATALOGUE, 1, Screen.SITUATIONS);
                View compare = views.card(tr("Compare medicines"), tr("View two medicine labels by topic"),
                    "", 2, MedicineBrowseViews.Artwork.COMPARE, true, false);
                controls.put(COMPARE, compare);
                compare.setOnClickListener(v -> {
                    if (openingLabel || labelReturning) return;
                    remember(COMPARE);
                    openingLabel = true;
                    startActivityForResult(new Intent(this, NativeCompareActivity.class)
                        .putExtra("server", server.toString()).putExtra("theme", theme.label), OPEN_COMPARISON);
                });
                views.add(views.content, compare, 9, MATCH);
                break;
            case NAME:
                drawName();
                break;
            case SITUATIONS:
                browseContent = views.column();
                views.content.addView(browseContent, MATCH, WRAP);
                if (catalogue == null) loadCatalogue();
                else showCatalogue();
                break;
            case MATCHES:
                views.add(views.content, views.text(tr("Matches from label text."), 16, theme.muted), 9, MATCH);
                browseContent = views.column();
                views.add(views.content, browseContent, 14, MATCH);
                loadMatches();
                break;
        }
        if (deferredPosition == null) heading.requestFocus();
        restorePosition();
    }

    private String title() {
        switch (screen) {
            case HEALTH: return tr("Health & medicine");
            case MEDICINES: return tr("Medicines");
            case NAME: return picker < 0 ? tr("Search by name") : NativeCompareActivity.prompt(picker);
            case SITUATIONS: return tr("Browse by situation");
            default: return situationTitle;
        }
    }

    private void addChoice(String key, String title, String detail, MedicineBrowseViews.Artwork art, int index, Screen target) {
        View card = views.card(title, detail, "", index, art, true, false);
        card.setOnClickListener(v -> open(target, key));
        controls.put(key, card);
        views.add(views.content, card, index == 0 ? 17 : 9, MATCH);
    }

    private void open(Screen next, String opener) {
        remember(opener);
        move(next);
    }

    private void move(Screen next) {
        saveDraft();
        hideKeyboard();
        ++generation;
        browseLoading = false;
        if (next == Screen.NAME || next == Screen.MATCHES) unavailableManufacturer.clear();
        screen = next;
        draw();
    }

    @Override public void onBackPressed() {
        if (picker >= 0) {
            finish();
            return;
        }
        switch (screen) {
            case MATCHES:
                positions.remove(Screen.MATCHES.name());
                move(Screen.SITUATIONS);
                break;
            case SITUATIONS:
            case NAME:
                positions.remove(screen.name());
                move(Screen.MEDICINES);
                break;
            case MEDICINES:
                positions.remove(Screen.MEDICINES.name());
                if (getIntent().getBooleanExtra("direct", false)) finish();
                else move(Screen.HEALTH);
                break;
            default:
                finish();
        }
    }

    private void drawName() {
        nameInput = new EditText(this);
        nameInput.setSingleLine(true);
        nameInput.setInputType(InputType.TYPE_CLASS_TEXT);
        nameInput.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        nameInput.setTextSize(16);
        nameInput.setTextColor(theme.ink);
        nameInput.setHintTextColor(theme.muted);
        nameInput.setHint(tr("Brand or generic name"));
        nameInput.setText(nameDraft);
        nameInput.setMinHeight(views.dp(48));
        nameInput.setPadding(views.dp(12), views.dp(8), views.dp(12), views.dp(8));
        nameInput.setBackground(views.controlBackground(theme.field, theme.edge, theme.controlRadius));
        nameInput.setOnEditorActionListener((v, action, event) -> {
            if (action != EditorInfo.IME_ACTION_SEARCH) return false;
            submitName();
            return true;
        });
        controls.put("query", nameInput);

        Button submit = views.control(tr("Search"), true);
        submit.setOnClickListener(v -> submitName());
        controls.put("submit", submit);
        LinearLayout form = views.column();
        if (getResources().getConfiguration().fontScale >= 1.5f) {
            form.addView(nameInput, MATCH, WRAP);
            views.add(form, submit, 8, WRAP);
        } else {
            form.setOrientation(LinearLayout.HORIZONTAL);
            form.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams field = new LinearLayout.LayoutParams(0, WRAP, 1);
            field.setMarginEnd(views.dp(8));
            form.addView(nameInput, field);
            form.addView(submit, WRAP, WRAP);
        }
        views.add(views.content, form, 15, MATCH);

        nameStatus = views.text("", 16, theme.muted);
        nameStatus.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        views.add(views.content, nameStatus, 9, MATCH);
        results = views.column();
        views.add(views.content, results, 14, MATCH);
        more = views.control(tr("More medicine labels"), false);
        more.setOnClickListener(v -> loadName(SearchSession.Action.MORE));
        views.add(views.content, more, 12, WRAP);
        controls.put(MORE, more);
        nameRetry = views.control(tr("Try again"), false);
        nameRetry.setOnClickListener(v -> loadName(SearchSession.Action.RETRY));
        views.add(views.content, nameRetry, 12, WRAP);
        controls.put(RETRY, nameRetry);
        renderName();
    }

    private void saveDraft() {
        if (nameInput != null) nameDraft = nameInput.getText().toString();
    }

    private void submitName() {
        saveDraft();
        String query = nameDraft.trim();
        if (query.isEmpty()) {
            nameInput.setError(tr("Enter a brand or generic name."));
            nameInput.requestFocus();
            return;
        }
        if (query.length() > 200) {
            nameInput.setError(tr("Enter 200 characters or fewer."));
            nameInput.requestFocus();
            return;
        }
        hideKeyboard();
        focus(controls.get("submit"));
        unavailableManufacturer.clear();
        nameSearch = new SearchSession(query);
        nameSearch.add(SearchSession.Type.LABELS, Collections.singletonList(medicineFeed(query)),
            Collections.emptyList());
        results.removeAllViews();
        for (String id : visibleLabels.keySet()) controls.remove(labelKey(id));
        visibleLabels.clear();
        loadName(SearchSession.Action.INITIAL);
    }

    private SearchSession.Feed medicineFeed(String query) {
        return picker >= 0 ? NomadSearch.comparisonPicker(server, query) : NomadSearch.medicine(server, query);
    }

    private SearchSession.Pane namePane() {
        return nameSearch == null ? null : nameSearch.pane(SearchSession.Type.LABELS);
    }

    private void resumeNameRequest() {
        SearchSession.Pane pane = namePane();
        if (pane == null || nameSearch.busy(pane)) return;
        SearchSession.Action pending = nameSearch.pending(pane);
        if (pending != null) loadName(pending);
        else if (nameSearch.needsInitial(pane)) loadName(SearchSession.Action.INITIAL);
    }

    private void loadName(SearchSession.Action action) {
        SearchSession request = nameSearch;
        SearchSession.Pane pane = namePane();
        if (pane == null) return;
        int previous = results.getChildCount();
        loader.load(request, pane, action, (search, list, reason, run) -> {
            if (screen != Screen.NAME || nameSearch != search || isFinishing() || isDestroyed()) return;
            renderName();
            if (action == SearchSession.Action.MORE && results.getChildCount() > previous
                && deferredPosition == null && !openingLabel && !labelReturning) {
                focus(results.getChildAt(previous));
            }
        });
        renderName();
    }

    private void renderName() {
        SearchSession.Pane pane = namePane();
        more.setVisibility(View.GONE);
        nameRetry.setVisibility(View.GONE);
        nameStatus.setVisibility(View.GONE);
        if (pane == null) return;
        List<SearchSession.Row> rows = nameSearch.showing(pane);
        for (int i = results.getChildCount(); i < rows.size(); i++) appendLabel(results, rows.get(i), i, false);
        String status = nameSearch.status(pane);
        if (!nameSearch.busy(pane) && !nameSearch.needsInitial(pane) && rows.isEmpty()
            && !nameSearch.hasRetryableFailure(pane)) status = picker >= 0 ? tr("No medicines match that name.") : tr("No medicine labels match that name.");
        nameStatus.setText(status);
        nameStatus.setVisibility(status.isEmpty() ? View.GONE : View.VISIBLE);
        more.setVisibility(nameSearch.moreVisible(pane) ? View.VISIBLE : View.GONE);
        nameRetry.setVisibility(nameSearch.hasRetryableFailure(pane) ? View.VISIBLE : View.GONE);
        more.setEnabled(!nameSearch.busy(pane));
        nameRetry.setEnabled(!nameSearch.busy(pane));
        more.setText(nameSearch.pending(pane) == SearchSession.Action.MORE ? tr("Loading…") : tr("More medicine labels"));
        nameRetry.setText(nameSearch.pending(pane) == SearchSession.Action.RETRY ? tr("Retrying…") : tr("Try again"));
        queueVisibleManufacturers();
        restorePosition();
    }

    private interface Read<T> {
        T load() throws IOException;
    }

    private interface Display<T> {
        void show(T result);
    }

    private <T> void request(String message, Read<T> read, Display<T> ready, Runnable unavailable) {
        int token = ++generation;
        browseLoading = true;
        controls.remove(RETRY);
        browseContent.removeAllViews();
        status(message);
        SOURCES.execute(() -> {
            try {
                T result = read.load();
                runOnUiThread(() -> {
                    if (token != generation || isFinishing() || isDestroyed()) return;
                    browseLoading = false;
                    browseContent.removeAllViews();
                    ready.show(result);
                    restorePosition();
                });
            } catch (IOException | NumberFormatException problem) {
                runOnUiThread(() -> {
                    if (token != generation || isFinishing() || isDestroyed()) return;
                    browseLoading = false;
                    browseContent.removeAllViews();
                    unavailable.run();
                    restorePosition();
                });
            }
        });
    }

    private void loadCatalogue() {
        request(tr("Loading situations…"), () -> NomadSituations.catalogue(server), list -> {
            catalogue = list;
            showCatalogue();
        }, () -> showProblem(tr("Situations unavailable"), tr("Try to load the situations from this library again."),
            this::loadCatalogue));
    }

    private void showCatalogue() {
        if (catalogue.isEmpty()) {
            status(tr("This library has no situations to browse."));
            return;
        }
        Map<String, List<NomadSituations.Situation>> grouped = new LinkedHashMap<>();
        for (NomadSituations.Situation item : catalogue) {
            grouped.computeIfAbsent(item.category, unused -> new ArrayList<>()).add(item);
        }
        for (Map.Entry<String, List<NomadSituations.Situation>> category : grouped.entrySet()) {
            views.add(browseContent, views.heading(category.getKey(), 20), 19, MATCH);
            LinearLayout group = views.situationGroup();
            views.add(browseContent, group, 7, MATCH);
            for (NomadSituations.Situation item : category.getValue()) {
                if (group.getChildCount() > 0) views.rule(group);
                LinearLayout row = views.situation(item.title);
                controls.put(item.slug, row);
                group.addView(row, MATCH, WRAP);
                row.setOnClickListener(v -> {
                    situationSlug = item.slug;
                    situationTitle = item.title;
                    open(Screen.MATCHES, item.slug);
                });
            }
        }
    }

    private void loadMatches() {
        String slug = situationSlug;
        request(tr("Loading matching labels…"), () -> NomadSituations.matches(server, slug), rows -> {
            if (rows == null) {
                showProblem(tr("Situation no longer available"), tr("Go back to choose another situation."), null);
            } else if (rows.isEmpty()) {
                status(tr("No matching labels. Choose another situation to continue browsing."));
            } else {
                for (int i = 0; i < rows.size(); i++) appendLabel(browseContent, rows.get(i), i, true);
                queueVisibleManufacturers();
            }
        }, () -> showProblem(tr("Matching labels unavailable"), tr("Try to load the matching labels from this library again."),
            this::loadMatches));
    }

    private void status(String message) {
        TextView status = views.text(message, 16, theme.muted);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        views.add(browseContent, status, 10, MATCH);
    }

    private void showProblem(String title, String detail, Runnable retry) {
        LinearLayout panel = views.problem(title, detail);
        if (retry != null) {
            Button button = views.control(tr("Try again"), false);
            button.setOnClickListener(v -> retry.run());
            views.add(panel, button, 13, WRAP);
            controls.put(RETRY, button);
        }
        views.add(browseContent, panel, 18, MATCH);
    }

    private void appendLabel(LinearLayout list, SearchSession.Row row, int index, boolean situation) {
        if (!row.note.isEmpty()) manufacturers.put(row.id, row.note);
        MedicineBrowseViews.Card card = views.card(row.title, row.detail, manufacturers.getOrDefault(row.id, ""),
            index, picker >= 0 ? MedicineBrowseViews.Artwork.PILL : MedicineBrowseViews.Artwork.HEALTH, false, situation);
        String key = labelKey(row.id);
        visibleLabels.put(row.id, card);
        controls.put(key, card);
        if (picker >= 0 && row.id.equals(excludedId)) {
            card.excluded(tr("Already selected"));
        } else if (NomadMedicineLabel.validId(row.id) && (picker < 0 || row.medicine != null)) {
            card.setOnClickListener(v -> showLabel(row, key, situation));
        } else {
            card.setClickable(false);
            card.setFocusable(false);
        }
        views.add(list, card, index == 0 ? 0 : 8, MATCH);
    }

    private static String labelKey(String id) { return "label:" + id; }

    /** The result feeds aggregate manufacturer separately from ID. Read the manufacturer at that exact ID. */
    private void queueVisibleManufacturers() {
        MedicineBrowseViews viewport = views;
        viewport.scroll.post(() -> {
            if (views != viewport || isDestroyed() || isFinishing()) return;
            int edge = viewport.scroll.getScrollY() + viewport.scroll.getHeight() + viewport.dp(160);
            for (Map.Entry<String, MedicineBrowseViews.Card> row : visibleLabels.entrySet()) {
                String id = row.getKey();
                if (NomadMedicineLabel.validId(id) && !manufacturers.containsKey(id) && !unavailableManufacturer.contains(id)
                    && positionOf(row.getValue()) <= edge && readingManufacturer.add(id)) {
                    requestManufacturer(id);
                }
            }
        });
    }

    private void requestManufacturer(String id) {
        details.execute(() -> {
            String name = null;
            String set = "";
            try {
                NomadMedicineLabel source = NomadMedicineLabel.read(server, id);
                name = source == null ? "" : source.text("manufacturer");
                if (picker >= 0 && source != null) set = source.text("set_id");
            } catch (IOException | NumberFormatException unavailable) {
                // The exact result can still open and retry even if this enrichment failed.
            }
            String manufacturer = name, setId = set;
            runOnUiThread(() -> {
                if (isDestroyed() || isFinishing()) return;
                readingManufacturer.remove(id);
                if (manufacturer == null) {
                    if (!manufacturers.containsKey(id)) unavailableManufacturer.add(id);
                    return;
                }
                if (!setId.isEmpty()) pickerSets.put(id, setId);
                manufacturers.putIfAbsent(id, manufacturer);
                MedicineBrowseViews.Card card = visibleLabels.get(id);
                if (card != null) card.manufacturer(manufacturers.get(id));
            });
        });
    }

    private void showLabel(SearchSession.Row row, String key, boolean situation) {
        if (openingLabel || labelReturning) return;
        remember(key);
        hideKeyboard();
        openingLabel = true;
        if (picker >= 0) {
            setResult(RESULT_OK, new Intent().putExtra("id", row.id).putExtra("name", row.title)
                .putExtra("brand", row.medicine.brand).putExtra("generic", row.medicine.generic)
                .putExtra("set", pickerSets.getOrDefault(row.id, ""))
                .putExtra("manufacturer", manufacturers.getOrDefault(row.id, "")));
            finish();
            return;
        }
        startActivityForResult(
            NativeMedicineLabelActivity.medicinesIntent(this, server, row.id, row.title, theme, situation), OPEN_LABEL);
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if ((requestCode == OPEN_LABEL || requestCode == OPEN_COMPARISON) && openingLabel) {
            openingLabel = false;
            labelReturning = true;
            deferredPosition = positions.getBundle(screen.name());
            if (requestCode == OPEN_LABEL) restoreManufacturer(resultCode, data);
            restorePosition();
        }
    }

    private void restoreManufacturer(int resultCode, Intent data) {
        if (resultCode != RESULT_OK || data == null || deferredPosition == null) return;
        String id = data.getStringExtra(NativeMedicineLabelActivity.RESULT_LABEL_ID);
        String manufacturer = data.getStringExtra(NativeMedicineLabelActivity.RESULT_MANUFACTURER);
        if (!NomadMedicineLabel.validId(id) || manufacturer == null
            || !labelKey(id).equals(deferredPosition.getString("key"))) return;
        unavailableManufacturer.remove(id);
        manufacturers.put(id, manufacturer);
        MedicineBrowseViews.Card card = visibleLabels.get(id);
        if (card != null) card.manufacturer(manufacturer);
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus && views != null) restorePosition();
    }

    private void remember(String key) {
        Bundle position = new Bundle();
        int y = views.scroll.getScrollY();
        position.putInt("scroll", y);
        View control = controls.get(key);
        if (control != null && isInScroll(control)) {
            position.putString("key", key);
            position.putInt("offset", positionOf(control) - y);
            position.putInt("width", views.scroll.getWidth());
        }
        positions.putBundle(screen.name(), position);
    }

    private boolean isInScroll(View target) {
        View parent = target;
        while (parent != null && parent != views.scroll) {
            parent = parent.getParent() instanceof View ? (View) parent.getParent() : null;
        }
        return parent == views.scroll;
    }

    private int positionOf(View target) {
        Rect bounds = new Rect();
        target.getDrawingRect(bounds);
        views.scroll.offsetDescendantRectToMyCoords(target, bounds);
        return bounds.top;
    }

    private void restorePosition() {
        Bundle position = deferredPosition;
        if (position == null || openingLabel || (labelReturning && !hasWindowFocus())) return;
        String key = position.getString("key");
        View control = controls.get(key);
        if (control == null && waitingForRows()) return;
        MedicineBrowseViews viewport = views;
        viewport.scroll.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override public boolean onPreDraw() {
                viewport.scroll.getViewTreeObserver().removeOnPreDrawListener(this);
                if (views != viewport || deferredPosition != position) return true;
                deferredPosition = null;
                labelReturning = false;
                int offset = position.getInt("scroll");
                if (control != null && isInScroll(control) && control.isShown()) {
                    if (position.getInt("width") == viewport.scroll.getWidth()) {
                        offset = positionOf(control) - position.getInt("offset");
                    } else {
                        offset = Math.max(0, positionOf(control) - viewport.dp(12));
                    }
                    focus(control);
                } else {
                    focus(heading);
                }
                viewport.scroll.scrollTo(0, offset);
                return true;
            }
        });
        viewport.scroll.invalidate();
    }

    private boolean waitingForRows() {
        if (screen == Screen.NAME) {
            SearchSession.Pane pane = namePane();
            return pane != null && (nameSearch.busy(pane) || nameSearch.pending(pane) != null);
        }
        return browseLoading;
    }

    private void focus(View view) {
        if (getSystemService(AccessibilityManager.class).isTouchExplorationEnabled()) {
            view.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null);
        } else {
            view.requestFocusFromTouch();
        }
    }

    private void hideKeyboard() {
        if (views != null) {
            getSystemService(InputMethodManager.class).hideSoftInputFromWindow(views.getWindowToken(), 0);
        }
    }
}
