package io.github.zcat_app.nomadus;

import static io.github.zcat_app.nomadus.ReaderText.tr;

import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.os.Bundle;
import android.text.SpannableString;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.accessibility.AccessibilityManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.Toast;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.IOException;
import java.net.URI;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Reads a medicine label in native views. Search owns the results and restores the opening row. */
public final class NativeMedicineLabelActivity extends ReaderActivity {
    private static final int MATCH = LinearLayout.LayoutParams.MATCH_PARENT;
    private static final int WRAP = LinearLayout.LayoutParams.WRAP_CONTENT;
    static final String RESULT_LABEL_ID = "label-id";
    static final String RESULT_MANUFACTURER = "manufacturer";
    private static final String RETURN_MANUFACTURER = "return-manufacturer";
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private ReaderTheme theme;
    private URI server;
    private String id, resultTitle;
    private MedicineBookmarks bookmarks;
    private MedicineBookmarks.Entry expected, savedEntry;
    private MedicineBookmarks.Lookup lookup;
    private ImageButton bookmark;
    private boolean fromSaved, marked, verified;
    private ScrollView scroll;
    private LinearLayout content;
    private int savedScroll;

    static Intent intent(Context context, URI server, String id, String title, ReaderTheme theme) {
        return new Intent(context, NativeMedicineLabelActivity.class)
            .putExtra("server", server.toString()).putExtra("id", id)
            .putExtra("title", title).putExtra("theme", theme.label);
    }

    static Intent savedIntent(Context context, URI server, MedicineBookmarks.Entry entry, ReaderTheme theme) {
        return intent(context, server, entry.row, entry.title, theme)
            .putExtra("saved-set", entry.set).putExtra("saved-manufacturer", entry.manufacturer);
    }

    static Intent medicinesIntent(Context context, URI server, String id, String title, ReaderTheme theme,
                                  boolean situation) {
        return intent(context, server, id, title, theme).putExtra("situation", situation)
            .putExtra(RETURN_MANUFACTURER, true);
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        String address = getIntent().getStringExtra("server");
        server = address == null ? null : URI.create(address);
        id = getIntent().getStringExtra("id");
        resultTitle = getIntent().getStringExtra("title");
        theme = ReaderTheme.fromLabel(getIntent().getStringExtra("theme"));
        if (server == null || !NomadMedicineLabel.validId(id)) {
            finish();
            return;
        }
        bookmarks = new MedicineBookmarks(getNoBackupFilesDir(), server.toString());
        String set = getIntent().getStringExtra("saved-set");
        fromSaved = set != null;
        if (fromSaved) expected = new MedicineBookmarks.Entry(set, id, resultTitle,
            getIntent().getStringExtra("saved-manufacturer"), 0);
        if (state != null) {
            savedScroll = state.getInt("scroll");
            if (state.containsKey("label-set")) expected = new MedicineBookmarks.Entry(state.getString("label-set"),
                id, state.getString("label-title"), state.getString("label-maker"), 0);
        }
        if (expected == null && getLastNonConfigurationInstance() instanceof MedicineBookmarks.Lookup)
            lookup = (MedicineBookmarks.Lookup) getLastNonConfigurationInstance();
        draw();
        load();
    }

