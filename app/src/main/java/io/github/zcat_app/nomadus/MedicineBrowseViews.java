package io.github.zcat_app.nomadus;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Native widgets for the Medicines entry, catalogue and lists. */
final class MedicineBrowseViews extends LinearLayout {
    static final int MATCH = LayoutParams.MATCH_PARENT;
    static final int WRAP = LayoutParams.WRAP_CONTENT;
    enum Artwork { HEALTH, LOOKUP, CATALOGUE, COMPARE, PILL }

    final ScrollView scroll;
    final LinearLayout content;
    private final ReaderTheme theme;
    private final LinearLayout masthead;

    MedicineBrowseViews(Activity activity, ReaderTheme theme, String backText, Runnable back) {
        super(activity);
        this.theme = theme;
        setOrientation(VERTICAL);
        setBackgroundColor(theme.paper);

        masthead = column();
        masthead.setBackgroundColor(theme.mast);
        SpannableString brand = new SpannableString("◧ Nomadus");
        brand.setSpan(new ForegroundColorSpan(theme.mark), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        TextView wordmark = text(brand, 22, theme.brand);
        wordmark.setTypeface(Typeface.create(theme.brandFont, Typeface.NORMAL));
        wordmark.setContentDescription("Nomadus");
        wordmark.setGravity(Gravity.CENTER_VERTICAL);
        wordmark.setMinimumHeight(dp(62));
        wordmark.setPadding(dp(16), dp(6), dp(16), dp(6));
        masthead.addView(wordmark, MATCH, WRAP);
        if (theme == ReaderTheme.DAYLIGHT) rule(masthead);
        addView(masthead, MATCH, WRAP);

        Button backButton = control(backText, false);
        backButton.setTypeface(Typeface.DEFAULT);
        backButton.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        backButton.setBackground(controlBackground(theme.paper, theme.paper, theme.controlRadius));
        backButton.setPaddingRelative(dp(3), dp(5), dp(7), dp(5));
        backButton.setCompoundDrawablePadding(dp(9));
        Drawable arrow = activity.getDrawable(R.drawable.article_back).mutate();
        arrow.setTint(theme.ink);
        arrow.setBounds(0, 0, dp(18), dp(18));
        backButton.setCompoundDrawablesRelative(arrow, null, null, null);
        backButton.setOnClickListener(v -> back.run());
        LayoutParams backPosition = new LayoutParams(WRAP, WRAP);
        backPosition.setMargins(dp(16), dp(4), dp(16), 0);
        addView(backButton, backPosition);

        scroll = new ScrollView(activity);
        scroll.setFillViewport(true);
        scroll.setFocusable(false);
        addView(scroll, new LayoutParams(MATCH, 0, 1));
        content = column();
        content.setPadding(dp(16), dp(14), dp(16), dp(26));
        scroll.addView(content, MATCH, WRAP);
    }

    LinearLayout column() {
        LinearLayout column = new LinearLayout(getContext());
        column.setOrientation(VERTICAL);
        return column;
    }

    TextView text(CharSequence text, int size, int color) {
        TextView view = new TextView(getContext());
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setIncludeFontPadding(false);
        view.setLineSpacing(dp(2), 1.15f);
        return view;
    }

    TextView heading(String title, int size) {
        TextView view = text(title, size, theme.ink);
        view.setTypeface(Typeface.create(theme.titleFont, Typeface.NORMAL));
        if (Build.VERSION.SDK_INT >= 28) view.setAccessibilityHeading(true);
        return view;
    }

    Button control(String label, boolean primary) {
        Button button = new Button(getContext());
        int fill = primary ? theme.action : theme.field;
        button.setText(label);
        button.setTextColor(primary ? theme.onAction : theme.ink);
        button.setTextSize(16);
        button.setAllCaps(false);
        button.setTypeface(Typeface.DEFAULT_BOLD);
        button.setStateListAnimator(null);
        button.setElevation(0f);
        button.setMinimumHeight(dp(48));
        button.setMinHeight(dp(48));
        button.setPadding(dp(12), dp(8), dp(12), dp(8));
        button.setBackground(controlBackground(fill, primary ? fill : theme.edge, theme.controlRadius));
        return button;
    }

    Card card(String title, String detail, String note, int order, Artwork art, boolean choice, boolean compactDetail) {
        Card row = new Card(title, detail);
        row.setMinimumHeight(dp(choice ? 82 : 76));
        row.setPaddingRelative(dp(16), dp(13), dp(14), dp(13));
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setElevation(dp(1));
        int fill = order % 3 == 0 ? theme.shelfOne : order % 3 == 1 ? theme.shelfTwo : theme.shelfThree;
        row.setBackground(spineBackground(fill, order % 3 == 1 ? theme.spine : theme.art, true));
        if (getResources().getConfiguration().screenWidthDp > 350) {
            View icon = art == Artwork.HEALTH
                ? new ShelfArt(getContext(), theme, ShelfArt.Motif.HEALTH) : new ChoiceArt(art);
            LayoutParams artPosition = new LayoutParams(dp(46), dp(46));
            artPosition.setMarginEnd(dp(12));
            row.addView(icon, artPosition);
        }
        LinearLayout copy = column();
        copy.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        LayoutParams copyPosition = new LayoutParams(0, WRAP, 1);
        copyPosition.setMarginEnd(dp(10));
        row.addView(copy, copyPosition);
        TextView product = heading(title, 18);
        if (getResources().getConfiguration().fontScale < 1.5f) {
            product.setLetterSpacing(0.012f);
            product.setLineSpacing(0, 1.25f);
        }
        copy.addView(product, MATCH, WRAP);
        if (!detail.isEmpty()) {
            TextView detailView = text(detail, 14, choice ? theme.muted : theme.ink);
            if (compactDetail) {
                detailView.setMaxLines(2);
                detailView.setEllipsize(TextUtils.TruncateAt.END);
            }
            add(copy, detailView, choice ? 2 : 1, MATCH);
        }
        row.noteView = text("", 14, theme.ink);
        copy.addView(row.noteView, MATCH, WRAP);
        row.manufacturer(note);
        row.addView(chevron(), WRAP, WRAP);
        return row;
    }

    final class Card extends LinearLayout {
        final String title, detail;
        TextView noteView;
        private String disabledReason;

        Card(String title, String detail) {
            super(MedicineBrowseViews.this.getContext());
            this.title = title;
            this.detail = detail;
            setFocusable(true);
            setClickable(true);
        }

        void excluded(String reason) {
            disabledReason = reason;
            setAlpha(MedicineComparison.EXCLUDED_ALPHA);
            setEnabled(false);
            setClickable(false);
            setFocusable(false);
            getChildAt(getChildCount() - 1).setVisibility(GONE);
            manufacturer(noteView.getText().toString());
        }

        void manufacturer(String value) {
            if (disabledReason != null) value = value.isEmpty() ? disabledReason : value + "\n" + disabledReason;
            noteView.setText(value);
            noteView.setVisibility(value.isEmpty() ? GONE : VISIBLE);
            String speech = title;
            if (!detail.isEmpty()) speech += ", " + detail;
            if (!value.isEmpty()) speech += ", " + value;
            setContentDescription(speech);
        }
    }

    LinearLayout situationGroup() {
        LinearLayout list = column();
        list.setBackground(border(theme.field, theme.seam, theme.controlRadius, 1));
        list.setPadding(dp(1), dp(1), dp(1), dp(1));
        list.setClipToOutline(true);
        return list;
    }

    LinearLayout situation(String title) {
        LinearLayout row = new LinearLayout(getContext());
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(12), dp(9), dp(12), dp(9));
        row.setMinimumHeight(dp(48));
        row.setFocusable(true);
        row.setClickable(true);
        row.setContentDescription(title);
        row.setBackground(controlBackground(theme.field, theme.field, 0));
        TextView text = text(title, 16, theme.ink);
        text.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        row.addView(text, new LayoutParams(0, WRAP, 1));
        row.addView(chevron(), WRAP, WRAP);
        return row;
    }

