package io.github.zcat_app.nomadus;

import static io.github.zcat_app.nomadus.ReaderText.tr;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.RotateDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.text.SpannableString;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.text.style.StyleSpan;
import android.text.style.UnderlineSpan;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Displays archive text below the player. Disclosure changes only the reader views in this card. */
final class VideoInformationView extends LinearLayout {
    private static final int MATCH = LayoutParams.MATCH_PARENT;
    private static final int WRAP = LayoutParams.WRAP_CONTENT;
    private static final Pattern URL = Pattern.compile("https?://\\S+", Pattern.CASE_INSENSITIVE);
    private static final Pattern SENTENCE_END = Pattern.compile("[.!?](?=\\s)");

    private final ReaderTheme theme;
    private final boolean landscape;
    private final List<LinearLayout> rows = new ArrayList<>();
    private boolean detailsExpanded, descriptionExpanded;
    private ArchiveVideo.Details details;
    private Button summary;
    private String source;
    private TextView fileInfo;
    private LinearLayout facts;

    VideoInformationView(Context context, ReaderTheme theme, boolean landscape) {
        super(context);
        this.theme = theme;
        this.landscape = landscape;
        setOrientation(VERTICAL);
        setVisibility(GONE);
    }

    void restoreDisclosures(boolean detailsExpanded, boolean descriptionExpanded) {
        this.detailsExpanded = detailsExpanded;
        this.descriptionExpanded = descriptionExpanded;
    }

    boolean detailsExpanded() {
        return detailsExpanded;
    }

    boolean descriptionExpanded() {
        return descriptionExpanded;
    }

    void bind(String collection, String title, ArchiveVideo.Details details) {
        this.details = details;
        source = collection;
        rows.clear();
        removeAllViews();
        LinearLayout card = column();
        card.setBackground(shape(theme.shelfOne, theme.edge));
        addView(card, MATCH, WRAP);

        summary = button(theme.ink);
        int vertical = dp(landscape ? 5 : 13);
        summary.setPaddingRelative(dp(13), vertical, dp(14), vertical);
        if (landscape) summary.setMinHeight(dp(50));
        summary.setLineSpacing(dp(4), 1f);
        card.addView(summary, MATCH, WRAP);

        facts = column();
        facts.setPaddingRelative(dp(13), dp(landscape ? 0 : 5), dp(13), dp(landscape ? 5 : 11));
        if (landscape && title != null && !title.isEmpty()) {
            TextView name = text(title, 20, theme.ink);
            name.setTypeface(Typeface.create(theme.titleFont, Typeface.NORMAL));
            name.setPadding(0, 0, 0, dp(5));
            facts.addView(name, MATCH, WRAP);
        }
        fileInfo = text("", 14, theme.ink);
        fileInfo.setVisibility(GONE);
        facts.addView(fileInfo, MATCH, WRAP);
        if (landscape && !details.description.isEmpty()) {
            TextView description = text(details.description, 14, theme.ink);
            description.setPadding(0, dp(5), 0, 0);
            facts.addView(description, MATCH, WRAP);
        }
        addFact(tr("Creator"), details.creator);
        addFact(tr("Published"), details.published);
        if (details.chapters > 0) addFact(tr("Chapters"), ReaderText.number(details.chapters));
        card.addView(facts, MATCH, WRAP);
        summary.setOnClickListener(view -> {
            detailsExpanded = !detailsExpanded;
            updateDetailsDisclosure();
        });
        updateDetailsDisclosure();
        updateDuration(0);

        if (!landscape && !details.description.isEmpty()) addDescription(details.description);
        arrangeFacts(getWidth());
    }

    private void updateDetailsDisclosure() {
        facts.setVisibility(detailsExpanded ? VISIBLE : GONE);
        RotateDrawable marker = new RotateDrawable();
        marker.setDrawable(getContext().getDrawable(R.drawable.article_back).mutate());
        float angle = detailsExpanded ? 90 : 270;
        marker.setFromDegrees(angle);
        marker.setToDegrees(angle);
        marker.setTint(theme.ink);
        marker.setBounds(0, 0, dp(18), dp(18));
        marker.setLevel(10000);
        summary.setCompoundDrawablesRelative(null, null, marker, null);
        summary.setCompoundDrawablePadding(dp(8));
        if (Build.VERSION.SDK_INT >= 30) {
            summary.setStateDescription(detailsExpanded ? tr("Expanded") : tr("Collapsed"));
        } else {
            summary.setContentDescription(ReaderText.format(detailsExpanded ? "%1$s, expanded" : "%1$s, collapsed", summary.getText()));
        }
    }

