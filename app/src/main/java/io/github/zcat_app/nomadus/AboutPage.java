package io.github.zcat_app.nomadus;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.Collections;
import java.util.List;
import static io.github.zcat_app.nomadus.ReaderText.tr;

/** About and Changelog use Settings' existing navigation, scroll container and palette. */
final class AboutPage {
    private final ReaderFormActivity form;
    private final ReaderTheme theme;
    private final LinearLayout page;
    private final List<ReleaseNotes> history;

    AboutPage(ReaderFormActivity form, LinearLayout page) {
        this.form = form;
        this.theme = form.theme;
        this.page = page;
        history = installed();
    }

    private List<ReleaseNotes> installed() {
        try {
            PackageInfo info = form.getPackageManager().getPackageInfo(form.getPackageName(), 0);
            long code = Build.VERSION.SDK_INT >= 28 ? info.getLongVersionCode() : info.versionCode;
            if (info.versionName != null) return ReleaseNotes.bundled(info.versionName, code);
        } catch (PackageManager.NameNotFoundException unavailable) {
            // Do not guess the installed version from the latest bundled entry.
        }
        return Collections.emptyList();
    }

    void about(Runnable openHistory) {
        ReleaseNotes current = history.isEmpty() ? null : history.get(0);
        form.add(page, form.label(current == null ? tr("Version unavailable") : current.title(), 16, theme.muted), 8);
        form.add(page, form.label(tr("Nomadus is an unofficial Android app built by fans for the Project N.O.M.A.D. community. It is independent of the project team and has no official endorsement."), 16, theme.ink), 12);
        panel(current, theme.shelfOne, false);
        Button changelog = form.navigation("changelog", tr("Changelog"), R.drawable.settings_forward);
        changelog.setOnClickListener(v -> openHistory.run());
        form.add(page, changelog, 8);
        form.add(page, heading(tr("Project and contact")), 22);
        TextView message = form.label("", 16, theme.error);
        message.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        message.setVisibility(View.GONE);
        link("github", tr("Project on GitHub"), AboutLinks.PROJECT, message);
        link("bluesky", tr("Contact on Bluesky"), AboutLinks.CONTACT, message);
        form.add(page, message, 8);
    }

    void changelog() {
        if (history.isEmpty()) form.add(page, form.label(tr("Version unavailable"), 16, theme.muted), 22);
        for (int i = 0; i < history.size(); i++)
            panel(history.get(i), ReleaseNotes.panelColor(i, theme.shelfOne, theme.shelfTwo, theme.shelfThree), true);
    }

    private TextView heading(String text) {
        TextView heading = form.label(text, 18, theme.ink);
        heading.setTypeface(Typeface.DEFAULT_BOLD);
        if (Build.VERSION.SDK_INT >= 28) heading.setAccessibilityHeading(true);
        return heading;
    }

    private void panel(ReleaseNotes release, int fill, boolean dated) {
        LinearLayout box = form.column();
        GradientDrawable surface = new GradientDrawable();
        surface.setColor(fill);
        surface.setCornerRadius(form.dp(8));
        surface.setStroke(form.dp(1), theme.seam);
        box.setBackground(surface);
        int padding = form.dp(16);
        box.setPadding(padding, padding, padding, padding);
        form.add(box, heading(dated ? release.title() : tr("What’s new")), 0);
        if (dated) form.add(box, form.label(release.date == null ? tr("Release date unavailable") : release.date,
            14, theme.muted), 4);
        if (release == null || release.changes.length == 0) {
            form.add(box, form.label(tr("No release notes are available for this build."), 16, theme.ink), 8);
        } else for (String change : release.changes) {
            LinearLayout row = new LinearLayout(form);
            TextView dot = form.label("•", 16, theme.action);
            dot.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            dot.setGravity(Gravity.CENTER_HORIZONTAL);
            row.addView(dot, form.dp(24), ReaderFormActivity.WRAP);
            TextView text = form.label(change, 16, theme.ink);
            text.setLineSpacing(0, 1.15f);
            row.addView(text, new LinearLayout.LayoutParams(0, ReaderFormActivity.WRAP, 1));
            form.add(box, row, 10);
        }
        form.add(page, box, 22);
    }

    private void link(String tag, String label, String url, TextView message) {
        Button button = form.navigation(tag, label, R.drawable.about_external);
        button.setOnClickListener(v -> {
            String error = open(url);
            if (error == null) {
                message.setVisibility(View.GONE);
                button.setFocusableInTouchMode(true);
                button.requestFocus();
            } else {
                message.setVisibility(View.VISIBLE);
                message.setText(error);
                message.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener() {
                    @Override public boolean onPreDraw() {
                        message.getViewTreeObserver().removeOnPreDrawListener(this);
                        message.requestRectangleOnScreen(new android.graphics.Rect(0, 0,
                            message.getWidth(), message.getHeight()));
                        return true;
                    }
                });
            }
        });
        form.add(page, button, 8);
    }

    private String open(String url) {
        ConnectivityManager manager = form.getSystemService(ConnectivityManager.class);
        NetworkCapabilities caps = manager.getNetworkCapabilities(manager.getActiveNetwork());
        if (!AboutLinks.available(
                caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET),
                caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)))
            return tr("Connect to the internet to open this link.");
        try {
            form.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE));
            return null;
        } catch (ActivityNotFoundException | SecurityException unavailable) {
            return tr("No browser is available to open this link.");
        }
    }
}
