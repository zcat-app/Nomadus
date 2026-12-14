package io.github.zcat_app.nomadus;

import static io.github.zcat_app.nomadus.MedicineBrowseViews.MATCH;
import static io.github.zcat_app.nomadus.MedicineBrowseViews.WRAP;
import static io.github.zcat_app.nomadus.ReaderText.tr;

import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.os.Bundle;
import android.text.Layout;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.LeadingMarginSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.accessibility.AccessibilityManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.Locale;
import io.github.zcat_app.nomadus.MedicineComparison.Block;
import io.github.zcat_app.nomadus.MedicineComparison.Kind;
import io.github.zcat_app.nomadus.MedicineComparison.Label;
import io.github.zcat_app.nomadus.MedicineComparison.Topic;

/** Two separate scroll containers. Only the text moves beneath each pinned label. */
final class ComparisonReader {
    private final NativeCompareActivity activity;
    private final MedicineBrowseViews widgets;
    private final ReaderTheme theme;
    private final Label[] labels;
    private final Topic topic;
    private final Bundle state;
    private final boolean shortScreen, large;
    private final int gap;
    private int focused;
    private Pair pair;

    ComparisonReader(NativeCompareActivity activity, MedicineBrowseViews widgets, ReaderTheme theme,
                     Label[] labels, Bundle state) {
        this.activity = activity;
        this.widgets = widgets;
        this.theme = theme;
        this.labels = labels;
        this.state = new Bundle(state);
        topic = Topic.valueOf(state.getString("topic"));
        focused = state.getInt("focused", -1);
        Configuration config = activity.getResources().getConfiguration();
        shortScreen = config.screenHeightDp <= 600;
        large = config.fontScale >= 1.5f;
        gap = dp(shortScreen ? 7 : 12);
        draw(state.getString("control"));
    }

    private int dp(int value) { return widgets.dp(value); }

    Bundle save() {
        for (Pane pane : pair.children) pane.capture();
        state.putInt("focused", focused);
        View current = activity.getCurrentFocus();
        if (current != null && current.getTag() instanceof String) state.putString("control", (String) current.getTag());
        return new Bundle(state);
    }

    boolean showBoth() {
        if (focused == -1) return false;
        int previous = focused;
        save();
        focused = -1;
        draw("cap" + previous);
        return true;
    }

    private void toggle(int index) {
        if (showBoth()) return;
        save();
        focused = index;
        draw("cap" + index);
    }