    LinearLayout problem(String title, String copy) {
        LinearLayout panel = column();
        panel.setBackground(spineBackground(theme.field, theme.error, false));
        panel.setPaddingRelative(dp(14), dp(13), dp(14), dp(14));
        panel.setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);
        panel.addView(heading(title, 19), MATCH, WRAP);
        add(panel, text(copy, 16, theme.ink), 6, MATCH);
        return panel;
    }

    void rule(LinearLayout list) {
        View rule = new View(getContext());
        rule.setBackgroundColor(theme.seam);
        list.addView(rule, MATCH, dp(1));
    }

    private TextView chevron() {
        TextView chevron = text("›", 22, theme.action);
        chevron.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        return chevron;
    }

    void add(LinearLayout parent, View child, int margin, int width) {
        LayoutParams position = new LayoutParams(width, WRAP);
        position.topMargin = dp(margin);
        parent.addView(child, position);
    }

    Drawable controlBackground(int fill, int edge, int radius) {
        StateListDrawable outline = new StateListDrawable();
        outline.addState(new int[]{android.R.attr.state_focused}, border(fill, theme.focus, radius, 3));
        outline.addState(new int[]{}, border(fill, edge, radius, 1));
        return ripple(outline);
    }

    Drawable spineBackground(int fill, int spine, boolean card) {
        float[] corners = card
            ? new float[]{dp(4), dp(4), dp(13), dp(13), dp(13), dp(13), dp(4), dp(4)}
            : new float[]{dp(6), dp(6), dp(6), dp(6), dp(6), dp(6), dp(6), dp(6)};
        GradientDrawable cover = border(fill, theme.seam, 0, 1);
        cover.setCornerRadii(corners);
        GradientDrawable edge = new GradientDrawable();
        edge.setColor(spine);
        edge.setCornerRadii(new float[]{corners[0], corners[1], 0, 0, 0, 0, corners[6], corners[7]});
        LayerDrawable layers = new LayerDrawable(new Drawable[]{cover, edge});
        layers.setLayerGravity(1, Gravity.START | Gravity.FILL_VERTICAL);
        layers.setLayerWidth(1, dp(4));
        if (!card) return layers;
        GradientDrawable focused = border(fill, theme.focus, 0, 3);
        focused.setCornerRadii(corners);
        StateListDrawable state = new StateListDrawable();
        state.addState(new int[]{android.R.attr.state_focused}, focused);
        state.addState(new int[]{}, layers);
        return ripple(state);
    }

    GradientDrawable border(int fill, int stroke, int radius, int thickness) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(fill);
        shape.setCornerRadius(dp(radius));
        shape.setStroke(dp(thickness), stroke);
        return shape;
    }

    private RippleDrawable ripple(Drawable content) {
        return new RippleDrawable(ColorStateList.valueOf(0x22000000), content, null);
    }

    int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    void installInsets(Window window) {
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false);
            setOnApplyWindowInsetsListener((view, insets) -> {
                android.graphics.Insets edges = insets.getInsets(
                    WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                setPadding(edges.left, 0, edges.right, edges.bottom);
                masthead.setPadding(0, edges.top, 0, 0);
                return WindowInsets.CONSUMED;
            });
            window.setStatusBarColor(Color.TRANSPARENT);
            window.setNavigationBarColor(Color.TRANSPARENT);
            window.setNavigationBarContrastEnforced(false);
            WindowInsetsController controller = window.getInsetsController();
            if (controller != null) {
                int style = (theme == ReaderTheme.DAYLIGHT ? WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS : 0)
                    | (theme != ReaderTheme.NIGHT ? WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS : 0);
                controller.setSystemBarsAppearance(style,
                    WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS);
            }
        } else {
            window.setStatusBarColor(theme.mast);
            window.setNavigationBarColor(theme.paper);
            window.getDecorView().setSystemUiVisibility(
                (theme == ReaderTheme.DAYLIGHT ? SYSTEM_UI_FLAG_LIGHT_STATUS_BAR : 0)
                    | (theme != ReaderTheme.NIGHT ? SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR : 0));
        }
    }

    View pill() { return new ChoiceArt(Artwork.PILL); }

    private final class ChoiceArt extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Artwork kind;

        ChoiceArt(Artwork kind) {
            super(MedicineBrowseViews.this.getContext());
            this.kind = kind;
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            canvas.save();
            canvas.scale(getWidth() / 46f, getHeight() / 46f);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(theme.field);
            canvas.drawCircle(23, 23, 23, paint);
            paint.setColor(theme.art);
            paint.setStrokeWidth(2f);
            paint.setStrokeCap(Paint.Cap.ROUND);
            if (kind == Artwork.COMPARE) {
                paint.setStyle(Paint.Style.STROKE);
                canvas.drawRoundRect(13, 16, 28, 35, 2, 2, paint);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(theme.field);
                canvas.drawRoundRect(18, 11, 33, 30, 2, 2, paint);
                paint.setColor(theme.art);
                paint.setStyle(Paint.Style.STROKE);
                canvas.drawRoundRect(18, 11, 33, 30, 2, 2, paint);
            } else if (kind == Artwork.PILL) {
                canvas.rotate(-40, 23, 23);
                paint.setStyle(Paint.Style.STROKE);
                canvas.drawRoundRect(10, 16, 36, 30, 7, 7, paint);
                canvas.clipRect(9, 15, 23, 31);
                paint.setStyle(Paint.Style.FILL);
                canvas.drawRoundRect(10, 16, 36, 30, 7, 7, paint);
            } else if (kind == Artwork.LOOKUP) {
                paint.setStyle(Paint.Style.STROKE);
                canvas.drawCircle(21, 21, 8, paint);
                canvas.drawLine(27, 27, 34, 34, paint);
            } else {
                for (int line = 0; line < 4; line++) {
                    canvas.drawLine(14, 15 + line * 6, 32, 15 + line * 6, paint);
                }
            }
            canvas.restore();
        }
    }
}
