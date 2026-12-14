package io.github.zcat_app.nomadus;

import static io.github.zcat_app.nomadus.ReaderText.tr;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.accessibility.AccessibilityManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.IOException;
import java.util.Set;
import java.util.function.Consumer;

import io.github.zcat_app.nomadus.BookmarkCollections.Group;

/** Dialogs edit a private draft. Back from the checklist discards even newly created groups. */
final class CollectionDialogs {
    private static final int MATCH = -1, WRAP = -2;
    private final Activity host;
    private final ReaderTheme theme;
    private final View opener;
    private final BookmarkCollections draft;
    private final Consumer<String> done;

    CollectionDialogs(Activity host, ReaderTheme theme, View opener, BookmarkCollections draft, Consumer<String> done) {
        this.host = host;
        this.theme = theme;
        this.opener = opener;
        this.draft = draft;
        this.done = done;
    }

    private DownloadViews page(String title) {
        return page(title, opener);
    }

    private DownloadViews page(String title, View origin) {
        DownloadViews ui = new DownloadViews(host, theme, origin, title);
        ui.content.setBackground(ui.shape(theme.paper, 15, false));
        return ui;
    }

    // Keep the previous controls, scroll and pending edits, but only draw one dialog over Saved.
    private DownloadViews child(DownloadViews parent, View trigger, String title) {
        parent.dialog.hide();
        DownloadViews next = page(title, null);
        next.dialog.setOnCancelListener(ignored -> {
            if (host.isFinishing() || host.isDestroyed()) return;
            parent.dialog.show();
            trigger.post(() -> {
                if (host.getSystemService(AccessibilityManager.class).isTouchExplorationEnabled())
                    trigger.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null);
                else trigger.requestFocusFromTouch();
            });
        });
        return next;
    }

    private LinearLayout row(DownloadViews ui, boolean first) {
        View divider = new View(host);
        divider.setBackgroundColor(theme.edge);
        LinearLayout.LayoutParams rule = new LinearLayout.LayoutParams(MATCH, ui.dp(1));
        if (first) rule.topMargin = ui.dp(12);
        ui.content.addView(divider, rule);
        LinearLayout row = new LinearLayout(host);
        row.setMinimumHeight(ui.dp(56));
        row.setGravity(Gravity.CENTER_VERTICAL);
        ui.content.addView(row, MATCH, WRAP);
        return row;
    }

    private Button link(DownloadViews ui, String label) {
        Button button = ui.button(label, false);
        button.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        button.setMinWidth(ui.dp(48));
        button.setPadding(0, ui.dp(6), 0, ui.dp(6));
        return button;
    }

    void browse(String selected, Set<String> live) {
        DownloadViews ui = page(tr("My collections"));
        ui.add(ui.content, ui.text(tr("Choose one to narrow Saved in this library."), 16, theme.muted), 10);
        for (int i = 0; i <= draft.groups.size(); i++) {
            Group group = i < draft.groups.size() ? draft.groups.get(i) : null;
            String id = group == null ? BookmarkCollections.UNFILED : group.id;
            String name = group == null ? tr("Unfiled") : group.name;
            long count = live.stream().filter(key -> draft.matches(id, key)).count();
            LinearLayout row = row(ui, i == 0);
            Button choose = link(ui, (id.equals(selected) ? "✓ " : "") + ReaderText.format("%1$s (%2$d)", name, count));
            choose.setSelected(id.equals(selected));
            choose.setTextColor(theme.ink);
            choose.setTypeface(Typeface.DEFAULT);
            choose.setOnClickListener(v -> {
                ui.dialog.dismiss();
                done.accept(id);
            });
            row.addView(choose, new LinearLayout.LayoutParams(0, WRAP, 1));
            if (group != null) {
                Button edit = link(ui, tr("Edit"));
                edit.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
                edit.setContentDescription(ReaderText.format("Edit %1$s", name));
                edit.setOnClickListener(v -> edit(ui, v, group, selected, live, null, null));
                row.addView(edit, WRAP, WRAP);
            }
        }
        ui.add(ui.content, ui.text(tr("Bookmarks appear here automatically until you add them to a collection."), 16, theme.muted), 2);
        Button create = link(ui, tr("+ New collection"));
        create.setOnClickListener(v -> edit(ui, v, null, selected, live, null, null));
        ui.add(ui.content, create, 0);
        ui.finish(tr("Close"), null, null);
    }

    void organize(String title, String key, String selected) {
        DownloadViews ui = page(tr("Organize bookmark"));
        ui.add(ui.content, ui.text(title, 16, theme.muted), 10);
        for (Group group : draft.groups) {
            CheckBox box = new CheckBox(host);
            box.setText(group.name);
            box.setTextColor(theme.ink);
            box.setTextSize(16);
            box.setButtonTintList(ColorStateList.valueOf(theme.action));
            box.setMinHeight(ui.dp(52));
            box.setPaddingRelative(ui.dp(8), 0, 0, 0);
            box.setChecked(group.members.contains(key));
            box.setOnCheckedChangeListener((control, checked) -> {
                if (checked) group.members.add(key);
                else group.members.remove(key);
            });
            row(ui, group == draft.groups.get(0)).addView(box, MATCH, WRAP);
        }
        Button create = link(ui, tr("+ New collection"));
        create.setOnClickListener(v -> edit(ui, v, null, selected, null, title, key));
        ui.add(ui.content, create, 0);
        ui.finish(tr("Cancel"), tr("Save"), () -> save(selected));
    }

    private void edit(DownloadViews parent, View trigger, Group group, String selected, Set<String> live, String title, String key) {
        DownloadViews ui = child(parent, trigger, tr(group == null ? "New collection" : "Edit collection"));
        TextView label = ui.text(tr("Collection name"), 16, theme.ink);
        ui.add(ui.content, label, 10);
        EditText field = new EditText(host);
        field.setId(View.generateViewId());
        label.setLabelFor(field.getId());
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        field.setSingleLine(true);
        field.setTextColor(theme.ink);
        field.setTextSize(16);
        field.setMinHeight(ui.dp(48));
        field.setPadding(ui.dp(10), 0, ui.dp(10), 0);
        field.setBackground(ui.shape(theme.field, 6, true));
        if (group != null) {
            field.setText(group.name);
            field.setSelection(field.length());
        }
        ui.add(ui.content, field, 6);
        TextView error = ui.text("", 16, theme.error);
        error.setVisibility(View.GONE);
        error.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        ui.add(ui.content, error, 6);
        if (group != null) {
            Button delete = link(ui, tr("Delete collection"));
            delete.setOnClickListener(v -> {
                DownloadViews ask = child(ui, delete, ReaderText.format("Delete “%1$s”?", group.name));
                ask.add(ask.content, ask.text(tr("Your bookmarks and downloads will stay in Saved. Other collections will stay unchanged."), 16, theme.muted), 12);
                Button cancel = ask.finish(tr("Cancel"), tr("Delete"), () -> {
                    draft.groups.remove(group);
                    ui.dialog.dismiss();
                    parent.dialog.dismiss();
                    savedBrowser(group.id.equals(selected) ? null : selected, live);
                });
                cancel.setOnClickListener(button -> ask.dialog.cancel());
                cancel.requestFocusFromTouch();
            });
            ui.add(ui.content, delete, 0);
        }
        // Keep the editor open for validation errors.
        Button cancel = ui.finish(tr("Cancel"), tr(group == null ? "Create" : "Save"), () -> {});
        cancel.setOnClickListener(v -> ui.dialog.cancel());
        Button apply = ui.primaryAction;
        apply.setOnClickListener(v -> {
            String name = BookmarkCollections.normalizeName(field.getText().toString());
            String issue = draft.error(group, name);
            if (issue != null) {
                error.setText(tr(issue));
                error.setVisibility(View.VISIBLE);
                field.requestFocus();
                return;
            }
            if (group != null) group.rename(name);
            else {
                Group added = draft.create(name);
                if (key != null) added.members.add(key);
            }
            ui.dialog.dismiss();
            parent.dialog.dismiss();
            if (key == null) savedBrowser(selected, live);
            else organize(title, key, selected);
        });
        field.setOnEditorActionListener((v, action, event) -> apply.performClick());
        field.requestFocus();
    }

    private void savedBrowser(String selected, Set<String> live) {
        if (save(selected)) browse(selected, live);
    }

    private boolean save(String selected) {
        try {
            draft.save();
            done.accept(selected);
            return true;
        } catch (IOException failure) {
            Toast.makeText(host, tr("Couldn’t update Saved. Try again."), Toast.LENGTH_SHORT).show();
            return false;
        }
    }
}