    private void draw(String control) {
        LinearLayout root = widgets.column();
        root.setBackgroundColor(theme.paper);
        LinearLayout header = widgets.column();
        header.setBackgroundColor(theme.mast);
        Button back = widgets.control(tr(topic.title), false);
        back.setTag("back");
        back.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        back.setTextColor(theme.brand);
        back.setTextSize(large ? 13 : 21);
        back.setTypeface(Typeface.create(theme.titleFont, Typeface.NORMAL));
        back.setLetterSpacing(0);
        back.setIncludeFontPadding(false);
        back.setBackground(widgets.controlBackground(theme.mast, theme.mast, 0));
        back.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.article_back, 0, 0, 0);
        back.setCompoundDrawableTintList(ColorStateList.valueOf(theme.brand));
        back.setCompoundDrawablePadding(dp(11));
        back.setPadding(dp(10), dp(5), dp(14), dp(5));
        back.setMinHeight(dp(56));
        back.setContentDescription(ReaderText.format("Back, %1$s", tr(topic.title)));
        back.setOnClickListener(v -> activity.onBackPressed());
        header.addView(back, MATCH, WRAP);
        widgets.rule(header);
        root.addView(header, MATCH, WRAP);
        pair = new Pair();
        LinearLayout.LayoutParams area = new LinearLayout.LayoutParams(MATCH, 0, 1);
        int side = dp(shortScreen ? 8 : 12);
        area.setMargins(side, gap, side, 0);
        root.addView(pair, area);
        activity.setContentView(root);
        activity.readerBars(root, header, theme);
        root.requestApplyInsets();
        Pair viewport = pair;
        root.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override public boolean onPreDraw() {
                root.getViewTreeObserver().removeOnPreDrawListener(this);
                if (pair != viewport || !root.isAttachedToWindow()) return true;
                View target = control == null ? back : root.findViewWithTag(control);
                if (target != null && target.isShown()) {
                    if (activity.getSystemService(AccessibilityManager.class).isTouchExplorationEnabled())
                        target.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null);
                    else if (!root.isInTouchMode()) target.requestFocus();
                }
                for (Pane pane : viewport.children) pane.restore();
                return true;
            }
        });
    }

    private final class Pair extends LinearLayout {
        final Pane[] children = {new Pane(0), new Pane(1)};
        final boolean horizontal;

        Pair() {
            super(activity);
            Configuration config = getResources().getConfiguration();
            horizontal = focused < 0 && config.screenWidthDp >= 660
                && config.orientation == Configuration.ORIENTATION_LANDSCAPE && shortScreen;
            setOrientation(horizontal ? HORIZONTAL : VERTICAL);
            for (Pane pane : children) {
                LayoutParams params = new LayoutParams(MATCH, MATCH);
                if (pane.index == 1) {
                    if (horizontal) params.setMarginStart(gap);
                    else params.topMargin = gap;
                }
                addView(pane, params);
            }
        }

        @Override protected void onMeasure(int widthSpec, int heightSpec) {
            int width = MeasureSpec.getSize(widthSpec), height = MeasureSpec.getSize(heightSpec);
            int available = Math.max(0, height - gap);
            int half = horizontal ? height : available / 2;
            int[] preferred = new int[2], headers = new int[2];
            for (Pane pane : children) {
                int i = pane.index;
                int w = horizontal ? (width - gap + i) / 2 : width;
                pane.getLayoutParams().width = w;
                int inside = Math.max(1, w - dp(2));
                int limit = MedicineComparison.headerLimit(half, dp(64));
                headers[i] = pane.measureHeader(inside, limit) + dp(2);
                pane.body.measure(MeasureSpec.makeMeasureSpec(inside, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
                preferred[i] = headers[i] + pane.body.getMeasuredHeight();
            }
            int[] sizes = horizontal ? new int[]{height, height}
                : MedicineComparison.heights(available, preferred[0], preferred[1], focused, headers[0], headers[1]);
            for (Pane pane : children) pane.getLayoutParams().height = Math.max(0, sizes[pane.index]);
            super.onMeasure(widthSpec, heightSpec);
        }
    }

    private final class Pane extends LinearLayout {
        final int index;
        final boolean folded;
        final LinearLayout cap = new LinearLayout(activity);
        final ScrollView scroll = new ScrollView(activity);
        final LinearLayout body = widgets.column();
        final TextView name;
        final TextView both;
        boolean restored, moved;

        Pane(int index) {
            super(activity);
            this.index = index;
            folded = focused >= 0 && focused != index;
            setOrientation(VERTICAL);
            setPadding(dp(1), dp(1), dp(1), dp(1));
            setBackground(widgets.border(theme.field, theme.seam, 12, 1));
            setClipToOutline(true);
            setElevation(dp(1));
            cap.setGravity(Gravity.CENTER_VERTICAL);
            cap.setTag("cap" + index);
            cap.setFocusable(true);
            cap.setOnClickListener(v -> toggle(index));
            int fill = index == 0 ? theme.shelfOne : theme.shelfTwo;
            GradientDrawable stripe = new GradientDrawable();
            stripe.setColor(index == 0 ? theme.art : theme.spine);
            LayerDrawable face = new LayerDrawable(new android.graphics.drawable.Drawable[]{
                widgets.border(fill, fill, 0, 0), stripe});
            face.setLayerWidth(1, dp(5));
            face.setLayerGravity(1, Gravity.START | Gravity.FILL_VERTICAL);
            StateListDrawable background = new StateListDrawable();
            background.addState(new int[]{android.R.attr.state_focused}, widgets.border(fill, theme.focus, 0, 3));
            background.addState(new int[]{}, face);
            cap.setBackground(background);
            if (!large) {
                LayoutParams params = new LayoutParams(dp(33), dp(33));
                params.setMarginEnd(dp(10));
                cap.addView(widgets.pill(), params);
            }
            String title = labels[index].name();
            if (title.isEmpty()) title = tr("Medicine label");
            cap.setContentDescription(ReaderText.format(focused < 0 ? "Focus on %1$s" : "Show both medicines, %1$s", title));
            name = widgets.text(title, large ? 12 : 16, theme.ink);
            name.setTypeface(Typeface.DEFAULT_BOLD);
            name.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            name.setEllipsize(TextUtils.TruncateAt.END);
            name.setLineSpacing(0, 1.08f);
            cap.addView(name, new LayoutParams(0, WRAP, 1));
            LayoutParams action = new LayoutParams(WRAP, WRAP);
            action.setMarginStart(dp(10));
            if (folded) {
                both = widgets.text(tr("Show both"), large ? 10 : 15, theme.action);
                both.setTypeface(Typeface.DEFAULT_BOLD);
                both.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
                both.setEllipsize(TextUtils.TruncateAt.END);
                cap.addView(both, action);
            } else {
                both = null;
                ImageView icon = new ImageView(activity);
                icon.setImageResource(focused < 0 ? R.drawable.compare_focus : R.drawable.compare_both);
                icon.setImageTintList(ColorStateList.valueOf(theme.action));
                icon.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
                cap.addView(icon, action);
            }
            addView(cap, MATCH, WRAP);
            scroll.setVisibility(folded ? GONE : VISIBLE);
            scroll.setFocusable(true);
            scroll.setTag("body" + index);
            scroll.setContentDescription(ReaderText.format("%1$s · %2$s", title, tr(topic.title)));
            scroll.setBackground(widgets.controlBackground(Color.TRANSPARENT, Color.TRANSPARENT, 0));
            body.setPadding(dp(15), dp(14), dp(15), dp(20));
            scroll.addView(body, MATCH, WRAP);
            addView(scroll, new LayoutParams(MATCH, 0, 1));
            if (!folded) render(labels[index]);
        }

        int measureHeader(int width, int limit) {
            int inset = dp(shortScreen ? 6 : 10);
            cap.setPadding(dp(15), inset, dp(12), inset);
            cap.setMinimumHeight(Math.min(limit, dp(shortScreen ? 48 : 57)));
            int room = Math.max(1, limit - 2 * inset);
            name.setMaxLines(Math.max(1, room / Math.max(1, name.getLineHeight())));
            if (both != null) {
                both.setMaxWidth(width * 2 / 5);
                both.setMaxLines(Math.max(1, room / Math.max(1, both.getLineHeight())));
            }
            cap.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(limit, MeasureSpec.AT_MOST));
            cap.getLayoutParams().height = cap.getMeasuredHeight();
            return cap.getMeasuredHeight();
        }

        private void render(Label label) {
            for (String field : topic.fields) {
                String source = label.value(field);
                if (source.isEmpty() && topic != Topic.DETAILS) continue;
                String heading = MedicineComparison.fieldHeading(field);
                if (!heading.isEmpty()) line(tr(heading), Kind.HEADING, false);
                if (source.isEmpty()) line(tr("Not listed"), Kind.PARAGRAPH, false);
                else for (Block block : MedicineComparison.blocks(source)) {
                    String content = block.source.trim();
                    if (!content.isEmpty()) line(content, block.kind, true);
                }
            }
            if (body.getChildCount() == 0) {
                TextView missing = widgets.text(tr("This section is missing from the source label."), 16, theme.muted);
                missing.setLineSpacing(0, 1.27f);
                body.addView(missing, MATCH, WRAP);
            }
        }

        private void line(String content, Kind kind, boolean published) {
            boolean boxed = kind == Kind.BOXED;
            TextView line = widgets.text(content, boxed ? 14 : kind == Kind.HEADING ? 17 : 16,
                boxed ? theme.error : theme.ink);
            if (published) line.setTextLocale(Locale.ENGLISH);
            line.setLineSpacing(0, 1.28f);
            int margin = 10;
            if (kind == Kind.BULLET) {
                SpannableString bullet = new SpannableString(content);
                bullet.setSpan(new LeadingMarginSpan.Standard(0, Math.round(line.getTextSize())),
                    0, bullet.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                line.setText(bullet);
                margin = 3;
            } else if (kind != Kind.PARAGRAPH) {
                margin = kind == Kind.SUBHEADING ? 12 : 18;
                line.setTypeface(Typeface.DEFAULT_BOLD);
                line.setLineSpacing(0, 1.1f);
                if (Build.VERSION.SDK_INT >= 28) line.setAccessibilityHeading(true);
            }
            widgets.add(body, line, body.getChildCount() == 0 ? 0 : margin, MATCH);
            if (boxed) {
                line.setLetterSpacing(.055f);
                View divider = new View(activity);
                divider.setBackgroundColor(theme.error);
                LayoutParams rule = new LayoutParams(MATCH, dp(2));
                rule.topMargin = dp(7);
                body.addView(divider, rule);
            }
        }

        // Record a source line and character as well as pixels, so wrapping can change on rotation.
        void capture() {
            if (folded || !restored || !moved) return;
            int y = scroll.getScrollY();
            for (int i = 0; i < body.getChildCount(); i++) {
                View child = body.getChildAt(i);
                if (!(child instanceof TextView) || child.getBottom() < y) continue;
                Layout layout = ((TextView) child).getLayout();
                if (layout == null) continue;
                int line = layout.getLineForVertical(y - child.getTop());
                state.putInt("block" + index, i);
                state.putInt("char" + index, layout.getLineStart(line));
                state.putInt("dy" + index, y - child.getTop() - layout.getLineTop(line));
                state.putInt("scroll" + index, y);
                return;
            }
        }

        void restore() {
            if (folded) return;
            View child = body.getChildAt(state.getInt("block" + index, -1));
            int target = state.getInt("scroll" + index);
            if (child instanceof TextView) {
                Layout layout = ((TextView) child).getLayout();
                int offset = state.getInt("char" + index);
                if (layout != null && offset <= layout.getText().length())
                    target = child.getTop() + layout.getLineTop(layout.getLineForOffset(offset)) + state.getInt("dy" + index);
            }
            scroll.scrollTo(0, target);
            restored = true;
            scroll.setOnScrollChangeListener((v, x, y, oldX, oldY) -> moved = true);
        }
    }
}