    void updateFile(String format, long bytes, int tracks) {
        if (fileInfo == null) return;
        fileInfo.setText((format.isEmpty() ? "" : format + " · ") + (tracks == 0 ? DownloadViews.size(bytes)
            : ReaderText.format("%1$s including %2$s", DownloadViews.size(bytes), DownloadViews.trackCount(tracks))));
        fileInfo.setVisibility(VISIBLE);
    }

    void updateDuration(int milliseconds) {
        if (summary == null) return;
        long seconds = details.runtimeSeconds > 0 ? details.runtimeSeconds : milliseconds / 1000L;
        String runtime = duration(seconds);
        String byline = source.isEmpty() || runtime.isEmpty() ? source + runtime : source + " · " + runtime;
        String heading = tr("Video details");
        SpannableString text = new SpannableString(byline.isEmpty() ? heading : heading + (landscape ? "    " : "\n") + byline);
        text.setSpan(new StyleSpan(Typeface.BOLD), 0, heading.length(), 0);
        if (!byline.isEmpty()) {
            int from = text.length() - byline.length();
            text.setSpan(new RelativeSizeSpan(.875f), from, text.length(), 0);
            text.setSpan(new ForegroundColorSpan(theme.muted), from, text.length(), 0);
        }
        summary.setText(text);
        if (Build.VERSION.SDK_INT < 30) {
            summary.setContentDescription(ReaderText.format(detailsExpanded ? "%1$s, expanded" : "%1$s, collapsed", text));
        }
    }

    static String duration(long seconds) {
        List<String> units = new ArrayList<>(3);
        if (seconds >= 3600) units.add(ReaderText.format("%1$d hr", seconds / 3600));
        if (seconds / 60 % 60 != 0) units.add(ReaderText.format("%1$d min", seconds / 60 % 60));
        if (seconds % 60 != 0) units.add(ReaderText.format("%1$d sec", seconds % 60));
        return String.join(" ", units);
    }

    private void addFact(String title, String value) {
        if (value == null || value.isEmpty()) return;
        LinearLayout row = new LinearLayout(getContext());
        row.setGravity(Gravity.TOP);
        row.setPadding(0, dp(3), 0, dp(3));
        row.addView(text(title, 16, theme.ink));
        row.addView(text(value, 16, theme.ink));
        facts.addView(row, MATCH, WRAP);
        rows.add(row);
    }

