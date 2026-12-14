package io.github.zcat_app.nomadus;

import static io.github.zcat_app.nomadus.ReaderText.tr;

import android.app.Activity;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.accessibility.AccessibilityManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.IOException;

/** The same global removal warning is used in each reader and in Saved. */
final class BookmarkRemoval {
    private static final String NOTICE = "bookmark-removal-undo";

    static void confirm(Activity host, ReaderTheme theme, View opener, String title, boolean downloaded, Runnable remove) {
        confirm(host, theme, opener, title, downloaded, false, remove);
    }

    static void confirm(Activity host, ReaderTheme theme, View opener, String title, boolean downloaded,
                        boolean multiple, Runnable remove) {
        DownloadViews ui = new DownloadViews(host, theme, opener, tr("Remove from Saved?"));
        ui.add(ui.content, ui.text(title, 16, theme.muted), 10);
        String message = tr(multiple ? "This removes the bookmarks from Saved and all your collections."
            : "This removes the bookmark from Saved and all your collections.");
        if (downloaded) message += " " + tr(multiple ? "Downloads will stay on this phone." : "The download will stay on this phone.");
        ui.add(ui.content, ui.text(message, 16, theme.muted), 12);
        Button cancel = ui.finish(tr("Cancel"), tr("Remove"), remove);
        cancel.requestFocusFromTouch();
    }

    interface Change { void run() throws IOException; }

    static void clear(Activity host) {
        FrameLayout root = host.findViewById(android.R.id.content);
        View notice = root.findViewWithTag(NOTICE);
        if (notice != null) root.removeView(notice);
    }

    static void undo(Activity host, ReaderTheme theme, boolean downloaded, Change restore) {
        clear(host);
        FrameLayout root = host.findViewById(android.R.id.content);
        int inset = Math.round(12 * host.getResources().getDisplayMetrics().density);
        int fill = theme == ReaderTheme.DAYLIGHT ? theme.ink : theme.mast;
        int ink = theme == ReaderTheme.DAYLIGHT ? theme.paper : theme.brand;
        LinearLayout notice = new LinearLayout(host);
        notice.setTag(NOTICE);
        notice.setGravity(Gravity.CENTER_VERTICAL);
        notice.setPadding(inset, inset / 3, inset / 2, inset / 3);
        GradientDrawable background = new GradientDrawable();
        background.setColor(fill);
        background.setCornerRadius(inset * .67f);
        notice.setBackground(background);
        TextView message = new TextView(host);
        message.setText(tr(downloaded ? "Bookmark removed. Download kept." : "Bookmark removed"));
        message.setTextSize(16);
        message.setTextColor(ink);
        message.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        notice.addView(message, new LinearLayout.LayoutParams(0, -2, 1));
        Button button = new Button(host, null, android.R.attr.borderlessButtonStyle);
        button.setText(tr("Undo"));
        button.setAllCaps(false);
        button.setTextColor(ink);
        button.setMinHeight(inset * 4);
        button.setOnClickListener(v -> {
            try {
                restore.run();
                root.removeView(notice);
            } catch (IOException failure) {
                Toast.makeText(host, tr("Couldn’t update Saved. Try again."), Toast.LENGTH_SHORT).show();
            }
        });
        notice.addView(button);
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        int bottom = root.getRootWindowInsets() == null ? 0 : root.getRootWindowInsets().getSystemWindowInsetBottom();
        params.setMargins(inset, 0, inset, inset + bottom);
        root.addView(notice, params);
        notice.postDelayed(new Runnable() {
            @Override public void run() {
                if (!notice.isAttachedToWindow()) return;
                if (button.hasFocus() || button.isHovered()
                        || host.getSystemService(AccessibilityManager.class).isTouchExplorationEnabled())
                    notice.postDelayed(this, 1000);
                else root.removeView(notice);
            }
        }, 9000);
    }
}
