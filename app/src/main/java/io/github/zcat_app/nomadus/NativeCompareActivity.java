package io.github.zcat_app.nomadus;

import static io.github.zcat_app.nomadus.MedicineBrowseViews.MATCH;
import static io.github.zcat_app.nomadus.MedicineBrowseViews.WRAP;
import static io.github.zcat_app.nomadus.ReaderText.tr;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.accessibility.AccessibilityManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.IOException;
import java.net.URI;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import io.github.zcat_app.nomadus.MedicineComparison.Label;
import io.github.zcat_app.nomadus.MedicineComparison.Topic;

/** A pair belongs to this comparison only. An edit does not affect the other selection. */
public final class NativeCompareActivity extends ReaderActivity {
    private static final int PICK = 1;
    private static final String NOTICE = "Compare published label information. This does not check whether the medicines are safe to take together.";
    private final ExecutorService reads = Executors.newSingleThreadExecutor();
    private Future<?> request;
    private int generation;
    private URI server;
    private ReaderTheme theme;
    private MedicineBrowseViews views;
    private String[] ids = new String[2], names = new String[2], makers = new String[2];
    private String[] brands = new String[2], generics = new String[2], sets = new String[2];
    private boolean overviewRestored;
    private Label[] loaded;
    private boolean failed;
    private int selecting = -1, overviewY;
    private String returnTo;
    private ComparisonReader reader;
    private Bundle reading;

    static String prompt(int slot) {
        return slot == 0 ? tr("Choose a medicine") : tr("Choose another medicine");
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        server = URI.create(getIntent().getStringExtra("server"));
        theme = ReaderTheme.fromLabel(getIntent().getStringExtra("theme"));
        if (state != null) {
            ids = state.getStringArray("ids");
            names = state.getStringArray("names");
            makers = state.getStringArray("makers");
            brands = state.getStringArray("brands");
            generics = state.getStringArray("generics");
            sets = state.getStringArray("sets");
            selecting = state.getInt("selecting", -1);
            overviewY = state.getInt("overview");
            returnTo = state.getString("focus");
            failed = state.getBoolean("failed");
            reading = state.getBundle("reading");
            loaded = (Label[]) getLastNonConfigurationInstance();
        }
        if (Build.VERSION.SDK_INT >= 33)
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(0, this::onBackPressed);
        if (loaded == null && !failed && (ids[0] != null || ids[1] != null)) fetch();
        else show();
    }

    @Override public Object onRetainNonConfigurationInstance() {
        // Keep large label fields out of Binder. Process restoration revalidates the IDs on NOMAD.
        return loaded;
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        if (reader != null) reading = reader.save();
        else if (selecting < 0) remember();
        state.putStringArray("ids", ids.clone());
        state.putStringArray("names", names.clone());
        state.putStringArray("makers", makers.clone());
        state.putStringArray("brands", brands.clone());
        state.putStringArray("generics", generics.clone());
        state.putStringArray("sets", sets.clone());
        state.putInt("selecting", selecting);
        state.putInt("overview", overviewY);
        state.putString("focus", returnTo);
        state.putBoolean("failed", failed);
        state.putBundle("reading", reading);
    }

