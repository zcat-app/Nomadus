package io.github.zcat_app.nomadus;

import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.graphics.drawable.StateListDrawable;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Settings and its bookmark transfer pages share the same controls and dimensions. */
abstract class ReaderFormActivity extends ReaderActivity {
    static final int MATCH = -1, WRAP = -2;
    ReaderTheme theme;

    final LinearLayout column() {
        LinearLayout view = new LinearLayout(this);
        view.setOrientation(LinearLayout.VERTICAL);
        return view;
    }

    final TextView label(String value, int size, int color) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setIncludeFontPadding(false);
        return view;
    }

    final Button control(String text, int fill, int ink, int focus, int edge) {
        Button button = new Button(this);
        button.setAllCaps(false);
        button.setText(text);
        button.setTextSize(16);
        button.setTextColor(ink);
        button.setMinHeight(dp(48));
        button.setStateListAnimator(null);
        button.setBackground(surface(fill, edge, focus));
        // Touch focus remains available for restoration. Only keyboard focus draws a ring.
        button.setOnFocusChangeListener((view, focused) -> {
            // A restored button only needs touch focus while it owns focus. Otherwise
            // Android consumes its next tap to focus it instead of delivering the click.
            if (!focused && view.isFocusableInTouchMode()) view.setFocusableInTouchMode(false);
            if (focused && view.isInTouchMode()) button.setBackground(surface(fill, edge, edge));
            else button.setBackground(surface(fill, edge, focus));
        });
        button.setPadding(dp(12), dp(8), dp(12), dp(8));
        return button;
    }

    final Button navigation(String tag, String text, int icon) {
        Button button = control(text, theme.field, theme.ink, theme.focus, theme.edge);
        button.setTag(tag);
        button.setTypeface(Typeface.DEFAULT_BOLD);
        button.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        button.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, icon, 0);
        button.setCompoundDrawableTintList(ColorStateList.valueOf(theme.action));
        return button;
    }

    final StateListDrawable surface(int fill, int edge, int focus) {
        StateListDrawable states = new StateListDrawable();
        for (boolean selected : new boolean[]{true,false}) {
            GradientDrawable shape = new GradientDrawable();
            shape.setColor(fill);
            shape.setCornerRadius(dp(8));
            shape.setStroke(dp(selected && focus != edge ? 2 : 1), selected ? focus : edge);
            states.addState(selected ? new int[]{android.R.attr.state_focused} : new int[]{}, shape);
        }
        return states;
    }

    final void add(LinearLayout parent, View child, int margin) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(MATCH, WRAP);
        params.topMargin = dp(margin);
        parent.addView(child, params);
    }

    final int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
}
