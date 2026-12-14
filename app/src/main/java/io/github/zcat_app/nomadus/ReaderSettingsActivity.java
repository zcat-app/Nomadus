package io.github.zcat_app.nomadus;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.accessibility.AccessibilityManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import static io.github.zcat_app.nomadus.ReaderText.tr;

/** Reader preferences stay separate from the originating screen and its navigation state. */
public final class ReaderSettingsActivity extends ReaderFormActivity {
    static final int REQUEST = 9;
    // Accessed only from Activity callbacks on the main thread.
    static final LibraryRefresh<NomadLibrary> refresh = new LibraryRefresh<>();
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private Future<?> request;
    private int generation, position;
    private SharedPreferences prefs;
    private boolean connection, newServer;
    private static final String ABOUT = "About Nomadus", CHANGELOG = "Changelog";
    private String information;
    private int aboutPosition, historyPosition;
    private String draft, feedback = "", focus;
    private ScrollView scroll;
    private TextView status;
    private EditText address;
    private Button submit;

    static void open(Activity origin, String destination) {
        Intent intent = new Intent(origin, ReaderSettingsActivity.class);
        intent.putExtra("origin", destination);
        intent.putExtra("origin-server", origin.getSharedPreferences("reader", MODE_PRIVATE).getString("server", ""));
        origin.startActivityForResult(intent, REQUEST);
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("reader", MODE_PRIVATE);
        theme = ReaderTheme.fromLabel(prefs.getString("theme", "Original"));
        draft = prefs.getString("server", "");
        if (state != null) {
            draft = state.getString("draft", draft);
            connection = state.getBoolean("connection");
            newServer = state.getBoolean("new-server");
            position = state.getInt("position");
            information = state.getString("information");
            aboutPosition = state.getInt("about-position");
            historyPosition = state.getInt("history-position");
            feedback = state.getString("feedback", "");
            focus = state.getString("focus");
        }
        if (Build.VERSION.SDK_INT >= 33)
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(0, this::onBackPressed);
        draw();
        if (state != null && connection && state.getBoolean("connecting")) connect();
    }