    @Override protected void onDestroy() {
        generation++;
        reads.shutdownNow();
        super.onDestroy();
    }

    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getKeyCode() != KeyEvent.KEYCODE_ESCAPE) return super.dispatchKeyEvent(event);
        if (event.getAction() == KeyEvent.ACTION_UP && !event.isCanceled()) onBackPressed();
        return true;
    }

    @Override public void onBackPressed() {
        if (reader == null) {
            finish();
        } else if (!reader.showBoth()) {
            reading = null;
            reader = null;
            show();
        }
    }

    private void remember() {
        if (views == null || !MedicineComparison.canRememberOverview(
                ids[0] != null && ids[1] != null, loaded != null, overviewRestored)) return;
        overviewY = views.scroll.getScrollY();
        View current = getCurrentFocus();
        if (current != null && current.getTag() instanceof String) returnTo = (String) current.getTag();
    }

    private void pick(int slot) {
        if (selecting >= 0) return;
        remember();
        returnTo = "slot" + slot;
        selecting = slot;
        startActivityForResult(NativeMedicinesActivity.intent(this, server, theme)
            .putExtra("picker", slot).putExtra("excluded", ids[1 - slot]), PICK);
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent result) {
        super.onActivityResult(requestCode, resultCode, result);
        if (requestCode != PICK || selecting < 0) return;
        int slot = selecting;
        selecting = -1;
        String id = result == null ? null : result.getStringExtra("id");
        if (resultCode != RESULT_OK || !NomadMedicineLabel.validId(id) || id.equals(ids[1 - slot])) {
            restoreOverview();
            return;
        }
        ids[slot] = id;
        names[slot] = result.getStringExtra("name");
        makers[slot] = result.getStringExtra("manufacturer");
        brands[slot] = result.getStringExtra("brand");
        generics[slot] = result.getStringExtra("generic");
        sets[slot] = result.getStringExtra("set");
        reading = null;
        fetch();
    }

    private void fetch() {
        int token = ++generation;
        if (request != null) request.cancel(true);
        loaded = null;
        failed = false;
        String[] selected = ids.clone(), manufacturers = makers.clone(), setIds = sets.clone();
        String[] selectedBrands = brands.clone(), selectedGenerics = generics.clone();
        show();
        request = reads.submit(() -> {
            Label[] pair = new Label[2];
            try {
                for (int i = 0; i < pair.length; i++) {
                    if (Thread.currentThread().isInterrupted()) return;
                    if (selected[i] == null) continue;
                    pair[i] = NomadComparison.read(server, selected[i], selectedBrands[i],
                        selectedGenerics[i], manufacturers[i], setIds[i]);
                    // Pin the first verified set even if the second detail or interactions fails.
                    int slot = i;
                    String setId = pair[i].value("set_id");
                    runOnUiThread(() -> {
                        if (generation == token) sets[slot] = setId;
                    });
                }
                if (pair[0] != null && pair[1] != null) NomadComparison.verify(server, pair[0], pair[1]);
                runOnUiThread(() -> complete(token, pair));
            } catch (IOException | SecurityException | NumberFormatException unavailable) {
                runOnUiThread(() -> complete(token, null));
            }
        });
    }

    private void complete(int token, Label[] pair) {
        if (generation != token || isDestroyed() || isFinishing()) return;
        if (selecting < 0 && views.scroll.isLaidOut()) remember();
        request = null;
        loaded = pair;
        failed = pair == null;
        if (pair != null) for (int i = 0; i < 2; i++) {
            if (pair[i] == null) continue;
            if (!pair[i].name().isEmpty()) names[i] = pair[i].name();
            makers[i] = pair[i].value("manufacturer");
        }
        show();
    }

    private void show() {
        overviewRestored = false;
        views = new MedicineBrowseViews(this, theme, tr("Back to Medicines"), this::onBackPressed);
        if (reading != null && loaded != null && loaded[0] != null && loaded[1] != null) {
            reader = new ComparisonReader(this, views, theme, loaded, reading);
            return;
        }
        LinearLayout page = views.content;
        TextView heading = views.heading(tr("Compare medicines"), 28);
        heading.setFocusableInTouchMode(true);
        page.addView(heading, MATCH, WRAP);
        LinearLayout note = new LinearLayout(this);
        note.setBackground(views.border(theme.shelfThree, theme.seam, 11, 1));
        note.setPadding(dp(14), dp(13), dp(14), dp(13));
        TextView info = views.text("i", 15, theme.muted);
        info.setTypeface(Typeface.DEFAULT_BOLD);
        info.setGravity(Gravity.CENTER);
        info.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        info.setBackground(views.border(Color.TRANSPARENT, theme.muted, 12, 1));
        note.addView(info, dp(20), dp(20));
        TextView notice = views.text(tr(NOTICE), 15, theme.ink);
        LinearLayout.LayoutParams copy = new LinearLayout.LayoutParams(0, WRAP, 1);
        copy.setMarginStart(dp(11));
        note.addView(notice, copy);
        views.add(page, note, 12, MATCH);
        for (int i = 0; i < 2; i++) views.add(page, slot(i), i == 0 ? 16 : 9, MATCH);
        if (failed || (loaded == null && (ids[0] != null || ids[1] != null))) {
            TextView status = views.text(failed ? tr("Could not load the label text.") : tr("Loading…"), 16, theme.ink);
            status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            views.add(page, status, 19, MATCH);
            if (failed) {
                Button retry = views.control(tr("Try again"), false);
                retry.setTag("retry");
                retry.setOnClickListener(v -> {
                    returnTo = "slot0";
                    fetch();
                });
                views.add(page, retry, 8, WRAP);
            }
        } else if (loaded != null && loaded[0] != null && loaded[1] != null) {
            views.add(page, views.heading(tr("Compare by topic"), 19), 19, MATCH);
            for (Topic topic : Topic.values()) {
                Button link = views.control(tr(topic.title), false);
                link.setTag(topic.name());
                link.setMinHeight(dp(52));
                link.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
                link.setPadding(dp(15), dp(12), dp(15), dp(12));
                link.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, R.drawable.settings_forward, 0);
                link.setCompoundDrawableTintList(ColorStateList.valueOf(theme.ink));
                link.setCompoundDrawablePadding(dp(12));
                link.setOnClickListener(v -> {
                    remember();
                    returnTo = topic.name();
                    reading = new Bundle();
                    reading.putString("topic", topic.name());
                    reader = new ComparisonReader(this, views, theme, loaded, reading);
                });
                views.add(page, link, topic == Topic.DETAILS ? 12 : 9, MATCH);
            }
        }
        setContentView(views);
        views.installInsets(getWindow());
        views.requestApplyInsets();
        heading.requestFocus();
        restoreOverview();
    }

    private void restoreOverview() {
        MedicineBrowseViews page = views;
        page.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override public boolean onPreDraw() {
                page.getViewTreeObserver().removeOnPreDrawListener(this);
                if (views != page || reader != null) return true;
                View target = returnTo == null ? null : page.findViewWithTag(returnTo);
                if (target != null) {
                    if (getSystemService(AccessibilityManager.class).isTouchExplorationEnabled())
                        target.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null);
                    else if (target instanceof PickerRow) {
                        target.setFocusableInTouchMode(true);
                        target.requestFocus();
                    }
                    else target.requestFocusFromTouch();
                }
                page.scroll.scrollTo(0, overviewY);
                overviewRestored = true;
                return true;
            }
        });
        page.invalidate();
    }

    // Keep the return point for directional navigation, but only draw its ring in keyboard mode.
    private final class PickerRow extends LinearLayout implements ViewTreeObserver.OnTouchModeChangeListener {
        PickerRow() { super(NativeCompareActivity.this); }

        @Override protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            getViewTreeObserver().addOnTouchModeChangeListener(this);
        }

        @Override protected void onDetachedFromWindow() {
            getViewTreeObserver().removeOnTouchModeChangeListener(this);
            super.onDetachedFromWindow();
        }

        @Override public void onTouchModeChanged(boolean touch) { refreshDrawableState(); }

        @Override protected int[] onCreateDrawableState(int extraSpace) {
            int[] state = super.onCreateDrawableState(extraSpace);
            if (!isInTouchMode() || !isFocused()) return state;
            int[] touch = state.clone();
            for (int i = 0; i < touch.length; i++) {
                if (touch[i] == android.R.attr.state_focused) {
                    System.arraycopy(touch, i + 1, touch, i, touch.length - i - 1);
                    touch[touch.length - 1] = 0;
                    break;
                }
            }
            return touch;
        }
    }

    private LinearLayout slot(int slot) {
        boolean narrow = getResources().getConfiguration().screenWidthDp - 32
            <= 336 * getResources().getConfiguration().fontScale;
        boolean chosen = ids[slot] != null;
        LinearLayout row = new PickerRow();
        row.setTag("slot" + slot);
        row.setFocusable(true);
        row.setOnFocusChangeListener((view, focused) -> {
            if (!focused) view.setFocusableInTouchMode(false);
        });
        row.setMinimumHeight(dp(77));
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(10), dp(12), dp(10));
        row.setBackground(views.spineBackground(slot == 0 ? theme.shelfOne : theme.shelfTwo,
            slot == 0 ? theme.art : theme.spine, true));
        if (!narrow) {
            LinearLayout.LayoutParams icon = new LinearLayout.LayoutParams(dp(42), dp(42));
            icon.setMarginEnd(dp(10));
            row.addView(views.pill(), icon);
        }
        LinearLayout copy = views.column();
        copy.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        row.addView(copy, new LinearLayout.LayoutParams(0, WRAP, 1));
        if (chosen) {
            copy.addView(views.heading(names[slot], 18), MATCH, WRAP);
            if (!makers[slot].isEmpty()) views.add(copy, views.text(makers[slot], 14, theme.muted), 4, MATCH);
        } else {
            TextView title = views.text(prompt(slot), 16, theme.action);
            title.setTypeface(Typeface.DEFAULT_BOLD);
            copy.addView(title, MATCH, WRAP);
        }
        TextView action = views.text(chosen ? tr("Change") : "›", chosen ? 14 : 22, theme.action);
        action.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        action.setTypeface(Typeface.DEFAULT_BOLD);
        if (chosen && narrow) views.add(copy, action, 10, MATCH);
        else {
            LinearLayout.LayoutParams end = new LinearLayout.LayoutParams(WRAP, WRAP);
            end.setMarginStart(dp(10));
            row.addView(action, end);
        }
        row.setContentDescription(chosen ? ReaderText.format("%1$s, %2$s, Change", names[slot], makers[slot]) : prompt(slot));
        row.setOnClickListener(v -> pick(slot));
        return row;
    }

    private int dp(int size) { return views.dp(size); }
}