    @Override protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        super.onSizeChanged(width, height, oldWidth, oldHeight);
        if (width != oldWidth) arrangeFacts(width);
    }

    private void arrangeFacts(int width) {
        if (summary == null || rows.isEmpty()) return;
        boolean stacked = width > 0 && width - dp(26) < summary.getTextSize() * 16;
        int labelWidth = 0;
        for (LinearLayout row : rows) {
            TextView label = (TextView) row.getChildAt(0);
            label.setTypeface(stacked ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            labelWidth = Math.max(labelWidth, (int) Math.ceil(label.getPaint().measureText(label.getText().toString())));
        }
        for (LinearLayout row : rows) {
            row.setOrientation(stacked ? VERTICAL : HORIZONTAL);
            row.getChildAt(0).setLayoutParams(new LayoutParams(stacked ? MATCH : labelWidth + dp(10), WRAP));
            row.getChildAt(1).setLayoutParams(stacked ? new LayoutParams(MATCH, WRAP)
                : new LayoutParams(0, WRAP, 1));
        }
    }

    private void addDescription(String description) {
        TextView heading = text(tr("Description"), 20, theme.ink);
        heading.setTypeface(Typeface.create(theme.titleFont, Typeface.NORMAL));
        if (Build.VERSION.SDK_INT >= 28) heading.setAccessibilityHeading(true);
        addWithTopMargin(heading, dp(16));

        TextView full = text(description, 16, theme.ink);
        full.setLineSpacing(0, 1.28f);
        if (description.length() <= 200) {
            addWithTopMargin(full, dp(5));
            return;
        }
        TextView excerpt = text(excerpt(description), 16, theme.ink);
        excerpt.setLineSpacing(0, 1.28f);
        addWithTopMargin(excerpt, dp(5));

        Button read = button(theme.action);
        read.setTypeface(Typeface.DEFAULT_BOLD);
        read.setPadding(0, 0, dp(8), 0);
        LayoutParams buttonSize = new LayoutParams(WRAP, WRAP);
        buttonSize.topMargin = dp(4);
        addWithTopMargin(full, dp(4));
        addView(read, buttonSize);
        updateDescriptionDisclosure(read, excerpt, full);
        read.setOnClickListener(view -> {
            descriptionExpanded = !descriptionExpanded;
            updateDescriptionDisclosure(read, excerpt, full);
            read.setFocusableInTouchMode(true);
            read.requestFocus();
        });
    }

    private void updateDescriptionDisclosure(Button read, View excerpt, View full) {
        SpannableString label = new SpannableString(descriptionExpanded ? tr("Read less") : tr("Read more"));
        label.setSpan(new UnderlineSpan(), 0, label.length(), 0);
        read.setText(label);
        if (Build.VERSION.SDK_INT >= 30) {
            read.setStateDescription(descriptionExpanded ? tr("Expanded") : tr("Collapsed"));
        }
        excerpt.setVisibility(descriptionExpanded ? GONE : VISIBLE);
        full.setVisibility(descriptionExpanded ? VISIBLE : GONE);
    }

    static String excerpt(String description) {
        String[] paragraphs = description.split("\\r?\\n\\s*\\n");
        String lead = paragraphs[0];
        for (String paragraph : paragraphs) {
            if (URL.matcher(paragraph).replaceAll("").trim().length() > 30) {
                lead = paragraph;
                break;
            }
        }
        if (lead.length() <= 200) return lead;
        lead = lead.substring(0, 200);
        Matcher sentences = SENTENCE_END.matcher(lead);
        int sentence = 0;
        while (sentences.find()) sentence = sentences.end();
        if (sentence > 0) return lead.substring(0, sentence);
        String completeWords = lead.replaceFirst("\\s+\\S*$", "");
        return (completeWords.isEmpty() ? lead : completeWords) + "…";
    }

    private LinearLayout column() {
        LinearLayout view = new LinearLayout(getContext());
        view.setOrientation(VERTICAL);
        return view;
    }

    private void addWithTopMargin(View view, int margin) {
        LayoutParams params = new LayoutParams(MATCH, WRAP);
        params.topMargin = margin;
        addView(view, params);
    }

    private TextView text(String content, int size, int ink) {
        TextView view = new TextView(getContext());
        view.setText(content);
        view.setTextSize(size);
        view.setTextColor(ink);
        return view;
    }

    private Button button(int ink) {
        Button view = new Button(getContext());
        view.setAllCaps(false);
        view.setTypeface(Typeface.DEFAULT);
        view.setTextColor(ink);
        view.setTextSize(16);
        view.setStateListAnimator(null);
        view.setMinHeight(dp(48));
        view.setMinimumHeight(0);
        view.setMinWidth(0);
        view.setMinimumWidth(0);
        view.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        StateListDrawable background = new StateListDrawable();
        background.addState(new int[]{android.R.attr.state_focused}, shape(Color.TRANSPARENT, theme.focus));
        background.addState(new int[0], shape(Color.TRANSPARENT, Color.TRANSPARENT));
        view.setBackground(new RippleDrawable(ColorStateList.valueOf(0x24a0a0a0), background,
            shape(Color.WHITE, Color.WHITE)));
        return view;
    }

    private GradientDrawable shape(int color, int stroke) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(theme.controlRadius));
        shape.setStroke(dp(stroke == theme.focus ? 2 : 1), stroke);
        return shape;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