    // A rotation during a fetch must not adopt a newer bookmark as its pre-request snapshot.
    @Override public Object onRetainNonConfigurationInstance() { return lookup; }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        if (scroll != null) state.putInt("scroll", Math.max(savedScroll, scroll.getScrollY()));
        if (expected != null) {
            state.putString("label-set", expected.set);
            state.putString("label-title", expected.title);
            state.putString("label-maker", expected.manufacturer);
        }
    }

    @Override protected void onDestroy() {
        worker.shutdownNow();
        super.onDestroy();
    }

    private void draw() {
        LinearLayout root = column();
        root.setBackgroundColor(theme.paper);
        LinearLayout masthead = column();
        masthead.setBackgroundColor(theme.mast);
        SpannableString brand = new SpannableString("◧ Nomadus");
        brand.setSpan(new ForegroundColorSpan(theme.mark), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        TextView wordmark = text(brand, 22, theme.brand);
        wordmark.setTypeface(Typeface.create(theme.brandFont, Typeface.NORMAL));
        wordmark.setContentDescription("Nomadus");
        wordmark.setGravity(Gravity.CENTER_VERTICAL);
        wordmark.setMinimumHeight(dp(62));
        wordmark.setPadding(dp(16), dp(6), dp(16), dp(6));
        LinearLayout toolbar = new LinearLayout(this);
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        toolbar.setPaddingRelative(0, 0, dp(12), 0);
        toolbar.addView(wordmark, new LinearLayout.LayoutParams(0, WRAP, 1));
        bookmark = new ImageButton(this);
        bookmark.setImageTintList(ColorStateList.valueOf(theme.brand));
        StateListDrawable outline = new StateListDrawable();
        outline.addState(new int[]{android.R.attr.state_focused}, border(theme.mast, theme.mark, 6, 2));
        outline.addState(new int[]{}, border(theme.mast, theme.mast, 6, 1));
        bookmark.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33ffffff), outline, null));
        bookmark.setOnClickListener(this::toggleBookmark);
        toolbar.addView(bookmark, dp(48), dp(48));
        masthead.addView(toolbar, MATCH, WRAP);
        if (theme == ReaderTheme.DAYLIGHT) rule(masthead, theme.seam, 1, 0);
        root.addView(masthead, MATCH, WRAP);

        Button back = button(fromSaved ? tr("Back to Saved") : getIntent().getBooleanExtra("situation", false)
            ? tr("Back to matching labels") : tr("Back to search results"), theme.ink, theme.paper, theme.paper);
        back.setTypeface(Typeface.DEFAULT);
        back.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        back.setPaddingRelative(dp(3), dp(5), dp(7), dp(5));
        back.setCompoundDrawablePadding(dp(9));
        back.setCompoundDrawablesRelative(icon(R.drawable.article_back, theme.ink, 18), null, null, null);
        back.setOnClickListener(v -> finish());
        LinearLayout.LayoutParams backPosition = new LinearLayout.LayoutParams(WRAP, WRAP);
        backPosition.setMargins(dp(16), dp(4), dp(16), 0);
        root.addView(back, backPosition);

        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        root.addView(scroll, new LinearLayout.LayoutParams(MATCH, 0, 1));
        content = column();
        content.setPadding(dp(16), dp(14), dp(16), dp(26));
        scroll.addView(content, new FrameLayout.LayoutParams(MATCH, WRAP));
        setContentView(root);
        installInsets(root, masthead);
    }

    private void refreshBookmark() {
        bookmark.setVisibility(View.GONE);
        marked = false;
        if (expected == null) return;
        try {
            savedEntry = bookmarks.find(expected.set);
            if (savedEntry != null && !savedEntry.row.equals(id)) return;
            marked = savedEntry != null;
        } catch (IOException failure) {
            Toast.makeText(this, tr("Couldn’t read Saved medicine labels."), Toast.LENGTH_SHORT).show();
            return;
        }
        if (!verified && !marked) return;
        bookmark.setImageResource(marked ? R.drawable.bookmark_filled : R.drawable.bookmark_outline);
        bookmark.setContentDescription(tr(marked ? "Remove bookmark" : "Save medicine label"));
        if (Build.VERSION.SDK_INT >= 30) bookmark.setStateDescription(marked ? tr("Bookmarked") : null);
        bookmark.setVisibility(View.VISIBLE);
    }

    private void toggleBookmark(View opener) {
        if (expected == null || (!marked && !verified)) return;
        if (marked) {
            MedicineBookmarks.Entry original = savedEntry;
            BookmarkRemoval.confirm(this, theme, opener, original.title + " · " + original.manufacturer, false, () -> {
                try {
                    int index = 0;
                    for (MedicineBookmarks.Entry row : bookmarks.read()) {
                        if (row.set.equals(original.set)) break;
                        index++;
                    }
                    int position = index;
                    bookmarks.change(original, position, false);
                    refreshBookmark();
                    if (!verified && problemMessage != null) showSavedProblem(problemMessage);
                    BookmarkRemoval.undo(this, theme, false, () -> {
                        bookmarks.change(original, position, true);
                        refreshBookmark();
                        if (!verified && problemMessage != null) showSavedProblem(problemMessage);
                    });
                } catch (IOException failure) {
                    Toast.makeText(this, tr("Couldn’t update Saved. Try again."), Toast.LENGTH_SHORT).show();
                }
            });
            return;
        }
        try {
            MedicineBookmarks.Entry entry = new MedicineBookmarks.Entry(expected.set, id, expected.title,
                expected.manufacturer, System.currentTimeMillis());
            bookmarks.change(entry, Integer.MAX_VALUE, true);
            BookmarkRemoval.clear(this);
            refreshBookmark();
        } catch (IOException failure) {
            Toast.makeText(this, tr("Couldn’t update Saved. Try again."), Toast.LENGTH_SHORT).show();
        }
    }

    private void load() {
        verified = false;
        refreshBookmark();
        content.removeAllViews();
        title(resultTitle);
        if (fromSaved && Build.VERSION.SDK_INT >= 37 && checkSelfPermission(android.Manifest.permission.ACCESS_LOCAL_NETWORK)
                != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            showSavedProblem("Allow local network access to open this library.");
            return;
        }
        // Only independent search details can relocate a saved set. Saved opens and
        // recreation of an already verified label must never move it back to an old row.
        if (expected == null && lookup == null) {
            try {
                lookup = bookmarks.new Lookup(id);
            } catch (IOException unavailable) {
                // A failed bookmark read must not block opening the original label.
            }
        }
        TextView loading = text(tr("Opening label…"), 16, theme.muted);
        loading.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        add(content, loading, 14);
        worker.execute(() -> {
            try {
                NomadMedicineLabel label = NomadMedicineLabel.read(server, id);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (label == null) showProblem(true);
                    else if (expected != null && !expected.matches(id, label.text("set_id")))
                        showSavedProblem("This library now returns a different label. Your saved label couldn’t be opened.");
                    else showLabel(label);
                });
            } catch (IOException unreadable) {
                runOnUiThread(() -> {
                    if (!isFinishing() && !isDestroyed()) showProblem(false);
                });
            }
        });
    }

    private String problemMessage;

    private void showSavedProblem(String message) {
        problemMessage = message;
        content.removeAllViews();
        title(expected.title);
        information(content, expected.manufacturer, theme.ink, 4);
        LinearLayout panel = column();
        int spine = theme == ReaderTheme.NIGHT ? theme.spine : theme.artDetail;
        LayerDrawable background = new LayerDrawable(new Drawable[]{
            border(spine, spine, 6, 1), border(theme.shelfTwo, theme.shelfTwo, 6, 1)
        });
        background.setLayerInsetRelative(1, dp(4), 0, 0, 0);
        panel.setBackground(background);
        panel.setPadding(dp(16), dp(16), dp(16), dp(16));
        panel.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        panel.addView(text(tr(message), 16, theme.ink), MATCH, WRAP);
        Button retry = button(tr("Try again"), theme.action, theme.shelfTwo, theme.action);
        retry.setOnClickListener(v -> load());
        LinearLayout actions = new LinearLayout(this);
        actions.addView(retry, WRAP, WRAP);
        if (marked) {
            Button remove = button(tr("Remove from Saved"), theme.action, theme.shelfTwo, theme.action);
            remove.setOnClickListener(this::toggleBookmark);
            int natural = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED);
            retry.measure(natural, natural);
            remove.measure(natural, natural);
            boolean stacked = retry.getMeasuredWidth() + remove.getMeasuredWidth() + dp(10)
                > dp(getResources().getConfiguration().screenWidthDp - 64);
            actions.setOrientation(stacked ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams position = new LinearLayout.LayoutParams(WRAP, WRAP);
            if (stacked) position.topMargin = dp(12);
            else position.setMarginStart(dp(10));
            actions.addView(remove, position);
        }
        add(panel, actions, 16);
        add(content, panel, 18);
    }

    private void showProblem(boolean missing) {
        if (expected != null) {
            showSavedProblem(missing ? "This library no longer has the selected label."
                : "Couldn’t reach this library. Reconnect and try again.");
            return;
        }
        content.removeAllViews();
        title(resultTitle);
        LinearLayout panel = column();
        LayerDrawable messageBackground = new LayerDrawable(new Drawable[]{
            border(theme.error, theme.error, 6, 1), border(theme.field, theme.seam, 6, 1)
        });
        messageBackground.setLayerInsetRelative(1, dp(4), 0, 0, 0);
        panel.setBackground(messageBackground);
        panel.setPadding(dp(14), dp(13), dp(14), dp(14));
        panel.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        add(panel, heading(missing ? tr("Label no longer available") : tr("Label couldn’t be read"), 19, theme.ink), 0);
        add(panel, text(missing ? tr("This library no longer has the selected label.")
            : tr("The library returned a response Nomadus couldn’t read."), 16, theme.ink), 6);
        if (!missing) {
            Button retry = button(tr("Try again"), theme.ink, theme.field, theme.edge);
            retry.setOnClickListener(v -> load());
            addControl(panel, retry, 13);
        }
        add(content, panel, 18);
    }

    private void showLabel(NomadMedicineLabel label) {
        content.removeAllViews();
        String brand = label.text("brand_name");
        String generic = label.text("generic_name");
        String name = !brand.isEmpty() ? brand : !generic.isEmpty() ? generic : resultTitle;
        if (name == null || name.trim().isEmpty()) name = tr("Medicine label");
        title(name);
        if (!brand.isEmpty()) information(content, generic, theme.muted, 5);
        String manufacturer = label.text("manufacturer");
        information(content, manufacturer, theme.ink, 8);
        String set = label.text("set_id");
        if (!set.isEmpty() && set.length() <= 64 && set.equals(set.trim())) {
            expected = new MedicineBookmarks.Entry(set, id, name, manufacturer, 0);
            verified = true;
            if (lookup != null) {
                try {
                    lookup.verified(expected);
                } catch (IOException failure) {
                    Toast.makeText(this, tr("Couldn’t update Saved. Try again."), Toast.LENGTH_SHORT).show();
                }
                lookup = null;
            }
            refreshBookmark();
        }
        if (getIntent().getBooleanExtra(RETURN_MANUFACTURER, false)) {
            setResult(RESULT_OK, new Intent().putExtra(RESULT_LABEL_ID, id).putExtra(RESULT_MANUFACTURER, manufacturer));
        }
        metadata(content, tr("Product NDC"), label.text("product_ndc"), 8);
        metadata(content, tr("Label date"), label.text("source_updated_at"), 3);
        metadata(content, tr("Route"), label.text("route"), 3);
        metadata(content, tr("Product type"), label.text("product_type"), 3);

        boolean boxed = !label.text(NomadMedicineLabel.Section.BOXED_WARNING.key).isEmpty();
        Button jump = null;
        if (boxed || !label.text(NomadMedicineLabel.Section.WARNINGS.key).isEmpty()) {
            jump = button(boxed ? tr("Read boxed warning") : tr("Read warnings"), theme.error, theme.field, theme.error);
            addWarningIcon(jump);
            addControl(content, jump, 19);
        }
        boolean anySection = false;
        for (NomadMedicineLabel.Section section : NomadMedicineLabel.Section.values()) {
            String copy = label.text(section.key);
            if (copy.isEmpty()) continue;
            anySection = true;
            TextView sectionHeading = drawSection(section, copy);
            if (jump != null && (boxed ? section == NomadMedicineLabel.Section.BOXED_WARNING
                : section == NomadMedicineLabel.Section.WARNINGS)) {
                jump.setOnClickListener(v -> jumpTo(sectionHeading));
            }
        }
        if (!anySection) information(content, tr("The source label has no text sections."), theme.muted, 19);
        showSource(label);
        if (savedScroll != 0) {
            int position = savedScroll;
            savedScroll = 0;
            scroll.post(() -> scroll.scrollTo(0, position));
        }
    }

    private TextView drawSection(NomadMedicineLabel.Section section, String copy) {
        rule(content, section.warning() ? theme.error : theme.seam, section.warning() ? 2 : 1, 16);
        TextView sectionHeading = heading(tr(section.title), 20, section.warning() ? theme.error : theme.ink);
        if (section.warning()) addWarningIcon(sectionHeading);
        add(content, sectionHeading, 12);
        if (!section.warning()) {
            add(content, text(copy, 16, theme.ink), 7);
            return sectionHeading;
        }
        boolean first = true;
        for (NomadMedicineLabel.Block block : NomadMedicineLabel.warningBlocks(section, copy)) {
            switch (block.kind) {
                case CAPTION:
                    TextView caption = text(block.text, 16, theme.ink);
                    caption.setTypeface(Typeface.DEFAULT_BOLD);
                    if (Build.VERSION.SDK_INT >= 28) caption.setAccessibilityHeading(true);
                    add(content, caption, first ? 13 : 10);
                    break;
                case BULLET:
                    addBullet(block);
                    break;
                case PARAGRAPH:
                    add(content, text(block.text, 16, theme.ink), first ? 13 : 7);
                    break;
            }
            first = false;
        }
        return sectionHeading;
    }

    private void addBullet(NomadMedicineLabel.Block block) {
        LinearLayout line = new LinearLayout(this);
        TextView marker = text(block.marker, 12, theme.ink);
        marker.setPaddingRelative(0, dp(3), dp(5), 0);
        marker.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        line.addView(marker, WRAP, WRAP);
        line.addView(text(block.text, 16, theme.ink), new LinearLayout.LayoutParams(0, WRAP, 1));
        add(content, line, 7);
    }

    private void jumpTo(TextView heading) {
        heading.setFocusableInTouchMode(true);
        heading.requestFocus();
        AccessibilityManager services = getSystemService(AccessibilityManager.class);
        if (services != null && services.isTouchExplorationEnabled()) {
            heading.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null);
        }
        scroll.scrollTo(0, Math.max(0, heading.getTop() - dp(28)));
    }

    private void showSource(NomadMedicineLabel label) {
        rule(content, theme.seam, 1, 18);
        add(content, heading(tr("Source"), 20, theme.ink), 12);
        information(content, tr("U.S. Food & Drug Administration drug labeling via openFDA"), theme.muted, 7);
        metadata(content, tr("Label set ID"), label.text("set_id"), 8);
        metadata(content, tr("SPL ID"), label.text("spl_id"), 3);
        metadata(content, tr("Version"), label.version(), 3);
        String refreshed = label.text("ingested_at");
        if (refreshed.length() >= 10 && refreshed.charAt(4) == '-' && refreshed.charAt(7) == '-') {
            refreshed = refreshed.substring(0, 10);
        }
        metadata(content, tr("Last refreshed by NOMAD"), refreshed, 3);
    }

    private void title(String title) {
        add(content, heading(title == null || title.isEmpty() ? tr("Medicine label") : title, 28, theme.ink), 0);
    }

    private void information(LinearLayout parent, String copy, int color, int margin) {
        if (!copy.isEmpty()) add(parent, text(copy, 16, color), margin);
    }

    private void metadata(LinearLayout parent, String name, String value, int margin) {
        if (value.isEmpty()) return;
        SpannableStringBuilder line = new SpannableStringBuilder(name);
        line.setSpan(new StyleSpan(Typeface.BOLD), 0, line.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        line.append(' ').append(value);
        add(parent, text(line, 16, theme.ink), margin);
    }

    private void addWarningIcon(TextView view) {
        view.setCompoundDrawablesRelative(icon(R.drawable.medicine_warning, theme.error, 18), null, null, null);
        view.setCompoundDrawablePadding(dp(8));
    }

    private Drawable icon(int resource, int color, int size) {
        Drawable icon = getDrawable(resource).mutate();
        icon.setTint(color);
        icon.setBounds(0, 0, dp(size), dp(size));
        return icon;
    }

    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private void add(LinearLayout parent, View child, int margin) {
        LinearLayout.LayoutParams position = new LinearLayout.LayoutParams(MATCH, WRAP);
        position.topMargin = dp(margin);
        parent.addView(child, position);
    }

    private void addControl(LinearLayout parent, Button button, int margin) {
        LinearLayout.LayoutParams position = new LinearLayout.LayoutParams(WRAP, WRAP);
        position.topMargin = dp(margin);
        parent.addView(button, position);
    }

    private void rule(LinearLayout parent, int color, int thickness, int margin) {
        View rule = new View(this);
        rule.setBackgroundColor(color);
        LinearLayout.LayoutParams position = new LinearLayout.LayoutParams(MATCH, dp(thickness));
        position.topMargin = dp(margin);
        parent.addView(rule, position);
    }

    private TextView heading(String label, int size, int color) {
        TextView view = text(label, size, color);
        view.setTypeface(Typeface.create(theme.titleFont, Typeface.NORMAL));
        if (Build.VERSION.SDK_INT >= 28) view.setAccessibilityHeading(true);
        return view;
    }

    private TextView text(CharSequence label, int size, int color) {
        TextView view = new TextView(this);
        view.setText(label);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setIncludeFontPadding(false);
        view.setLineSpacing(dp(2), 1.15f);
        return view;
    }

    private Button button(String label, int color, int fill, int stroke) {
        Button button = new Button(this);
        button.setStateListAnimator(null);
        button.setElevation(0f);
        button.setText(label);
        button.setAllCaps(false);
        button.setTextSize(16);
        button.setTextColor(color);
        button.setTypeface(Typeface.DEFAULT_BOLD);
        button.setMinimumHeight(dp(48));
        button.setMinHeight(dp(48));
        button.setPadding(dp(12), dp(8), dp(12), dp(8));
        StateListDrawable outline = new StateListDrawable();
        outline.addState(new int[]{android.R.attr.state_focused}, border(fill, theme.focus, theme.controlRadius, 3));
        outline.addState(new int[]{}, border(fill, stroke, theme.controlRadius, 1));
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(0x22000000), outline, null));
        return button;
    }

    private GradientDrawable border(int fill, int stroke, int radius, int thickness) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(fill);
        shape.setCornerRadius(dp(radius));
        shape.setStroke(dp(thickness), stroke);
        return shape;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void installInsets(LinearLayout root, LinearLayout masthead) {
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            root.setOnApplyWindowInsetsListener((view, insets) -> {
                android.graphics.Insets edges = insets.getInsets(
                    WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                root.setPadding(edges.left, 0, edges.right, edges.bottom);
                masthead.setPadding(0, edges.top, 0, 0);
                return WindowInsets.CONSUMED;
            });
            getWindow().setStatusBarColor(Color.TRANSPARENT);
            getWindow().setNavigationBarColor(Color.TRANSPARENT);
            getWindow().setNavigationBarContrastEnforced(false);
            WindowInsetsController controller = getWindow().getInsetsController();
            if (controller != null) {
                int style = (theme == ReaderTheme.DAYLIGHT ? WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS : 0)
                    | (theme != ReaderTheme.NIGHT ? WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS : 0);
                controller.setSystemBarsAppearance(style,
                    WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS);
            }
            root.requestApplyInsets();
        } else {
            getWindow().setStatusBarColor(theme.mast);
            getWindow().setNavigationBarColor(theme.paper);
            getWindow().getDecorView().setSystemUiVisibility(
                (theme == ReaderTheme.DAYLIGHT ? View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR : 0)
                    | (theme != ReaderTheme.NIGHT ? View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR : 0));
        }
    }
}
