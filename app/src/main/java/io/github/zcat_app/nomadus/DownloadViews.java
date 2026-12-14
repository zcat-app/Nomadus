package io.github.zcat_app.nomadus;

import static io.github.zcat_app.nomadus.ReaderText.tr;

import android.app.Activity;
import android.app.Dialog;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.accessibility.AccessibilityManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

/** Download dialogs use the reader palette even when Android uses a different system theme. */
final class DownloadViews {
    static final String WARNING = "Uninstalling Nomadus deletes articles and videos downloaded in this app.";
    private static final int MATCH = -1, WRAP = -2;
    private final Activity host;
    private final ReaderTheme theme;
    final Dialog dialog;
    final LinearLayout content;

    DownloadViews(Activity host, ReaderTheme theme, View opener, String heading) {
        this.host = host;
        this.theme = theme;
        dialog = new Dialog(host);
        dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        dialog.setTitle(heading);
        ScrollView scroll = new ScrollView(host);
        content = column();
        content.setPadding(dp(20), dp(20), dp(20), dp(20));
        scroll.addView(content, MATCH, WRAP);
        scroll.setBackground(shape(theme.field, 15, false));
        dialog.setContentView(scroll);
        dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        dialog.getWindow().setDimAmount(.42f);
        dialog.setOnDismissListener(ignored -> {
            if (opener == null || !opener.isAttachedToWindow()) return;
            if (host.getSystemService(AccessibilityManager.class).isTouchExplorationEnabled())
                opener.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null);
            else if (!opener.isInTouchMode()) opener.requestFocus();
        });
        TextView title = text(heading, 23, theme.ink);
        title.setTypeface(Typeface.create(theme.titleFont, Typeface.NORMAL));
        if (android.os.Build.VERSION.SDK_INT >= 28) title.setAccessibilityHeading(true);
        add(content, title, 0);
    }

    int dp(int value) { return Math.round(host.getResources().getDisplayMetrics().density * value); }

    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(host);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    TextView text(String value, int size, int color) {
        TextView label = new TextView(host);
        label.setText(value);
        label.setTextSize(size);
        label.setTextColor(color);
        label.setLineSpacing(0, 1.15f);
        return label;
    }

    void add(LinearLayout parent, View child, int margin) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH, WRAP);
        lp.topMargin = dp(margin);
        parent.addView(child, lp);
    }

    GradientDrawable shape(int color, int radius, boolean stroke) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(radius));
        if (stroke) shape.setStroke(dp(1), theme.edge);
        return shape;
    }

    Button button(String label, boolean primary) {
        Button button = new Button(host, null, android.R.attr.borderlessButtonStyle);
        button.setText(label);
        button.setAllCaps(false);
        button.setTextSize(16);
        button.setTypeface(Typeface.DEFAULT_BOLD);
        button.setTextColor(primary ? theme.onAction : theme.action);
        button.setMinHeight(dp(48));
        button.setMinimumHeight(dp(48));
        button.setPadding(dp(10), dp(6), dp(10), dp(6));
        android.graphics.drawable.StateListDrawable bg = new android.graphics.drawable.StateListDrawable();
        GradientDrawable focus = shape(primary ? theme.action : theme.shelfOne, 8, false);
        focus.setStroke(dp(2), primary ? theme.onAction : theme.focus);
        bg.addState(new int[]{android.R.attr.state_focused}, focus);
        bg.addState(new int[]{}, shape(primary ? theme.action : Color.TRANSPARENT, 8, false));
        button.setBackground(new android.graphics.drawable.RippleDrawable(ColorStateList.valueOf(0x28888888), bg, null));
        return button;
    }

    private void warning() {
        View divider = new View(host);
        divider.setBackgroundColor(theme.edge);
        LinearLayout.LayoutParams rule = new LinearLayout.LayoutParams(MATCH, dp(1));
        rule.topMargin = dp(14);
        content.addView(divider, rule);
        add(content, text(tr(WARNING), 15, theme.ink), 12);
    }

    private void finish(String action, Runnable accepted) {
        finish(tr("Cancel"), action, accepted);
    }

    Button primaryAction;

    Button finish(String dismiss, String action, Runnable accepted) {
        LinearLayout actions = new LinearLayout(host);
        actions.setGravity(Gravity.END);
        Button cancel = button(dismiss, false);
        cancel.setOnClickListener(v -> dialog.dismiss());
        actions.addView(cancel, WRAP, WRAP);
        int width = Math.min(544, host.getResources().getConfiguration().screenWidthDp - 32);
        if (action != null) {
            Button confirm = primaryAction = button(action, true);
            confirm.setOnClickListener(v -> { dialog.dismiss(); accepted.run(); });
            if (cancel.getPaint().measureText(cancel.getText().toString()) + confirm.getPaint().measureText(action)
                    + dp(100) > dp(width)) actions.setOrientation(LinearLayout.VERTICAL);
            actions.addView(confirm, WRAP, WRAP);
        }
        add(content, actions, 12);
        dialog.show();
        dialog.getWindow().setLayout(dp(width), WRAP);
        return cancel;
    }

    static void article(Activity host, ReaderTheme theme, View opener, String name, Runnable start) {
        DownloadViews ui = new DownloadViews(host, theme, opener, tr("Download article?"));
        ui.add(ui.content, ui.text(name, 16, theme.ink), 12);
        ui.warning();
        ui.finish(tr("Download"), start);
    }

    static String size(long bytes) {
        return bytes <= 0 ? tr("Size unavailable") : ReaderText.format("%1$.1f MB", bytes / 1000000.0);
    }

    static String trackCount(int n) {
        return ReaderText.quantity(ReaderText.Count.TRACKS, n);
    }

    static void video(Activity host, ReaderTheme theme, View opener, VideoFiles.Plan plan, Runnable start) {
        DownloadViews ui = new DownloadViews(host, theme, opener, tr("Download video?"));
        ui.add(ui.content, ui.text(plan.source.title, 16, theme.ink), 12);
        LinearLayout info = ui.column();
        info.setPadding(ui.dp(12), ui.dp(12), ui.dp(12), ui.dp(12));
        TextView bytes = ui.text(size(plan.bytes), 16, theme.ink);
        bytes.setTypeface(Typeface.DEFAULT_BOLD);
        info.addView(bytes);
        int n = plan.source.tracks.size();
        String tracks = n == 0 ? tr("Video without captions") : ReaderText.format("Video and all %1$s", trackCount(n));
        ui.add(info, ui.text(tracks, 14, theme.muted), 4);
        ui.add(ui.content, info, 14);
        ui.add(ui.content, ui.text(tr("Watch offline in Videos → Downloads."), 16, theme.ink), 14);
        ui.warning();
        ui.finish(tr("Download"), start);
    }

    static void remove(Activity host, ReaderTheme theme, View opener, VideoFiles.Copy copy, boolean marked, Runnable remove) {
        confirmRemoval(host, theme, opener, copy.source.title, copy.bytes, marked, remove);
    }

    static void confirmRemoval(Activity host, ReaderTheme theme, View opener, String title, long bytes,
                               boolean marked, Runnable remove) {
        DownloadViews ui = new DownloadViews(host, theme, opener, tr("Remove download?"));
        ui.add(ui.content, ui.text(title, 16, theme.ink), 12);
        ui.add(ui.content, ui.text(ReaderText.format("Free up %1$s on this phone.", size(bytes))
            + (marked ? " " + tr("Your bookmark will stay.") : ""), 16, theme.ink), 8);
        ui.finish(tr("Remove"), remove);
    }

    static void captions(Activity host, ReaderTheme theme, View opener, java.util.List<VideoFiles.Track> tracks,
                         int selected, java.util.function.IntConsumer chosen) {
        DownloadViews ui = new DownloadViews(host, theme, opener, tr("Captions"));
        for (int i = -1; i < tracks.size(); i++) {
            int index = i;
            String name = i < 0 ? tr("Off") : tracks.get(i).label;
            Button choice = ui.button((i == selected ? "✓ " : "") + name, false);
            choice.setContentDescription(name);
            choice.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            choice.setSelected(i == selected);
            choice.setTypeface(i == selected ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            if (i == selected) {
                GradientDrawable selectedBackground = ui.shape(theme.shelfOne, 0, false);
                choice.setBackground(new android.graphics.drawable.RippleDrawable(
                    ColorStateList.valueOf(0x28888888), selectedBackground, null));
            }
            choice.setOnClickListener(v -> { ui.dialog.dismiss(); chosen.accept(index); });
            ui.add(ui.content, choice, i < 0 ? 12 : 0);
            View line = new View(host);
            line.setBackgroundColor(theme.edge);
            ui.content.addView(line, MATCH, ui.dp(1));
        }
        ui.finish(null, null);
    }

    /** Polling belongs to the attached view. A transfer never holds an Activity across rotations. */
    static final class Progress extends LinearLayout {
        private final TextView label, amount;
        private final Button action;
        private final ProgressBar bar;
        private VideoFiles.Job current;
        private Runnable onChange;

        Progress(Activity host, ReaderTheme theme) {
            super(host);
            setOrientation(VERTICAL);
            int pad = dp(12);
            setPadding(pad, pad, pad, pad);
            GradientDrawable card = new GradientDrawable();
            card.setColor(theme.shelfOne);
            card.setStroke(dp(1), theme.edge);
            card.setCornerRadius(dp(9));
            setBackground(card);
            LinearLayout row = new LinearLayout(host);
            row.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout copy = new LinearLayout(host);
            copy.setOrientation(VERTICAL);
            label = new TextView(host);
            label.setTextSize(16);
            label.setTextColor(theme.ink);
            label.setTypeface(Typeface.DEFAULT_BOLD);
            label.setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);
            amount = new TextView(host);
            amount.setTextSize(14);
            amount.setTextColor(theme.muted);
            copy.addView(label, MATCH, WRAP);
            copy.addView(amount, MATCH, WRAP);
            row.addView(copy, new LayoutParams(0, WRAP, 1));
            action = new Button(host, null, android.R.attr.borderlessButtonStyle);
            action.setAllCaps(false);
            action.setTextSize(16);
            action.setTextColor(theme.action);
            action.setPadding(dp(4), 0, dp(4), 0);
            row.addView(action, WRAP, WRAP);
            addView(row, MATCH, WRAP);
            bar = new ProgressBar(host, null, android.R.attr.progressBarStyleHorizontal);
            bar.setProgressTintList(ColorStateList.valueOf(theme.action));
            addView(bar, MATCH, WRAP);
            setVisibility(GONE);
        }

        int dp(int n) { return Math.round(getResources().getDisplayMetrics().density * n); }

        void bind(VideoFiles.Job job, Runnable changed) {
            removeCallbacks(tick);
            current = job;
            onChange = changed;
            if (job == null || job.phase == VideoFiles.Phase.COMPLETE || job.phase == VideoFiles.Phase.CANCELLED) {
                setVisibility(GONE);
                return;
            }
            setVisibility(VISIBLE);
            boolean busy = job.phase == VideoFiles.Phase.BUSY;
            label.setText(busy ? tr("Downloading video") : job.phase == VideoFiles.Phase.SPACE
                ? tr("Not enough space") : tr("Download interrupted"));
            action.setText(busy ? tr("Cancel") : tr("Retry"));
            action.setOnClickListener(v -> {
                if (busy) job.cancel();
                else job.retry();
                changed.run();
            });
            bar.setVisibility(busy ? VISIBLE : GONE);
            if (busy) tick.run();
            else amount.setText(job.phase == VideoFiles.Phase.SPACE
                ? ReaderText.format("Free up %1$s and try again.", size(job.plan.bytes))
                : tr("Check your connection and try again."));
        }

        private final Runnable tick = new Runnable() {
            @Override public void run() {
                if (current.phase != VideoFiles.Phase.BUSY) { onChange.run(); return; }
                long total = current.plan.bytes;
                bar.setIndeterminate(total <= 0);
                if (total > 0) bar.setProgress((int) (100.0 * current.received / total));
                amount.setText(current.captions ? tr("Saving captions…") : total <= 0 ? size(current.received)
                    : ReaderText.format("%1$.1f of %2$s", current.received / 1000000.0, size(total)));
                postDelayed(this, 160);
            }
        };

        @Override protected void onDetachedFromWindow() {
            removeCallbacks(tick);
            super.onDetachedFromWindow();
        }
    }
}