    @Override public void onSaveInstanceState(Bundle state) {
        if (connection) draft = address.getText().toString();
        state.putString("draft", draft);
        state.putBoolean("connection", connection);
        state.putBoolean("new-server", newServer);
        state.putInt("position", connection || information != null ? position : scroll.getScrollY());
        state.putString("information", information);
        state.putInt("about-position", ABOUT.equals(information) ? scroll.getScrollY() : aboutPosition);
        state.putInt("history-position", CHANGELOG.equals(information) ? scroll.getScrollY() : 0);
        state.putBoolean("connecting", request != null);
        state.putString("feedback", feedback);
        View current = getCurrentFocus();
        state.putString("focus", focus != null ? focus : current != null ? (String) current.getTag() : null);
        super.onSaveInstanceState(state);
    }

    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getKeyCode() != KeyEvent.KEYCODE_ESCAPE) return super.dispatchKeyEvent(event);
        if (event.getAction() == KeyEvent.ACTION_UP && !event.isCanceled()) onBackPressed();
        return true;
    }

    @Override public void onBackPressed() {
        if (information != null) {
            boolean history = CHANGELOG.equals(information);
            information = history ? ABOUT : null;
            focus = history ? "changelog" : "about";
            draw();
        } else if (connection) {
            cancel();
            draft = address.getText().toString();
            leaveConnection("");
        } else if (newServer) {
            // A different library must never inherit search, maps or bookmarks from the old one.
            startActivity(new Intent(this, NativeReaderActivity.class)
                .putExtra("connection-changed", true).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP));
            finish();
        } else finish();
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == 1) {
            focus = "bookmarks";
            draw();
        }
    }

    private void leaveConnection(String result) {
        getSystemService(InputMethodManager.class).hideSoftInputFromWindow(address.getWindowToken(), 0);
        connection = false;
        focus = "connection";
        feedback = result;
        draw();
    }

    private void draw() {
        LinearLayout root = column();
        root.setBackgroundColor(theme.paper);
        LinearLayout header = column();
        header.setBackgroundColor(theme.mast);
        String origin = CHANGELOG.equals(information) ? ABOUT
            : connection || information != null ? "Settings" : getIntent().getStringExtra("origin");
        String destination = tr(origin);
        Button back = control(destination, theme.mast, theme.brand, theme.mark, theme.mast);
        back.setTag("back");
        back.setContentDescription(ReaderText.backToScreen(origin));
        back.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.article_back, 0, 0, 0);
        back.setCompoundDrawableTintList(ColorStateList.valueOf(theme.brand));
        back.setCompoundDrawablePadding(dp(6));
        back.setTypeface(Typeface.DEFAULT_BOLD);
        back.setMinHeight(dp(60));
        back.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        header.addView(back, MATCH, WRAP);
        back.setOnClickListener(v -> onBackPressed());
        if (theme == ReaderTheme.DAYLIGHT) {
            View edge = new View(this);
            edge.setBackgroundColor(theme.seam);
            header.addView(edge, MATCH, dp(1));
        }
        root.addView(header, MATCH, WRAP);
        // Constrain the viewport before measuring the page and its weighted rows.
        // Adding side padding after layout clips the first frame on wide displays.
        scroll = new ScrollView(this) {
            @Override protected void onMeasure(int widthSpec, int heightSpec) {
                int width = Math.min(MeasureSpec.getSize(widthSpec), dp(608));
                super.onMeasure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY), heightSpec);
            }
        };
        LinearLayout.LayoutParams viewport = new LinearLayout.LayoutParams(MATCH, 0, 1);
        viewport.gravity = Gravity.CENTER_HORIZONTAL;
        root.addView(scroll, viewport);
        LinearLayout page = column();
        page.setFocusableInTouchMode(true);
        page.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        int width = Math.min(608, getResources().getConfiguration().screenWidthDp);
        int padding = dp(width <= 350 ? 12 : 16);
        page.setPadding(padding, dp(16), padding, dp(24));
        scroll.addView(page, new android.widget.FrameLayout.LayoutParams(MATCH, WRAP, Gravity.CENTER_HORIZONTAL));
        String title = information != null ? information : connection ? "Connection" : "Settings";
        TextView heading = label(tr(title), 26, theme.ink);
        heading.setTypeface(Typeface.create(theme.titleFont, Typeface.NORMAL));
        if (Build.VERSION.SDK_INT >= 28) heading.setAccessibilityHeading(true);
        add(page, heading, 0);
        if (CHANGELOG.equals(information)) new AboutPage(this, page).changelog();
        else if (ABOUT.equals(information)) {
            new AboutPage(this, page).about(() -> {
                aboutPosition = scroll.getScrollY();
                historyPosition = 0;
                information = CHANGELOG;
                draw();
            });
        } else if (connection) drawConnection(page);
        else {
            boolean stack = width <= 336 * getResources().getConfiguration().fontScale;
            preference(page, "theme", tr("Theme"), tr(theme.label), stack, 24);
            preference(page, "language", tr("Interface language"), ReaderText.selected().name, stack, 8);
            add(page, label(tr("Articles and videos stay in their original language."), 14, theme.muted), 8);
            if (!"Connection".equals(origin)) {
                Button open = navigation("connection", tr("Connection"), R.drawable.settings_forward);
                open.setOnClickListener(v -> {
                    position = scroll.getScrollY();
                    feedback = "";
                    connection = true;
                    draw();
                });
                add(page, open, 16);
                if (!prefs.getString("server", "").isEmpty()) {
                    Button transfer = navigation("bookmarks", tr("Bookmarks"), R.drawable.settings_forward);
                    transfer.setOnClickListener(v -> {
                        position = scroll.getScrollY();
                        startActivityForResult(new Intent(this, TransferActivity.class), 1);
                    });
                    add(page, transfer, 8);
                }
            }
            Button about = navigation("about", tr(ABOUT), R.drawable.settings_forward);
            about.setOnClickListener(v -> {
                position = scroll.getScrollY();
                aboutPosition = 0;
                information = ABOUT;
                draw();
            });
            add(page, about, "Connection".equals(origin) ? 16 : 8);
            if (!"Connection".equals(origin)) {
                status = label(feedback, 14, theme.muted);
                status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
                add(page, status, 8);
            }
        }
        setContentView(root);
        page.requestFocus();
        root.getViewTreeObserver().addOnTouchModeChangeListener(touch -> {
            View current = getCurrentFocus();
            if (current instanceof Button && current.getOnFocusChangeListener() != null)
                current.getOnFocusChangeListener().onFocusChange(current, true);
        });
        readerBars(root, header, theme);
        String target = focus;
        focus = null;
        page.post(() -> {
            if (!page.isAttachedToWindow()) return;
            if (!connection) scroll.scrollTo(0, CHANGELOG.equals(information) ? historyPosition
                : ABOUT.equals(information) ? aboutPosition : position);
            View destinationView = target == null ? null : root.findViewWithTag(target);
            if (destinationView != null) restore(destinationView);
            else if (getSystemService(AccessibilityManager.class).isTouchExplorationEnabled())
                heading.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null);
        });
    }

    private void restore(View view) {
        if (getSystemService(AccessibilityManager.class).isTouchExplorationEnabled())
            view.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null);
        else {
            // Keep the initiating control as the next keyboard starting point without
            // forcing Android out of touch mode after a tap.
            view.setFocusableInTouchMode(true);
            view.requestFocus();
        }
    }

    private void preference(LinearLayout page, String key, String title, String value, boolean stack, int gap) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(stack ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView caption = label(title, 16, theme.ink);
        caption.setTypeface(Typeface.DEFAULT_BOLD);
        Button choice = control(value, theme.field, theme.ink, theme.focus, theme.edge);
        choice.setTag(key);
        choice.setId(View.generateViewId());
        choice.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        choice.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, R.drawable.settings_expand, 0);
        choice.setCompoundDrawableTintList(ColorStateList.valueOf(theme.ink));
        choice.setContentDescription(ReaderText.format("%1$s, %2$s", title, value));
        caption.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        row.addView(caption, new LinearLayout.LayoutParams(stack ? MATCH : 0, WRAP, stack ? 0 : .54f));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(stack ? MATCH : 0, WRAP, stack ? 0 : .46f);
        if (stack) params.topMargin = dp(4);
        else params.setMarginStart(dp(8));
        row.addView(choice, params);
        choice.setOnClickListener(v -> choose(choice, key, title));
        add(page, row, gap);
    }

    private void choose(Button button, String key, String title) {
        boolean appearance = key.equals("theme");
        String[] options = appearance ? new String[]{tr("Original"), tr("Daylight"), tr("Night")} : ReaderLanguage.names();
        int selected = appearance ? theme.ordinal() : ReaderText.selected().ordinal();
        int style = theme == ReaderTheme.NIGHT ? android.R.style.Theme_Material_Dialog_Alert
            : android.R.style.Theme_Material_Light_Dialog_Alert;
        AlertDialog picker = new AlertDialog.Builder(this, style).setTitle(title)
            .setSingleChoiceItems(options, selected, (dialog,index) -> {
                dialog.dismiss();
                if (index == selected) return;
                position = scroll.getScrollY();
                focus = key;
                feedback = "";
                if (appearance) {
                    theme = ReaderTheme.values()[index];
                    prefs.edit().putString("theme", theme.label).apply();
                    draw();
                } else {
                    String locale = ReaderLanguage.values()[index].tag;
                    prefs.edit().putString("language", locale).apply();
                    ReaderText.select(locale);
                    recreate();
                }
            }).setNegativeButton(tr("Cancel"), null).create();
        picker.setOnDismissListener(dialog -> {
            if (button.isAttachedToWindow()) restore(button);
        });
        if (!appearance) {
            // The framework title caps wrapping at two lines. Long language titles
            // need to wrap independently of the scrollable choices at large type.
            TextView heading = new TextView(picker.getContext());
            heading.setText(title);
            heading.setTextSize(20);
            heading.setTypeface(Typeface.DEFAULT_BOLD);
            heading.setPaddingRelative(dp(24), dp(22), dp(24), dp(12));
            picker.setCustomTitle(heading);
        }
        picker.show();
        if (!appearance && !button.isInTouchMode()) {
            // Initial keyboard focus can reset the list to its first row during layout.
            // Restore the checked row once, without moving touch or accessibility focus.
            ListView choices = picker.getListView();
            choices.post(() -> {
                if (picker.isShowing() && choices.hasFocus() && !choices.isInTouchMode()
                        && !getSystemService(AccessibilityManager.class).isTouchExplorationEnabled()) {
                    choices.setSelection(selected);
                }
            });
        }
    }

    private void drawConnection(LinearLayout page) {
        add(page, label(tr("Join the same Wi-Fi as NOMAD."), 14, theme.muted), 24);
        TextView caption = label(tr("Server address"), 16, theme.ink);
        caption.setTypeface(Typeface.DEFAULT_BOLD);
        add(page, caption, 16);
        address = new EditText(this);
        address.setTag("address");
        address.setId(View.generateViewId());
        caption.setLabelFor(address.getId());
        address.setTextColor(theme.ink);
        address.setTextSize(16);
        address.setSingleLine(true);
        address.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        address.setImeOptions(EditorInfo.IME_ACTION_GO);
        address.setText(draft);
        address.setBackground(surface(theme.field, theme.edge, theme.focus));
        address.setPadding(dp(12), dp(8), dp(12), dp(8));
        address.setMinHeight(dp(48));
        address.setOnEditorActionListener((v, action, event) -> {
            if (action != EditorInfo.IME_ACTION_GO) return false;
            connect();
            return true;
        });
        add(page, address, 8);
        status = label(feedback, 16, theme.ink);
        status.setTypeface(Build.VERSION.SDK_INT >= 28
            ? Typeface.create(Typeface.DEFAULT, 600, false) : Typeface.DEFAULT_BOLD);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        status.setVisibility(feedback.isEmpty() ? View.GONE : View.VISIBLE);
        add(page, status, 8);
        submit = control(tr("Connect"), theme.action, theme.onAction,
            theme.onAction, theme.action);
        submit.setGravity(Gravity.CENTER);
        submit.setTypeface(Typeface.DEFAULT_BOLD);
        submit.setTag("connect");
        submit.setOnClickListener(v -> connect());
        add(page, submit, 8);
    }

    private void connect() {
        if (request != null) return;
        draft = address.getText().toString();
        final URI server;
        try {
            server = NomadAddress.parse(draft);
        } catch (URISyntaxException invalid) {
            failed(tr("Check the address. Try a server name or an address like 10.0.0.8:8080."));
            return;
        }
        if (Build.VERSION.SDK_INT >= 37 && checkSelfPermission(Manifest.permission.ACCESS_LOCAL_NETWORK)
                != PackageManager.PERMISSION_GRANTED) {
            failed(tr("Local network access is off. Allow Nearby devices for Nomadus, then reconnect."));
            return;
        }
        int attempt = ++generation;
        address.setEnabled(false);
        submit.setEnabled(false);
        status.setVisibility(View.VISIBLE);
        status.setTextColor(theme.ink);
        status.setText(tr("Connecting…"));
        getSystemService(InputMethodManager.class).hideSoftInputFromWindow(address.getWindowToken(), 0);
        request = worker.submit(() -> {
            try {
                NomadLibrary discovered = NomadLibrary.discover(server);
                runOnUiThread(() -> {
                    if (generation != attempt || isFinishing() || isDestroyed()) return;
                    request = null;
                    draft = server.toString();
                    newServer = !draft.equals(getIntent().getStringExtra("origin-server"));
                    refresh.publish(getTaskId(), server, discovered);
                    prefs.edit().putString("server", draft).apply();
                    leaveConnection(tr("Connected to your library."));
                });
            } catch (InterruptedException stopped) {
                Thread.currentThread().interrupt();
            } catch (java.io.IOException | org.json.JSONException failure) {
                runOnUiThread(() -> {
                    if (generation == attempt && !isFinishing() && !isDestroyed())
                        failed(tr("Could not reach NOMAD. Check the address and connect to its Wi-Fi, then try again."));
                });
            }
        });
    }

    private void failed(String reason) {
        request = null;
        status.setVisibility(View.VISIBLE);
        status.setText(feedback = reason);
        address.setEnabled(true);
        submit.setEnabled(true);
        address.requestFocus();
        TextView message = status;
        message.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener() {
            @Override public boolean onPreDraw() {
                message.getViewTreeObserver().removeOnPreDrawListener(this);
                if (connection && message == status && message.isAttachedToWindow())
                    scroll.scrollTo(0, Math.max(0, Math.min(address.getTop() - dp(8),
                        message.getBottom() + dp(8) - scroll.getHeight())));
                return true;
            }
        });
    }

    private void cancel() {
        generation++;
        if (request != null) request.cancel(true);
        request = null;
    }

    @Override public void onDestroy() {
        cancel();
        worker.shutdownNow();
        super.onDestroy();
    }

}
