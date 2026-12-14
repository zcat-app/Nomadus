package io.github.zcat_app.nomadus;

import static io.github.zcat_app.nomadus.ReaderText.tr;

import android.app.Activity;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RotateDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.accessibility.AccessibilityManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.IOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** A read-only view of the FAQ on the connected NOMAD server. */
public final class ReaderHelpActivity extends ReaderActivity {
    static final int REQUEST = 10;
    private static final int MATCH = -1, WRAP = -2;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private ReaderTheme theme;
    private ScrollView scroll;
    private LinearLayout questions;
    private TextView heading, status;
    private Button retry;
    private ArrayList<FaqPage.Question> entries;
    private int expanded;
    private boolean failed, retrying;

    static void open(Activity caller, URI server, String origin) {
        Intent help = new Intent(caller, ReaderHelpActivity.class)
            .putExtra("server", server.toString()).putExtra("origin", origin);
        caller.startActivityForResult(help, REQUEST);
    }

    @SuppressWarnings("unchecked")
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        theme = ReaderTheme.fromLabel(getSharedPreferences("reader", MODE_PRIVATE).getString("theme", "Original"));
        if (state != null) {
            entries = (ArrayList<FaqPage.Question>) state.getSerializable("entries");
            expanded = state.getInt("expanded");
            failed = state.getBoolean("failed");
            retrying = state.getBoolean("retrying");
        }
        draw();
        if (entries != null) showQuestions();
        else if (failed) showFailure();
        else load();
        scroll.post(() -> {
            if (isFinishing() || isDestroyed()) return;
            String key = state == null ? null : state.getString("focus");
            View target = key == null ? null : getWindow().getDecorView().findViewWithTag(key);
            if (target != null && target.isShown()) focus(target);
            else if (touchExploration()) focus(heading);
            if (state != null) scroll.scrollTo(0, state.getInt("scroll"));
        });
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putSerializable("entries", entries);
        state.putInt("expanded", expanded);
        state.putBoolean("failed", failed);
        state.putBoolean("retrying", retrying);
        state.putInt("scroll", scroll.getScrollY());
        View current = getCurrentFocus();
        if (current != null && current.getTag() instanceof String) state.putString("focus", (String) current.getTag());
    }

    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getKeyCode() != KeyEvent.KEYCODE_ESCAPE) return super.dispatchKeyEvent(event);
        if (event.getAction() == KeyEvent.ACTION_UP && !event.isCanceled()) finish();
        return true;
    }

    @Override protected void onDestroy() {
        worker.shutdownNow();
        super.onDestroy();
    }

    private void load() {
        failed = false;
        retry.setVisibility(View.GONE);
        status.setText(tr("Loading…"));
        URI url = NomadAddress.endpoint(URI.create(getIntent().getStringExtra("server")), FaqPage.PATH);
        worker.execute(() -> {
            try {
                FaqPage.Question[] result = FaqPage.parse(NomadLibrary.read(url, null, FaqPage.LIMIT));
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    entries = new ArrayList<>(Arrays.asList(result));
                    showQuestions();
                });
            } catch (IOException | SecurityException unavailable) {
                runOnUiThread(() -> {
                    if (!isFinishing() && !isDestroyed()) showFailure();
                });
            }
        });
    }

    private void showFailure() {
        failed = true;
        status.setText(tr("Could not load Help. Check your connection to NOMAD."));
        retry.setVisibility(View.VISIBLE);
        if (retrying) retry.post(() -> focus(retry));
        retrying = false;
    }

    private void showQuestions() {
        retry.setVisibility(View.GONE);
        status.setVisibility(View.GONE);
        for (int i = 0; i < entries.size(); i++) panel(entries.get(i), i);
        if (retrying) questions.post(() -> focus(questions.findViewWithTag("q0")));
        retrying = false;
    }

    private void draw() {
        LinearLayout root = column();
        root.setBackgroundColor(theme.paper);
        LinearLayout header = column();
        header.setBackgroundColor(theme.mast);
        String origin = getIntent().getStringExtra("origin");
        Button back = control(tr(origin), theme.brand, theme.mast, theme.mast, theme.mark);
        back.setTag("back");
        back.setContentDescription(ReaderText.backToScreen(origin));
        back.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.article_back, 0, 0, 0);
        back.setCompoundDrawableTintList(ColorStateList.valueOf(theme.brand));
        back.setCompoundDrawablePadding(dp(6));
        back.setMinHeight(dp(60));
        back.setOnClickListener(v -> finish());
        header.addView(back, MATCH, WRAP);
        if (theme == ReaderTheme.DAYLIGHT) {
            View edge = new View(this);
            edge.setBackgroundColor(theme.seam);
            header.addView(edge, MATCH, dp(1));
        }
        root.addView(header, MATCH, WRAP);
        scroll = new ScrollView(this);
        scroll.setFocusable(false);
        root.addView(scroll, new LinearLayout.LayoutParams(MATCH, 0, 1));
        LinearLayout page = column();
        int width = Math.min(608, getResources().getConfiguration().screenWidthDp);
        int side = dp(width <= 350 ? 12 : 16);
        page.setPadding(side, dp(16), side, dp(24));
        scroll.addView(page, new FrameLayout.LayoutParams(MATCH, WRAP));
        scroll.addOnLayoutChangeListener((view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            int margin = Math.max(0, (right - left - dp(608)) / 2);
            if (view.getPaddingLeft() != margin) view.setPadding(margin, 0, margin, 0);
        });
        heading = label(tr("Help"), 26, theme.ink);
        heading.setTypeface(Typeface.create(theme.titleFont, Typeface.NORMAL));
        if (Build.VERSION.SDK_INT >= 28) heading.setAccessibilityHeading(true);
        add(page, heading, 0);
        TextView source = label("NOMAD · " + FaqPage.TITLE, 14, theme.muted);
        source.setTextLocale(Locale.ENGLISH);
        add(page, source, 8);
        questions = column();
        add(page, questions, 20);
        status = label("", 16, theme.ink);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        add(page, status, 0);
        retry = control(tr("Try again"), theme.ink, theme.field, theme.edge, theme.focus);
        retry.setTag("retry");
        retry.setOnClickListener(v -> {
            retrying = true;
            load();
        });
        add(page, retry, 0);
        TextView warning = label(tr(DownloadViews.WARNING), 15, theme.ink);
        warning.setLineSpacing(0, 1.15f);
        add(page, warning, 18);
        setContentView(root);
        readerBars(root, header, theme);
    }

    private void panel(FaqPage.Question entry, int index) {
        LinearLayout panel = column();
        panel.setBackground(shape(theme.field, theme.edge, 1));
        panel.setPadding(dp(1), dp(1), dp(1), dp(1));
        add(questions, panel, index == 0 ? 0 : 10);
        Button question = control(entry.title, theme.ink, Color.TRANSPARENT, Color.TRANSPARENT, theme.focus);
        question.setTextLocale(Locale.ENGLISH);
        question.setTag("q" + index);
        question.setCompoundDrawablePadding(dp(14));
        add(panel, question, 0);
        LinearLayout answer = column();
        answer.setPadding(dp(12), 0, dp(12), dp(14));
        View divider = new View(this);
        divider.setBackgroundColor(Color.argb(140, Color.red(theme.edge), Color.green(theme.edge), Color.blue(theme.edge)));
        answer.addView(divider, MATCH, dp(1));
        add(answer, body(entry.paragraph), 12);
        for (int i = 0; i < entry.bullets.size(); i++) {
            LinearLayout row = new LinearLayout(this);
            TextView dot = body("•");
            dot.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            dot.setGravity(Gravity.CENTER_HORIZONTAL);
            row.addView(dot, Math.round(dot.getTextSize() * 1.3f), WRAP);
            row.addView(body(entry.bullets.get(i)), new LinearLayout.LayoutParams(0, WRAP, 1));
            add(answer, row, i == 0 ? 8 : 5);
        }
        add(panel, answer, 0);
        int bit = 1 << index;
        question.setOnClickListener(v -> {
            expanded ^= bit;
            update(question, answer, (expanded & bit) != 0);
        });
        update(question, answer, (expanded & bit) != 0);
    }

    private void update(Button question, LinearLayout answer, boolean open) {
        answer.setVisibility(open ? View.VISIBLE : View.GONE);
        RotateDrawable marker = new RotateDrawable();
        marker.setDrawable(getDrawable(R.drawable.settings_expand).mutate());
        marker.setTint(theme.ink);
        marker.setFromDegrees(0);
        marker.setToDegrees(180);
        marker.setBounds(0, 0, dp(18), dp(18));
        marker.setLevel(open ? 10000 : 0);
        question.setCompoundDrawablesRelative(null, null, marker, null);
        String state = open ? tr("Expanded") : tr("Collapsed");
        if (Build.VERSION.SDK_INT >= 30) question.setStateDescription(state);
        else question.setContentDescription(ReaderText.format("%1$s, %2$s", question.getText(), state));
    }

    private TextView body(String text) {
        TextView line = label(text, 16, theme.ink);
        line.setTextLocale(Locale.ENGLISH);
        line.setLineSpacing(0, 1.28f);
        return line;
    }

    private Button control(String text, int ink, int fill, int edge, int focus) {
        Button button = new Button(this);
        button.setAllCaps(false);
        button.setText(text);
        button.setTextSize(16);
        button.setTextColor(ink);
        button.setMinHeight(dp(48));
        button.setIncludeFontPadding(false);
        button.setTypeface(Build.VERSION.SDK_INT >= 28
            ? Typeface.create(Typeface.DEFAULT, 600, false) : Typeface.DEFAULT_BOLD);
        button.setLetterSpacing(0);
        button.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        button.setStateListAnimator(null);
        StateListDrawable background = new StateListDrawable();
        background.addState(new int[]{android.R.attr.state_focused}, shape(fill, focus, 2));
        background.addState(new int[]{}, shape(fill, edge, 1));
        button.setBackground(background);
        button.setPadding(dp(12), dp(12), dp(12), dp(12));
        return button;
    }

    private GradientDrawable shape(int fill, int stroke, int width) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(fill);
        shape.setCornerRadius(dp(8));
        shape.setStroke(dp(width), stroke);
        return shape;
    }

    private TextView label(String text, int size, int color) {
        TextView label = new TextView(this);
        label.setText(text);
        label.setTextSize(size);
        label.setTextColor(color);
        label.setIncludeFontPadding(false);
        return label;
    }

    private boolean touchExploration() {
        return getSystemService(AccessibilityManager.class).isTouchExplorationEnabled();
    }

    private void focus(View view) {
        if (!view.isAttachedToWindow()) return;
        if (touchExploration()) view.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null);
        else view.requestFocusFromTouch();
    }

    private LinearLayout column() {
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        return column;
    }

    private void add(LinearLayout parent, View child, int margin) {
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(MATCH, WRAP);
        size.topMargin = dp(margin);
        parent.addView(child, size);
    }

    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
}
