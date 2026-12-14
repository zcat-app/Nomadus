package io.github.zcat_app.nomadus;

import static io.github.zcat_app.nomadus.ReaderText.tr;

import android.Manifest;
import android.animation.ValueAnimator;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.RotateDrawable;
import android.graphics.drawable.ShapeDrawable;
import android.graphics.drawable.StateListDrawable;
import android.graphics.drawable.shapes.PathShape;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextWatcher;
import android.text.style.BulletSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.util.AtomicFile;
import android.util.Log;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.accessibility.AccessibilityManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.CheckBox;
import io.github.zcat_app.nomadus.SavedList.Kind;
import io.github.zcat_app.nomadus.SavedList.Availability;
import io.github.zcat_app.nomadus.SavedCategories.Category;
import io.github.zcat_app.nomadus.SavedList.Order;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.json.JSONException;

public final class NativeReaderActivity extends ReaderActivity {
    private static final String LAN = Manifest.permission.ACCESS_LOCAL_NETWORK;
    private static final int REQUEST_LAN = 1;
    private static final int READ_ARTICLE = 2;
    private static final int OPEN_MAPS = 3;

    private static final int READ_MEDICINE_LABEL = 5;
    private static final int OPEN_MEDICINES = 6;
    private static final int READ_SAVED_VIDEO = 7;
    private static final int READ_HOME_SAVED = 8;
    // ReaderSettingsActivity.REQUEST and ReaderHelpActivity.REQUEST use 9 and 10.
    private static final int CONTINUE_ARTICLE = 11;
    private static final String SERVER = "server";
    private static final String THEME = "theme";
    private static final String ASKED = "asked-local-network";
    private static final int MATCH = LinearLayout.LayoutParams.MATCH_PARENT;
    private static final int WRAP = LinearLayout.LayoutParams.WRAP_CONTENT;

    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final ExecutorService labelDetails = Executors.newFixedThreadPool(3);
    private final Map<String, String> manufacturers = new HashMap<>();
    private SearchSession manufacturerSearch;
    private final int moreOptionsId = View.generateViewId();
    private final int homeHeadingId = View.generateViewId();
    private final int mapsTileId = View.generateViewId();
    private final int healthTileId = View.generateViewId();
    private final int homeSearchId = View.generateViewId();
    private final int resultsHeadingId = View.generateViewId();
    private final int queryErrorId = View.generateViewId();
    private Future<?> request;
    private SharedPreferences preferences;
    private ArticleBookmarks bookmarks;
    private VideoBookmarks videoBookmarks;
    private SavedVideos savedVideos, pausedVideosTab;
    private ReaderTheme theme;
    private NomadLibrary library;
    private String addressDraft = "", searchDraft = "", status = "";
    private final Map<SearchSession.Type, PaneViews> lists = new EnumMap<>(SearchSession.Type.class);
    /** The search whose results are on screen. Null on Home and Connect. */
    private SearchSession session;
    /** Results saved across a process restart, waiting until the library is discovered again. */
    private SearchSession restored;
    private String restoredServer = "";
    private boolean results, queryError;
    private String resultsDraft = "";
    private Bundle searchTools = new Bundle();
    private GlobalResults global;
    private ResultsPosition resultsPosition = new ResultsPosition(0, null, null, 0);
    private ResultsPosition pendingResultsPosition;
    private Bundle articleReturn;
    private HomeSaved homeSaved;
    private Bundle savedArticles;
    private final Bundle homeSavedStates = new Bundle();
    private static final String HOME_SAVED = "home-saved";
    private static final String SAVED_LINK = "saved-articles-link";
    private static final String SAVED_UNDO = "saved-undo";
    private static final String BROWSE_GUIDES = "browse-guides";
    private static final String BROWSE_VIDEOS = "browse-videos";
    private static final String SAVED_VIDEOS_LINK = "saved-videos-link";
    private static final String VIDEO_SEARCH_TAB = "video-search-tab";
    private static final String VIDEO_DOWNLOADS_TAB = "video-downloads-tab";
    private static final String VIDEO_DOWNLOADS_LINK = "video-downloads-link";
    private static final String VIDEO_SAVED_TAB = "video-saved-tab";
    private static final String BROWSE_SEARCH = "browse-search";
    private static final String BROWSE_QUERY = "browse-query";
    private final ArrayList<Bundle> browsePages = new ArrayList<>();
    private SearchSession broaderSearch;
    private Bundle broaderState;
    private boolean narrowOpen;
    private int homeScroll;
    private boolean restoreMapsFocus;
    private boolean restoreHealthFocus;
    /** Page reads run here, several at a time. It holds no Activity, so it lives with the process. */
    private static final ExecutorService SOURCES = Executors.newFixedThreadPool(5);
    private final SearchLoader loader = new SearchLoader(SOURCES, this::runOnUiThread);
    /** The library and search kept while a screen is recreated, so a rotation needs no network. */
    private static Kept kept;
    private URI awaitingPermission;
    private boolean home, loading, settingsRecovery, showPermissionSettings, error, addressHelp;
    private boolean connectionFromLibrary, returningToLibrary;
    private int generation;
    private ScrollView scroll;
    private EditText addressField;
    private TextView statusView;
    private Button connectButton, settingsButton, connectionOptions;
    private URI connecting;
    private OnBackInvokedCallback backCallback;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        preferences = getSharedPreferences("reader", MODE_PRIVATE);
        bookmarks = new ArticleBookmarks(this);
        videoBookmarks = new VideoBookmarks(this);
        theme = ReaderTheme.fromLabel(preferences.getString(THEME, ReaderTheme.ORIGINAL.label));
        String saved = preferences.getString(SERVER, "");
        addressDraft = saved;
        if (state != null) {
            addressDraft = state.getString("address", saved);
            searchDraft = state.getString("search", "");
            settingsScroll = state.getInt("settings-scroll", -1);
            status = state.getString("status", "");
            error = state.getBoolean("error");
            addressHelp = state.getBoolean("help");
            showPermissionSettings = state.getBoolean("settings-button");
            settingsRecovery = state.getBoolean("settings-recovery");
            String pending = state.getString("permission");
            if (pending != null) awaitingPermission = URI.create(pending);
            resultsDraft = state.getString("results-query", "");
            if (state.containsKey("search-tools")) searchTools = state.getBundle("search-tools");
            articleReturn = state.getBundle("article-return");
            section = state.getBundle("section");
            ArrayList<String> removed = state.getStringArrayList("removed-editions");
            if (removed != null) removedEditions.addAll(removed);
            savedArticles = state.getBundle("saved-articles");
            if (savedArticles != null && savedArticles.containsKey("return-focus")) {
                savedArticles.putString("focus", savedArticles.getString("return-focus"));
                savedArticles.remove("return-focus");
            }
            Bundle videos = state.getBundle("saved-videos");
            if (videos != null) savedVideos = new SavedVideos(videos);
            Bundle paused = state.getBundle("paused-videos-tab");
            if (paused != null) pausedVideosTab = new SavedVideos(paused);
            Bundle savedHome = state.getBundle("home-saved-states");
            if (savedHome != null) homeSavedStates.putAll(savedHome);
            ArrayList<Bundle> pages = state.getParcelableArrayList("browse-pages");
            if (pages != null) browsePages.addAll(pages);
            broaderState = state.getBundle("broader-state");
            narrowOpen = state.getBoolean("narrow-open");
            if (broaderState != null && saved.equals(state.getString("broader-server"))) {
                broaderSearch = readSearch(broaderSearchFile(), saved);
            }
            resultsPosition = new ResultsPosition(state.getInt("results-scroll", 0), state.getString("results-type"),
                state.getString("results-row"), state.getInt("results-row-offset", 0));
            continueScroll = state.getInt("continue-scroll");
            homeScroll = state.getInt("home-scroll", 0);
            restoreMapsFocus = state.getBoolean("restore-maps-focus");
            restoreHealthFocus = state.getBoolean("restore-health-focus");
            connectionFromLibrary = state.getBoolean("connection-from-library", !state.getBoolean("home") && !saved.isEmpty());
        }
        Kept across = kept;
        kept = null;
        // After a rotation the library and search are still in memory, so nothing is read again.
        if (state != null && across != null && across.server.equals(saved) && permissionGranted()) {
            library = across.library;
            SavedVideos keptVideos = savedVideos == null ? pausedVideosTab : savedVideos;
            if (keptVideos != null) keptVideos.undo = across.savedVideoUndo;
            home = state.getBoolean("home");
            if (home && state.getBoolean("results") && across.session != null) {
                session = across.session;
                results = true;
            }
        }
        if (state != null && session == null) readSavedSearch(state);
        else if (state == null) {
            savedSearchFile().delete();
            broaderSearchFile().delete();
        }
        if (home && !results && restored != null) {
            if (attachRestoredSearch()) results = true;
        }
        if (state == null && getIntent().getBooleanExtra("connection-changed", false)
                && !saved.isEmpty() && permissionGranted()) {
            acceptLibrary(ReaderSettingsActivity.refresh.take(getTaskId(), URI.create(saved)));
            home = library != null;
            if (home && getIntent().getBooleanExtra("transferred", false)) {
                savedArticles = new Bundle();
                savedArticles.putString("server", saved);
                savedArticles.putString("from", "library");
                savedArticles.putString("trigger", HOME_SAVED);
            }
        }
        draw();
        if (awaitingPermission == null && !settingsRecovery) {
            if (state != null && state.getString("connecting") != null) {
                connect(URI.create(state.getString("connecting")), state.getBoolean("returning-to-library"));
            } else if (!home && settingsScroll >= 0 && state != null && !state.getBoolean("home")) {
                // Initial Connection may have neither a saved server nor LAN permission.
                restorePreferencesOrigin();
            } else if (library != null && permissionGranted()) {
                if (settingsScroll >= 0) {
                    if (results && session != null) startReading();
                    restorePreferencesOrigin();
                } else if (results) showResults();
                else if (savedArticles != null) restoreSavedArticles();
                else if (savedVideos != null) savedVideos.restoreFocus();
                else if (browsing()) restoreBrowsePage();
            } else if (!saved.isEmpty() && (state == null || state.getBoolean("home"))) {
                if (permissionGranted()) connect(URI.create(saved));
                else if (!openOffline(URI.create(saved))) permissionMessage();
            }
        }
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        state.putString("address", addressDraft);
        state.putString("search", searchDraft);
        state.putInt("settings-scroll", settingsScroll);
        state.putString("status", status);
        state.putBoolean("error", error);
        state.putBoolean("help", addressHelp);
        state.putBoolean("home", home);
        state.putBoolean("settings-button", showPermissionSettings);
        state.putBoolean("settings-recovery", settingsRecovery);
        state.putBoolean("connection-from-library", connectionFromLibrary);
        if (awaitingPermission != null) state.putString("permission", awaitingPermission.toString());
        if (loading) {
            state.putString("connecting", connecting.toString());
            state.putBoolean("returning-to-library", returningToLibrary);
        }
        state.putInt("continue-scroll", continueScroll);
        state.putInt("home-scroll", homeScroll);
        state.putBoolean("restore-maps-focus", restoreMapsFocus);
        state.putBoolean("restore-health-focus", restoreHealthFocus);
        state.putBoolean("results", results && session != null);
        state.putString("results-query", resultsDraft);
        state.putBundle("search-tools", searchTools);
        if (section != null && home && !results && !section.containsKey("book"))
            section.putInt("scroll", scroll.getScrollY());
        state.putBundle("section", section);
        state.putStringArrayList("removed-editions", new ArrayList<>(removedEditions));
        state.putBundle("article-return", articleReturn);
        state.putBundle("home-saved-states", homeSavedStates);
        if (savedArticles != null) {
            if (home) {
                savedArticles.putInt("scroll", scroll.getScrollY());
                View focused = getCurrentFocus();
                if (focused != null && focused.getTag() instanceof String)
                    savedArticles.putString("focus", (String) focused.getTag());
                else savedArticles.remove("focus");
            }
            state.putBundle("saved-articles", savedArticles);
        }
        if (savedVideos != null) state.putBundle("saved-videos", savedVideos.saveState());
        if (pausedVideosTab != null) state.putBundle("paused-videos-tab", pausedVideosTab.state);
        if (browsing() && home && !results && savedVideos == null) browsePage().putInt("scroll", scroll.getScrollY());
        state.putParcelableArrayList("browse-pages", new ArrayList<>(browsePages));
        state.putBundle("broader-state", broaderState);
        state.putBoolean("narrow-open", narrowOpen);
        if (broaderSearch != null) {
            String server = library == null ? preferences.getString(SERVER, "") : library.server.toString();
            saveSearch(state, broaderSearch, server, broaderSearchFile(), "broader-server");
        }
        ResultsPosition position = results && scroll != null && articleReturn == null && savedArticles == null && savedVideos == null
            ? currentResultsPosition() : resultsPosition;
        state.putInt("results-scroll", position.absolute);
        state.putString("results-type", position.type);
        state.putString("results-row", position.row);
        state.putInt("results-row-offset", position.offset);
        if (results && session != null) saveSearch(state, session, library.server.toString());
        else if (restored != null) saveSearch(state, restored, restoredServer);
        super.onSaveInstanceState(state);
    }

    private AtomicFile savedSearchFile() {
        return new AtomicFile(new File(getFilesDir(), "search-task-" + getTaskId()));
    }

    private AtomicFile broaderSearchFile() {
        return new AtomicFile(new File(getFilesDir(), "browse-parent-task-" + getTaskId()));
    }

    private void saveSearch(Bundle state, SearchSession search, String server) {
        saveSearch(state, search, server, savedSearchFile(), "results-server");
    }

    /** Keeps result rows outside the Binder-sized activity state. The file is private to the app. */
    private void saveSearch(Bundle state, SearchSession search, String server, AtomicFile file, String key) {
        FileOutputStream stream = null;
        try {
            stream = file.startWrite();
            DataOutputStream output = new DataOutputStream(stream);
            output.writeUTF(server);
            search.writeTo(output);
            file.finishWrite(stream);
            state.putString(key, server);
        } catch (IOException failure) {
            if (stream != null) file.failWrite(stream);
            Log.w("NomadusSearch", "Could not save search results", failure);
        }
    }

    private void readSavedSearch(Bundle state) {
        String server = state.getString("results-server");
        if (server == null) {
            // Older activity state stored the results in the Bundle along with the active address.
            if (state.getBoolean("results")) {
                restoredServer = state.getString("address", "");
                restored = SearchSession.restore(state.getByteArray("results-state"));
            }
            return;
        }
        restored = readSearch(savedSearchFile(), server);
        if (restored != null) restoredServer = server;
    }

    private static SearchSession readSearch(AtomicFile file, String server) {
        try (DataInputStream input = new DataInputStream(file.openRead())) {
            return server.equals(input.readUTF()) ? SearchSession.readFrom(input) : null;
        } catch (IOException unavailable) {
            Log.w("NomadusSearch", "Could not restore search results", unavailable);
            return null;
        }
    }

    @Override protected void onResume() {
        super.onResume();
        if (settingsRecovery) {
            settingsRecovery = false;
            if (permissionGranted()) submit();
            else permissionMessage();
        } else if ((home || loading) && !permissionGranted() && !offlineSaved()) {
            cancelConnection();
            String saved = preferences.getString(SERVER, "");
            if (!saved.isEmpty() && openOffline(URI.create(saved))) return;
            home = false;draw();permissionMessage();
        }
    }

    private boolean permissionGranted() {
        return Build.VERSION.SDK_INT < 37 || checkSelfPermission(LAN) == PackageManager.PERMISSION_GRANTED;
    }

    private void submit() {
        if (loading || awaitingPermission != null) return;
        URI address;
        try {
            address = NomadAddress.parse(addressDraft);
        } catch (URISyntaxException invalid) {
            feedback(addressDraft.trim().isEmpty() ? "Enter your NOMAD server address."
                : "Check the address. Try a server name or an address like 10.0.0.8:8080.", true, false);
            if (addressField != null) addressField.requestFocus();
            return;
        }
        if (permissionGranted()) {
            connect(address);
        } else if (preferences.getBoolean(ASKED, false) && !shouldShowRequestPermissionRationale(LAN)) {
            permissionMessage();
        } else {
            awaitingPermission = address;
            preferences.edit().putBoolean(ASKED, true).apply();
            feedback("Allow local network access to open this library.", false, false);
            requestPermissions(new String[]{LAN}, REQUEST_LAN);
        }
    }

    @Override public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(code, permissions, results);
        if (code != REQUEST_LAN) return;
        URI pending = awaitingPermission;
        awaitingPermission = null;
        if (permissionGranted() && pending != null) connect(pending);
        else if (!permissionGranted()) permissionMessage();
        else feedback("", false, false);
    }

    private void permissionMessage() {
        feedback("Local network access is off. Allow Nearby devices for Nomadus, then reconnect.", true, true);
    }

    private void openPermissionSettings() {
        settingsRecovery = true;
        startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", getPackageName(), null)));
    }

    private void connect(URI address) {
        connect(address, false);
    }

    private void connect(URI address, boolean returning) {
        if (!permissionGranted()) { permissionMessage(); return; }
        cancelConnection();
        int attempt = generation;
        loading = true;
        connecting = address;
        returningToLibrary = returning;
        feedback("Connecting…", false, false);
        hideKeyboard();
        request = worker.submit(() -> {
            try {
                NomadLibrary discovered = NomadLibrary.discover(address);
                runOnUiThread(() -> {
                    if (generation != attempt || isFinishing() || isDestroyed()) return;
                    if (!permissionGranted()) { loading = false; permissionMessage(); return; }
                    String previous = preferences.getString(SERVER, "");
                    if (!previous.equals(address.toString())) {
                        searchDraft = "";
                        clearQueryError();
                        homeScroll = 0;
                    }
                    preferences.edit().putString(SERVER, address.toString()).apply();
                    addressDraft = address.toString();
                    acceptLibrary(discovered);
                    if (section != null && !address.toString().equals(section.getString("server"))) section = null;
                    removedEditions.clear();
                    if (savedArticles != null) savedArticles.remove("offline");
                    if (savedArticles != null && !address.toString().equals(savedArticles.getString("server")))
                        savedArticles = null;
                    if (savedVideos != null && !address.toString().equals(savedVideos.server)) savedVideos = null;
                    if (savedVideos != null) savedVideos.reconnected();
                    if (pausedVideosTab != null && !address.toString().equals(pausedVideosTab.server)) pausedVideosTab = null;
                    loading = false;
                    connectionFromLibrary = false;
                    status = "";
                    boolean screenReader = screenReaderActive();
                    home = true;
                    if (attachRestoredSearch()) {
                        results = true;
                        draw();
                        showResults();
                        if (settingsScroll >= 0) restorePreferencesOrigin();
                        return;
                    }
                    draw();
                    if (settingsScroll >= 0) restorePreferencesOrigin();
                    else if (savedArticles != null) restoreSavedArticles();
                    else if (savedVideos != null) savedVideos.restoreFocus();
                    else if (browsing()) restoreBrowsePage();
                    else if (returning) focusHomeMenu();
                    else {
                        getWindow().getDecorView().announceForAccessibility(tr("Your library is open."));
                        if (screenReader) focusForTalkBack(findViewById(homeHeadingId));
                    }
                });
            } catch (InterruptedException stopped) {
                Thread.currentThread().interrupt();
            } catch (IOException | JSONException unreachable) {
                runOnUiThread(() -> {
                    if (generation != attempt || isFinishing() || isDestroyed()) return;
                    loading = false;
                    if (openOffline(address)) return;
                    if (!permissionGranted()) permissionMessage();
                    else feedback("Could not reach NOMAD. Check the address and connect to its Wi-Fi, then try again.", true, false);
                });
            }
        });
    }

    private void feedback(String message, boolean failure, boolean settings) {
        // Retain the translation key so a language change can redraw the same error.
        status = message;
        error = failure;
        connectionCardVisibility();
        showPermissionSettings = settings;
        if (statusView != null) {
            statusView.setText(tr(message));
            statusView.setTextColor(failure ? theme.error : theme.ink);
            statusView.setVisibility(message.isEmpty() ? View.GONE : View.VISIBLE);
        }
        if (settingsButton != null) settingsButton.setVisibility(settings ? View.VISIBLE : View.GONE);
        if (connectionOptions != null) connectionOptions.setEnabled(!loading && awaitingPermission == null);
        if (connectButton != null) {
            connectButton.setEnabled(!loading && awaitingPermission == null);
            connectButton.setText(failure ? tr("Try again") : tr("Connect"));
        }
    }

    private int settingsScroll = -1;

    private void openPreferences() {
        hideKeyboard();
        settingsScroll = scroll.getScrollY();
        String origin = !home ? "Connection" : savedVideos != null ? "Saved videos" : savedArticles != null ? "Saved"
            : results ? "Search results" : browsing() ? "Browse" : "Library";
        ReaderSettingsActivity.open(this, origin);
    }

    private void restorePreferencesOrigin() {
        if (settingsScroll < 0) return;
        int offset = settingsScroll;
        settingsScroll = -1;
        ScrollView viewport = scroll;
        viewport.post(() -> {
            if (viewport != scroll) return;
            View more = findViewById(moreOptionsId);
            if (more != null) {
                if (screenReaderActive()) focusForTalkBack(more);
                else more.requestFocusFromTouch();
            }
            viewport.scrollTo(0, offset);
        });
    }

    private void returnHome() {
        if (!canReturnToLibrary()) return;
        if (library == null) {
            if (!loading || !returningToLibrary) connect(URI.create(preferences.getString(SERVER, "")), true);
            return;
        }
        hideKeyboard();
        cancelConnection();
        discardRestoredSearch();
        home = true;
        connectionFromLibrary = false;
        draw();
        focusHomeMenu();
    }

    private boolean canReturnToLibrary() {
        return permissionGranted() && (library != null || (connectionFromLibrary && !preferences.getString(SERVER, "").isEmpty()));
    }

    private void focusHomeMenu() {
        // Returning to Home resumes at the control that opened Connection.
        View more = findViewById(moreOptionsId);
        if (more == null) return;
        if (screenReaderActive()) focusForTalkBack(more);
        more.requestFocus();
    }

    private void cancelConnection() {
        generation++;
        if (request != null) request.cancel(true);
        request = null;
        connecting = null;
        loading = false;
        returningToLibrary = false;
    }

    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        if (home && (savedArticles != null || section != null || browsing() || global != null) && event.getKeyCode() == KeyEvent.KEYCODE_ESCAPE) {
            if (event.getAction() == KeyEvent.ACTION_UP && !event.isCanceled()) onBackPressed();
            return true;
        }
        return super.dispatchKeyEvent(event);
    }

    /** Android Back: results return to Home with the query kept; Connection returns to the library. */
    @Override public void onBackPressed() {
        if (home && savedVideos != null) savedVideos.back();
        else if (home && savedArticles != null && savedArticles.getBoolean("expanded")) homeSaved.closePanel();
        else if (home && savedArticles != null) leaveSavedArticles();
        else if (global != null && searchTools.getBoolean("expanded")) global.togglePanel();
        else if (results && session != null && session.previousSearch != null) restoreScopedSearch();
        else if (home && section != null) leaveSection();
        else if (results) leaveResults();
        else if (home && browsing()) leaveBrowsePage();
        else if (!home && canReturnToLibrary()) returnHome();
        else super.onBackPressed();
    }

    private void leaveResults() {
        if (!permissionGranted() || library == null) return;
        hideKeyboard();
        if (browsing()) {
            leaveBrowseResults();
            return;
        }
        closeResults();
        home = true;
        draw();
        scroll.post(() -> scroll.scrollTo(0, homeScroll));
        // Back from results lands on the search field the reader came from.
        View field = findViewById(homeSearchId);
        if (field == null) return;
        if (screenReaderActive()) focusForTalkBack(field);
        else if (!getWindow().getDecorView().isInTouchMode()) field.requestFocus();
    }

    @Override protected void onDestroy() {
        if (isChangingConfigurations() && library != null) {
            if (session != null) session.pause();
            SavedVideos keptVideos = savedVideos == null ? pausedVideosTab : savedVideos;
            kept = new Kept(library.server.toString(), library, results ? session : null,
                keptVideos == null ? null : keptVideos.undo);
        } else {
            abandonSearch();
            if (isFinishing()) {
                savedSearchFile().delete();
                clearBrowse();
            }
        }
        cancelConnection();
        cancelCatalogRetry();
        worker.shutdownNow();
        labelDetails.shutdownNow();
        if (Build.VERSION.SDK_INT >= 33 && backCallback != null)
            getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(backCallback);
        super.onDestroy();
    }

    private void draw() {
        continueCard = null;
        addressField = null;
        statusView = null;
        connectButton = null;
        settingsButton = null;
        connectionOptions = null;
        LinearLayout root = column();
        root.setBackgroundColor(theme.paper);
        lists.clear();
        global = null;
        boolean videoTabs = videoTabs();
        if (home && !videoTabs) {
            // A tab can outlive its search only if the saved search cannot be recovered.
            if (savedVideos != null && savedVideos.tabbed) savedVideos = null;
            pausedVideosTab = null;
        }
        LinearLayout header = home && savedVideos != null ? savedVideos.header()
            : videoTabs ? videoToolbar() : masthead();
        root.addView(header, MATCH, WRAP);
        if (videoTabs) root.addView(videoTabBar(), MATCH, WRAP);
        scroll = new ScrollView(this);
        scroll.setClipToPadding(false);
        scroll.setFillViewport(true);
        root.addView(scroll, new LinearLayout.LayoutParams(MATCH, 0, 1));
        float fontScale = getResources().getConfiguration().fontScale;
        BoundedColumn page = new BoundedColumn(home ? 608 : Math.round(544 * fontScale));
        page.setOrientation(LinearLayout.VERTICAL);
        homeSaved = null;
        int padding = dp((videoTabs && compactVideoTabs()) || ((savedArticles != null || section != null || browsing() || globalSearch()) && !showShelfArt()) ? 12 : 16);
        page.setPadding(padding, dp(results && !globalSearch() ? 16 : 18), padding, dp(24));
        // Holding input focus here keeps the keyboard closed on first layout. The page itself
        // is not exposed to accessibility services, so its text stays separately reachable.
        if (globalSearch() || section != null || browsing()) page.setDefaultFocusHighlightEnabled(false);
        page.setFocusableInTouchMode(true);
        page.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        scroll.addView(page, new android.widget.FrameLayout.LayoutParams(MATCH, WRAP, Gravity.TOP | Gravity.CENTER_HORIZONTAL));
        if (home && offlineSaved()) drawContinue(page, library.server.toString());
        if (!home) drawConnection(page);
        else if (savedArticles != null) {
            homeSaved = new HomeSaved();
            homeSaved.drawPage(page, root);
        }
        else if (savedVideos != null) savedVideos.draw(page, root);
        else if (results && session != null) drawResults(page);
        else if (section != null) drawSection(page);
        else if (browsing()) drawBrowse(page);
        else drawHome(page);
        setContentView(root);
        page.requestFocus();
        restoreHomeTile();
        installInsets(root, header);
        if (Build.VERSION.SDK_INT >= 33) installBackHandler();
    }

    private void installInsets(LinearLayout root, LinearLayout header) {
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            root.setOnApplyWindowInsetsListener((view, insets) -> {
                android.graphics.Insets edges = insets.getInsets(WindowInsets.Type.systemBars()
                    | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                root.setPadding(edges.left, 0, edges.right, edges.bottom);
                header.setPadding(0, edges.top, 0, 0);
                return WindowInsets.CONSUMED;
            });
            getWindow().setStatusBarColor(Color.TRANSPARENT);
            getWindow().setNavigationBarColor(Color.TRANSPARENT);
            getWindow().setNavigationBarContrastEnforced(false);
            WindowInsetsController controller = getWindow().getInsetsController();
            if (controller != null) {
                int style = (theme == ReaderTheme.DAYLIGHT ? WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS : 0)
                    | (theme != ReaderTheme.NIGHT ? WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS : 0);
                controller.setSystemBarsAppearance(style,
                    WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS);
            }
            root.requestApplyInsets();
        } else {
            getWindow().setStatusBarColor(theme.mast);
            getWindow().setNavigationBarColor(theme.paper);
            getWindow().getDecorView().setSystemUiVisibility(
                (theme == ReaderTheme.DAYLIGHT ? View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR : 0)
                    | (theme != ReaderTheme.NIGHT ? View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR : 0));
        }
    }

    private void installBackHandler() {
        if (backCallback != null) {
            getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(backCallback);
            backCallback = null;
        }
        if (results || (home && (savedArticles != null || savedVideos != null || section != null || browsing())) || (!home && canReturnToLibrary())) {
            backCallback = this::onBackPressed;
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                OnBackInvokedDispatcher.PRIORITY_DEFAULT, backCallback);
        }
    }

    private boolean globalSearch() {
        return results && session != null && (!session.scoped() || session.editions()) && savedArticles == null;
    }

    private LinearLayout masthead() {
        LinearLayout header = column();
        header.setBackgroundColor(theme.mast);
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        boolean searchScreen = results && savedArticles == null && !globalSearch();
        int verticalPadding = dp(searchScreen || !home ? 0 : 8);
        row.setPadding(dp(16), verticalPadding, dp(16), verticalPadding);
        row.setMinimumHeight(dp(searchScreen ? 48 : home ? 64 : 42));
        if (home && (savedArticles != null || globalSearch() || section != null || (browsing() && savedVideos == null))) {
            String from = globalSearch() || section != null || (browsing() && savedArticles == null) ? "library" : savedArticles.getString("from", "library");
            String destination = offlineSaved() ? "Connection" : "library".equals(from) ? "Library" : "Results";
            if (section != null && (results || section.containsKey("book"))) destination = sectionTitle();
            // Browse titles already include translated shelf names or verbatim source titles.
            String browseParent = null;
            if (results && session != null && session.previousSearch != null && session.scoped()) destination = "Results";
            else if (browsing() && savedArticles == null) {
                if (results && !directBrowseResults()) browseParent = browseTitle(browsePage());
                else if (browsePages.size() > 1) browseParent = browseTitle(browsePages.get(browsePages.size() - 2));
            }
            Button back = readerBack(browseParent == null ? tr(destination) : browseParent, this::onBackPressed);
            back.setContentDescription(browseParent == null ? ReaderText.backToScreen(destination)
                : ReaderText.format("Back to %1$s", browseParent));
            back.setTextColor(theme.brand);
            back.setCompoundDrawableTintList(ColorStateList.valueOf(theme.brand));
            back.setTypeface(Typeface.DEFAULT_BOLD);
            back.setBackground(focusableBackground(theme.mast, theme.mast, theme.mark, theme.brand, 6));
            row.addView(back, WRAP, WRAP);
            row.addView(new View(this), new LinearLayout.LayoutParams(0, 0, 1));
        } else {
            TextView wordmark = text("", 22, theme.brand);
            wordmark.setTypeface(Typeface.create(theme.brandFont, Typeface.NORMAL));
            SpannableString brand = new SpannableString("◧ Nomadus");
            brand.setSpan(new ForegroundColorSpan(theme.mark), 0, 1, 0);
            wordmark.setText(brand);
            wordmark.setContentDescription("Nomadus");
            if (!home) wordmark.setLetterSpacing(-0.03f);
            row.addView(wordmark, new LinearLayout.LayoutParams(0, WRAP, 1));
        }
        addOptions(row);
        header.addView(row, MATCH, WRAP);
        if (theme == ReaderTheme.DAYLIGHT) {
            View rule = new View(this);
            rule.setBackgroundColor(0xffadbed0);
            header.addView(rule, MATCH, dp(1));
        }
        return header;
    }

    private void addOptions(LinearLayout row) {
        Button more = button("⋮", false);
        if (!home) connectionOptions = more;
        more.setContentDescription(tr("More options"));
        more.setTextSize(25);
        more.setTextColor(theme.brand);
        more.setBackground(focusableBackground(theme.mast, theme.mast, theme.mark, theme.brand, 6));
        more.setId(moreOptionsId);
        row.addView(more, dp(48), WRAP);
        more.setOnClickListener(v -> {
            FocusReturn origin = new FocusReturn(v);
            boolean[] chosen = {false};
            int style = theme == ReaderTheme.NIGHT ? android.R.style.Theme_Material : android.R.style.Theme_Material_Light;
            PopupMenu menu = new PopupMenu(new ContextThemeWrapper(this, style), more);
            if (home && globalSearch() && session.editions())
                menu.getMenu().add(0, 3, 0, tr("Search entire library"));
            menu.getMenu().add(0, 1, 1, tr("Settings"));
            if (home && library != null && ((savedArticles != null && HOME_SAVED.equals(savedArticles.getString("trigger")))
                    || (savedArticles == null && section == null && !results && !browsing())))
                menu.getMenu().add(0, 2, 1, tr("Help"));
            menu.setOnMenuItemClickListener(item -> {
                if (!more.isAttachedToWindow() || !more.isEnabled()) return true;
                chosen[0] = true;
                if (item.getItemId() == 3) broadenSearch(true);
                else if (item.getItemId() == 2) {
                    hideKeyboard();
                    settingsScroll = scroll.getScrollY();
                    ReaderHelpActivity.open(this, library.server, savedArticles != null ? "Saved" : "Library");
                } else openPreferences();
                return true;
            });
            // Closing the menu without a choice returns focus to the control that opened it.
            menu.setOnDismissListener(m -> { if (!chosen[0]) origin.restore(moreOptionsId); });
            menu.show();
        });
    }

    private void drawConnection(LinearLayout page) {
        if (canReturnToLibrary()) {
            Button back = textButton(tr("‹  Back to library"));
            back.setOnClickListener(v -> returnHome());
            page.addView(back, MATCH, WRAP);
        }
        add(page, title(tr("Open your library"), 25), 0);
        add(page, text(tr("Join the same Wi-Fi as NOMAD."), 16, theme.ink), 9);
        TextView label = text(tr("Server address"), 16, theme.ink);
        addressField = field("10.0.0.8:8080", addressDraft, InputType.TYPE_TEXT_VARIATION_URI);
        label.setLabelFor(addressField.getId());
        add(page, label, 14);
        add(page, addressField, 6);
        statusView = text("", 16, theme.ink);
        statusView.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        add(page, statusView, 6);
        connectButton = button(tr("Connect"), true);
        connectButton.setOnClickListener(v -> submit());
        add(page, connectButton, 6);
        settingsButton = button(tr("Open Android Settings"), false);
        settingsButton.setOnClickListener(v -> openPermissionSettings());
        add(page, settingsButton, 6);
        drawContinue(page, preferences.getString(SERVER, ""));
        String helpLabel = tr("Where do I find the address?");
        Button help = textButton((addressHelp ? "▾ " : "▸ ") + helpLabel);
        help.setTypeface(Typeface.DEFAULT);
        help.setTextColor(theme.ink);
        help.setPadding(0, dp(8), 0, dp(8));
        help.setContentDescription(helpLabel);
        TextView instructions = text(tr("Ask the person who set up NOMAD for its local web address. You can paste the full address here."), 16, theme.ink);
        instructions.setVisibility(addressHelp ? View.VISIBLE : View.GONE);
        if (Build.VERSION.SDK_INT >= 30) help.setStateDescription(addressHelp ? tr("Expanded") : tr("Collapsed"));
        help.setOnClickListener(v -> {
            addressHelp = !addressHelp;
            help.setText((addressHelp ? "▾ " : "▸ ") + helpLabel);
            if (Build.VERSION.SDK_INT >= 30) help.setStateDescription(addressHelp ? tr("Expanded") : tr("Collapsed"));
            instructions.setVisibility(addressHelp ? View.VISIBLE : View.GONE);
        });
        add(page, help, 0);
        add(page, instructions, 0);
        watchText(addressField, value -> {
            addressDraft = value;
            if (loading) {
                cancelConnection();
                feedback("", false, false);
            } else if (awaitingPermission == null && error) feedback("", false, false);
        });
        addressField.setImeOptions(EditorInfo.IME_ACTION_GO);
        addressField.setOnEditorActionListener((view, action, event) -> {
            if (action != EditorInfo.IME_ACTION_GO) return false;
            submit();return true;
        });
        feedback(status, error, showPermissionSettings);
    }

    private static final String CONTINUE = "continue-reading", CLEAR_POSITION = "clear-reading-position";
    private LinearLayout continueCard;
    private int continueScroll;

    private void drawContinue(LinearLayout page, String server) {
        if (server.isEmpty()) return;
        ReadingPosition position = ReadingPosition.read(getNoBackupFilesDir(), server);
        if (position == null) return;
        LinearLayout card = continueCard = new LinearLayout(this);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setBackground(rounded(theme.field, theme.seam, 11, 1));
        card.setPadding(dp(1), dp(1), dp(1), dp(1));
        LinearLayout open = column();
        open.setTag(CONTINUE);
        open.setFocusable(true);
        open.setBackground(focusableBackground(theme.field, theme.field, theme.focus, theme.ink, 10));
        open.setPadding(dp(14), dp(13), dp(8), dp(13));
        TextView label = text(tr("Continue reading"), 15, theme.action);
        label.setTypeface(Typeface.DEFAULT_BOLD);
        open.addView(label);
        TextView title = title(position.title, 21);
        title.setMaxLines(2);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        add(open, title, 2);
        String description = position.source + (position.passage.isEmpty() ? "" : " · " + position.passage);
        TextView detail = text(description, 16, theme.ink);
        detail.setMaxLines(2);
        detail.setEllipsize(android.text.TextUtils.TruncateAt.END);
        add(open, detail, 2);
        open.setContentDescription(ReaderText.format("Continue reading, %1$s, %2$s", position.title, description));
        open.setOnClickListener(v -> continueArticle(server, position, false, false));
        card.addView(open, new LinearLayout.LayoutParams(0, WRAP, 1));
        Button clear = textButton("×");
        clear.setTag(CLEAR_POSITION);
        clear.setGravity(Gravity.CENTER);
        clear.setTextSize(23);
        clear.setTypeface(Typeface.DEFAULT);
        clear.setContentDescription(tr("Clear reading position"));
        clear.setBackground(focusableBackground(theme.field, theme.field, theme.focus, theme.ink, 10));
        clear.setOnClickListener(v -> positionDialog(CLEAR_POSITION, tr("Clear reading position?"),
            ReaderText.format("Remove %1$s from Continue reading in this library. Bookmarks and downloads will stay on this phone.", position.title),
            tr("Cancel"), tr("Clear"), () -> {
                if (ReadingPosition.clear(getNoBackupFilesDir(), server)) {
                    card.setVisibility(View.GONE);
                    continueCard = null;
                    if (home && !offlineSaved()) draw();
                } else Toast.makeText(this, tr("Couldn’t clear reading position."), Toast.LENGTH_SHORT).show();
            }));
        card.addView(clear, dp(54), WRAP);
        add(page, card, home && !offlineSaved() ? 22 : 14);
        connectionCardVisibility();
    }

    private void connectionCardVisibility() {
        if (!home && continueCard != null)
            continueCard.setVisibility(!loading && error && addressDraft.equals(preferences.getString(SERVER, ""))
                ? View.VISIBLE : View.GONE);
    }

    private void positionDialog(String opener, String heading, String message, String cancel, String action, Runnable accepted) {
        hideKeyboard();
        LinearLayout panel = column();
        panel.setPadding(dp(22), dp(23), dp(22), dp(22));
        panel.setBackground(rounded(theme.field, theme.field, 18, 0));
        panel.addView(title(heading, 25));
        add(panel, text(message, 18, theme.ink), 18);
        Button dismiss = textButton(cancel), confirm = textButton(action);
        LinearLayout buttons = new LinearLayout(this);
        buttons.setGravity(Gravity.END);
        for (Button button : new Button[]{dismiss, confirm}) {
            button.setTypeface(Typeface.DEFAULT_BOLD);
            button.setPadding(dp(10), 0, dp(10), 0);
            button.setGravity(Gravity.CENTER);
            button.setBackground(focusableBackground(theme.field, theme.field, theme.focus, theme.ink, 6));
            button.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
            buttons.addView(button, WRAP, WRAP);
        }
        if (dismiss.getMeasuredWidth() + confirm.getMeasuredWidth() > scroll.getWidth() - dp(96))
            buttons.setOrientation(LinearLayout.VERTICAL);
        add(panel, buttons, 12);
        ScrollView container = new ScrollView(this);
        container.addView(panel);
        AlertDialog prompt = dialog().setView(container).create();
        dismiss.setOnClickListener(v -> prompt.dismiss());
        confirm.setOnClickListener(v -> { prompt.dismiss(); accepted.run(); });
        prompt.setOnDismissListener(d -> {
            if (isFinishing() || isDestroyed()) return;
            if (continueCard != null) restoreSavedFocus(opener, null, true, false);
            else if (home && !offlineSaved()) restoreSavedFocus(HOME_SAVED, null, true, false);
            else if (connectButton != null) connectButton.requestFocusFromTouch();
            else if (savedVideos != null && savedVideos.offline) savedVideos.focusActiveTab();
            else restoreSavedFocus("downloads-tab", null, true, false);
        });
        prompt.show();
        prompt.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        prompt.getWindow().setDimAmount(0.4f);
        prompt.getWindow().setLayout(Math.min(dp(480), Math.round(scroll.getWidth() * 0.88f)), WRAP);
    }

    private void continueArticle(String server, ReadingPosition position, boolean beginning, boolean retry) {
        if (!server.equals(preferences.getString(SERVER, "")) || continueCard == null) return;
        hideKeyboard();
        WikiArchive.Copy local = position.wikipedia ? new WikiArchive(getNoBackupFilesDir(), server).find(position.path) : null;
        URI base = home && library != null && permissionGranted() ? library.articleBase() : null;
        if (local != null && position.matches(local.path)) {
            launchPosition(server, position, base == null ? local.base : base, beginning);
        } else if (retry && permissionGranted()) {
            LinearLayout origin = continueCard;
            View button = origin.findViewWithTag(CONTINUE);
            button.setEnabled(false);
            worker.submit(() -> {
                URI service = null;
                boolean missing = false;
                try {
                    service = NomadLibrary.kiwixService(URI.create(server));
                    missing = service == null;
                } catch (IOException | JSONException unavailable) { /* Keep the checkpoint for retry. */ }
                URI found = service;
                boolean absent = missing;
                runOnUiThread(() -> {
                    button.setEnabled(true);
                    if (isDestroyed() || isFinishing() || origin != continueCard || !origin.isShown()) return;
                    if (found != null && permissionGranted()) launchPosition(server, position, found, beginning);
                    else positionProblem(server, position, absent ? NativeArticleActivity.MISSING : NativeArticleActivity.OFFLINE);
                });
            });
        } else if (base == null) {
            positionProblem(server, position, offlineSaved() || !home || !permissionGranted()
                ? NativeArticleActivity.OFFLINE : NativeArticleActivity.MISSING);
        } else launchPosition(server, position, base, beginning);
    }

    private void launchPosition(String server, ReadingPosition position, URI base, boolean beginning) {
        continueScroll = scroll.getScrollY();
        Intent intent = NativeArticleActivity.intent(this, position.wikipedia ? server : null, base,
            position.path, theme, position.source, position.title).putExtra(NativeArticleActivity.LIBRARY, server);
        if (beginning) intent.putExtra(NativeArticleActivity.BEGINNING, true);
        else intent.putExtra(NativeArticleActivity.RESUME, position.anchor);
        startActivityForResult(intent, CONTINUE_ARTICLE);
    }

    private void positionProblem(String server, ReadingPosition position, int reason) {
        if (reason == NativeArticleActivity.CHANGED) {
            positionDialog(CONTINUE, tr("Article updated"),
                tr("We couldn’t find your passage in the updated article. Start at the beginning?"),
                tr("Cancel"), tr("Start at beginning"), () -> continueArticle(server, position, true, !home || offlineSaved()));
        } else {
            boolean offline = reason == NativeArticleActivity.OFFLINE;
            positionDialog(CONTINUE, offline ? tr("You’re offline") : tr("Edition unavailable"),
                offline ? tr("This article isn’t on this phone. Reconnect to your library to continue. Your position is saved.")
                    : ReaderText.format("This edition of %1$s is unavailable in your library. Your position is saved.", position.source),
                tr("Back"), tr("Retry"), () -> continueArticle(server, position, false, true));
        }
    }

    private void drawHome(LinearLayout page) {
        LinearLayout banner = new LinearLayout(this);
        banner.setGravity(Gravity.CENTER_VERTICAL);
        TextView heading = title(tr("Search your library"), 28);
        heading.setId(homeHeadingId);
        banner.addView(heading, new LinearLayout.LayoutParams(0, WRAP, 1));
        if (showShelfArt()) {
            ShelfArt art = new ShelfArt(this, theme, ShelfArt.Motif.VOLUMES);
            LinearLayout.LayoutParams artPosition = new LinearLayout.LayoutParams(dp(100), dp(68));
            artPosition.setMarginStart(dp(12));
            banner.addView(art, artPosition);
        }
        page.addView(banner, MATCH, WRAP);
        EditText search = field(tr("Try water"), searchDraft, 0);
        search.setId(homeSearchId);
        search.setContentDescription(tr("Search your library"));
        search.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        watchText(search, value -> { searchDraft = value; clearQueryError(); });
        Button searchButton = button(tr("Search"), true);
        searchButton.setId(View.generateViewId());
        searchButton.setOnClickListener(v -> search(searchDraft, null));
        search.setOnEditorActionListener((v, action, event) -> {
            if (action != EditorInfo.IME_ACTION_SEARCH) return false;
            search(searchDraft, search);return true;
        });
        add(page, searchForm(search, searchButton), 10);
        add(page, queryErrorView(), 6);
        drawContinue(page, library.server.toString());
        add(page, title(tr("Explore the library"), 21), continueCard == null ? 17 : 10);
        LinearLayout saved = shelf(page, tr("Saved"), tr("Your articles, videos, places and medicine labels"), ShelfArt.Motif.SAVED, 0);
        saved.setTag(HOME_SAVED);
        saved.setOnClickListener(v -> openSavedArticles("library", HOME_SAVED));
        int order = 1;
        if (library.catalogUnavailable || (library.wikipedia && !availableEditions().isEmpty())) {
            LinearLayout wiki = shelf(page, tr("Wikipedia"), tr(library.catalogUnavailable
                ? "Try loading editions again" : "Offline encyclopedia"), ShelfArt.Motif.WIKIPEDIA, order++);
            wiki.setId(wikiTileId);
            wiki.setOnClickListener(v -> enterSection(false));
        }
        if (library.maps || new SavedMapPlaces(this, library.server).hasEntries())
            shelf(page, tr("Maps"), tr("World and regional maps"), ShelfArt.Motif.MAP, order++);
        if (library.guides) {
            LinearLayout guides = shelf(page, tr("Books & guides"), tr("Cooking, repairs and learning"), ShelfArt.Motif.GUIDES, order++);
            guides.setTag(BROWSE_GUIDES);
            guides.setOnClickListener(v -> {
                homeScroll = scroll.getScrollY();
                openBrowsePage(BrowseCatalog.Shelf.GUIDES, null, null);
            });
        }
        if (library.videos || hasSavedVideos()) {
            LinearLayout videos = shelf(page, tr("Videos"), tr("Talks and how-to videos"), ShelfArt.Motif.VIDEOS, order++);
            videos.setTag(BROWSE_VIDEOS);
            videos.setOnClickListener(v -> {
                homeScroll = scroll.getScrollY();
                openBrowsePage(BrowseCatalog.Shelf.VIDEOS, null, null);
            });
        }
        if (library.health || library.labelsUnchecked) {
            LinearLayout health = shelf(page, tr("Health & medicine"), tr("Health guides and medicine information"), ShelfArt.Motif.HEALTH, order++);
            health.setId(healthTileId);
            health.setOnClickListener(v -> enterSection(true));
        }
        if (order == 1) add(page, text(tr("No collections are available yet."), 16, theme.muted), 10);
        for (String problem : library.problems) add(page, text(tr(problem), 16, theme.error), 10);
    }

    private LinearLayout shelf(LinearLayout page, String name, String description, ShelfArt.Motif motif, int order) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(76));
        row.setPadding(dp(16), dp(13), dp(14), dp(13));
        boolean warm = order % 3 == 1 || motif == ShelfArt.Motif.VIDEOS;
        boolean cool = order % 3 == 2 || motif == ShelfArt.Motif.MAP || motif == ShelfArt.Motif.HEALTH;
        int fill = cool ? theme.shelfThree : warm ? theme.shelfTwo : theme.shelfOne;
        int spine = warm ? theme.spine : theme.art;
        row.setBackground(new RippleDrawable(ColorStateList.valueOf(0x22000000), shelfBackground(fill, spine), null));
        row.setElevation(dp(1));
        row.setFocusable(true);
        row.setClickable(true);
        boolean maps = motif == ShelfArt.Motif.MAP;
        row.setId(maps ? mapsTileId : View.generateViewId());
        row.setContentDescription(ReaderText.format("%1$s, %2$s", name, description));
        row.setOnClickListener(maps ? v -> openMaps() : v -> later(v, name));
        boolean illustrated = showShelfArt() || (browsing() && showCompactBrowseArt());
        if (illustrated) row.addView(new ShelfArt(this, theme, motif), dp(48), dp(48));
        LinearLayout titles = column();
        LinearLayout.LayoutParams textPosition = new LinearLayout.LayoutParams(0, WRAP, 1);
        textPosition.setMargins(dp(illustrated ? 12 : 0), 0, dp(10), 0);
        TextView heading = text(name, 18, theme.ink);
        heading.setTypeface(Typeface.create(theme.titleFont, Typeface.NORMAL));
        titles.addView(heading, MATCH, WRAP);
        titles.addView(text(description, 14, theme.ink), MATCH, WRAP);
        titles.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        row.addView(titles, textPosition);
        TextView chevron = text("›", 22, theme.action);
        chevron.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        row.addView(chevron, WRAP, WRAP);
        add(page, row, 8);
        return row;
    }

    /** Apply scroll after keyboard focus, which can move the viewport on Android. */
    private void restoreSavedFocus(String key, Integer position) {
        restoreSavedFocus(key, position, false);
    }

    private void restoreSavedFocus(String key, Integer position, boolean keepFullyVisible) {
        restoreSavedFocus(key, position, keepFullyVisible, true);
    }

    private void restoreSavedFocus(String key, Integer position, boolean keepFullyVisible, boolean focusableInTouchMode) {
        ScrollView viewport = scroll;
        viewport.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override public boolean onPreDraw() {
                viewport.getViewTreeObserver().removeOnPreDrawListener(this);
                if (scroll != viewport) return true;
                int target = position == null ? viewport.getScrollY() : position;
                View view = key == null ? null : viewport.findViewWithTag(key);
                // A tab tap already has an underline. Do not exit touch mode to paint keyboard focus.
                boolean touchTab = viewport.isInTouchMode() && !screenReaderActive()
                    && ("downloads-tab".equals(key) || "saved-tab".equals(key));
                if (view != null && !touchTab) {
                    if (screenReaderActive()) focusForTalkBack(view);
                    else if (focusableInTouchMode) {
                        view.setFocusableInTouchMode(true);
                        view.requestFocus();
                    } else {
                        // Focus the return target without consuming its next touch activation.
                        view.setFocusable(true);
                        view.requestFocusFromTouch();
                    }
                    int top = rowTop(viewport, view);
                    int bottom = top + view.getHeight();
                    if (keepFullyVisible ? top < target || bottom > target + viewport.getHeight()
                            : bottom <= target || top >= target + viewport.getHeight())
                        target = top - Math.max(0, (viewport.getHeight() - view.getHeight()) / 2);
                }
                viewport.scrollTo(0, target);
                return true;
            }
        });
    }

    private void openSavedArticles(String from, String trigger) {
        if (results) resultsPosition = currentResultsPosition();
        String server = library.server.toString();
        Bundle previous = HOME_SAVED.equals(trigger) ? homeSavedStates.getBundle(server) : null;
        savedArticles = previous == null ? new Bundle() : new Bundle(previous);
        savedArticles.putString("server", server);
        savedArticles.putString("from", from);
        savedArticles.putString("trigger", trigger);
        savedArticles.putInt("scroll", 0);
        savedArticles.putInt("parent-scroll", scroll.getScrollY());
        hideKeyboard();
        draw();
        restoreSavedArticles();
    }

    private boolean offlineSaved() {
        return (savedArticles != null && savedArticles.getBoolean("offline"))
            || (savedVideos != null && savedVideos.offline);
    }

    private void acceptLibrary(NomadLibrary discovered) {
        library = discovered;
        if (library != null && !library.catalogUnavailable) {
            preferences.edit().putStringSet("saved-categories-v1:" + library.server,
                SavedCategories.from(library.books).snapshot()).apply();
        }
    }

    private boolean openOffline(URI address) {
        String server = address.toString();
        if (!server.equals(preferences.getString(SERVER, ""))) return false;
        WikiArchive downloads = new WikiArchive(getNoBackupFilesDir(), server);
        boolean articles = !downloads.list().isEmpty();
        boolean videos = !new VideoFiles(getNoBackupFilesDir(), server).list().isEmpty();
        boolean labels = new MedicineBookmarks(getNoBackupFilesDir(), server).hasEntries();
        try {
            labels |= TransferStore.bindings(getNoBackupFilesDir(), server).items.values().stream().anyMatch(x -> x.binding == null);
        } catch (IOException ignored) { }
        if (!articles && !videos && !labels) return false;
        if (section != null) {
            section = null;
            closeResults();
        }
        library = NomadLibrary.offline(address);
        home = true;
        loading = results = false;
        if (videos && ((!articles && !labels) || (savedVideos != null && savedVideos.offline))) {
            if (savedVideos == null || !savedVideos.offline || !server.equals(savedVideos.server))
                savedVideos = new SavedVideos(downloadsState(true));
            savedArticles = null;
            draw();
            savedVideos.restoreFocus();
            return true;
        }
        savedVideos = null;
        if (savedArticles == null || !HOME_SAVED.equals(savedArticles.getString("trigger"))
                || !server.equals(savedArticles.getString("server"))) {
            savedArticles = new Bundle();
            savedArticles.putString("server", server);
            savedArticles.putString("from", "library");
            savedArticles.putString("trigger", HOME_SAVED);
            savedArticles.putBoolean("downloads", articles || videos);
        }
        if (!articles && !videos) savedArticles.putBoolean("downloads", false);
        savedArticles.putBoolean("offline", true);
        draw();
        restoreSavedArticles();
        return true;
    }

    private void leaveSavedArticles() {
        if (offlineSaved()) {
            hideKeyboard();
            library = null;
            home = false;
            connectionFromLibrary = false;
            savedArticles = null;
            draw();
            if (!permissionGranted()) permissionMessage();
            else feedback("Could not reach NOMAD. Check the address and connect to its Wi-Fi, then try again.", true, false);
            return;
        }
        int position = savedArticles.getInt("parent-scroll");
        String trigger = savedArticles.getString("trigger", SAVED_LINK);
        rememberHomeSaved();
        savedArticles = null;
        hideKeyboard();
        draw();
        if (results && session != null) {
            showResults();
            restoreSavedFocus(trigger, null);
        } else restoreSavedFocus(trigger, position);
    }

    private void rememberHomeSaved() {
        if (savedArticles == null || !HOME_SAVED.equals(savedArticles.getString("trigger"))) return;
        Bundle previous = new Bundle(savedArticles);
        previous.putInt("scroll", scroll.getScrollY());
        previous.remove("focus");
        previous.remove("opened");
        previous.remove("opened-index");
        Bundle removed = previous.getBundle("removed");
        if (removed != null && removed.getLong("expires") == Long.MAX_VALUE)
            removed.putLong("expires", SystemClock.elapsedRealtime() + 6500);
        homeSavedStates.putBundle(previous.getString("server"), previous);
    }

    private void restoreSavedArticles() {
        String target = savedArticles.getString("focus");
        int position = savedArticles.getInt("scroll");
        if (SAVED_UNDO.equals(target)) {
            View undo = getWindow().getDecorView().findViewWithTag(SAVED_UNDO);
            if (undo != null) {
                restoreSavedFocus(null, position, true);
                if (screenReaderActive()) focusForTalkBack(undo);
                else {
                    undo.setFocusableInTouchMode(true);
                    undo.requestFocus();
                }
                return;
            }
        }
        if (target != null && scroll.findViewWithTag(target) == null) {
            int index = Math.min(savedArticles.getInt("opened-index", -1), homeSaved.rows.getChildCount() - 1);
            View row = index < 0 ? null : homeSaved.rows.getChildAt(index);
            target = row instanceof LinearLayout ? (String) ((LinearLayout) row).getChildAt(0).getTag() : "saved-filter";
        }
        savedArticles.remove("opened-index");
        if ((target == null || "saved-title".equals(target)) && position == 0) {
            // Touch entry needs no keyboard stop on the heading. On recreation restore
            // the open panel's first control when the previous touch cleared focus.
            if (savedArticles.getBoolean("expanded")) target = savedArticles.getBoolean("status-open")
                ? "saved-type:AVAILABLE" : "saved-type:ARTICLE";
            else if (screenReaderActive()) target = "saved-title";
            else target = scroll.isInTouchMode() ? null : "saved-filter";
        }
        restoreSavedFocus(target, position, target != null && target.startsWith("saved-options:"), false);
    }

    private void savedTabs(LinearLayout page) {
        LinearLayout tabs = new LinearLayout(this);
        tabs.setGravity(Gravity.BOTTOM);
        for (boolean downloads : new boolean[]{false, true}) {
            boolean active = savedArticles.getBoolean("downloads") == downloads;
            Button tab = textButton(downloads ? tr("Downloads") : tr("All saved"));
            tab.setTag(downloads ? "downloads-tab" : "saved-tab");
            tab.setGravity(Gravity.CENTER);
            tab.setSelected(active);
            tab.setTypeface(Typeface.DEFAULT_BOLD);
            tab.setOnClickListener(v -> {
                if (active) return;
                hideKeyboard();
                if (HOME_SAVED.equals(savedArticles.getString("trigger"))) {
                    // A manufacturer query belongs to All saved. Keep each tab's draft, applied
                    // query, order and filters independent when switching between them.
                    Bundle previous = new Bundle();
                    for (String key : new String[]{"query", "applied", "order"})
                        previous.putString(key, savedArticles.getString(key));
                    previous.putInt("types", savedArticles.getInt("types"));
                    previous.putInt("categories", savedArticles.getInt("categories"));
                    previous.putInt("availability", savedArticles.getInt("availability"));
                    previous.putBoolean("expanded", savedArticles.getBoolean("expanded"));
                    previous.putBoolean("status-open", savedArticles.getBoolean("status-open"));
                    savedArticles.putBundle(downloads ? "all-tools" : "download-tools", previous);
                    Bundle next = savedArticles.getBundle(downloads ? "download-tools" : "all-tools");
                    for (String key : new String[]{"query", "applied", "order"}) {
                        if (next != null && next.getString(key) != null) savedArticles.putString(key, next.getString(key));
                        else savedArticles.remove(key);
                    }
                    savedArticles.putInt("types", next == null ? 0 : next.getInt("types"));
                    savedArticles.putInt("categories", next == null ? 0 : next.getInt("categories"));
                    savedArticles.putInt("availability", downloads || next == null ? 0 : next.getInt("availability"));
                    savedArticles.putBoolean("expanded", next != null && next.getBoolean("expanded"));
                    savedArticles.putBoolean("status-open", !downloads && next != null && next.getBoolean("status-open"));
                }
                savedArticles.putBoolean("downloads", downloads);
                savedArticles.putInt("scroll", 0);
                savedArticles.putString("focus", (String) v.getTag());
                savedArticles.putInt("types", SavedList.tabTypes(savedArticles.getInt("types"), downloads));
                draw();
                restoreSavedArticles();
            });
            LinearLayout lane = column();
            lane.addView(tab, MATCH, WRAP);
            View line = new View(this);
            line.setBackgroundColor(active ? theme.action : theme.edge);
            lane.addView(line, MATCH, dp(active ? 3 : 1));
            tabs.addView(lane, new LinearLayout.LayoutParams(0, WRAP, 1));
        }
        add(page, tabs, 12);
    }

    /** Saved and global results share the query field, type selector and ordering controls. */
    private void searchField(LinearLayout page, EditText query, String hint, String actionLabel, Runnable submit, String prefix) {
        android.widget.FrameLayout field = new android.widget.FrameLayout(NativeReaderActivity.this);
        query.setTag(prefix + "-query");
        query.setContentDescription(hint);
        query.setPaddingRelative(dp(12), dp(8), dp(52), dp(8));
        query.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        query.setOnEditorActionListener((view, action, event) -> {
            if (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER) {
                if (event.getAction() == KeyEvent.ACTION_DOWN) submit.run();
                return true;
            }
            if (action != EditorInfo.IME_ACTION_SEARCH) return false;
            submit.run();
            return true;
        });

        field.addView(query, MATCH, WRAP);
        ImageButton go = new ImageButton(NativeReaderActivity.this);
        go.setTag(prefix + "-go");
        go.setContentDescription(actionLabel);
        go.setImageResource(R.drawable.saved_search);
        go.setImageTintList(ColorStateList.valueOf(theme.action));
        go.setBackground(focusableBackground(Color.TRANSPARENT, Color.TRANSPARENT, theme.focus, theme.ink, 8));
        go.setOnClickListener(v -> submit.run());
        field.addView(go, new android.widget.FrameLayout.LayoutParams(dp(48), dp(48), Gravity.END | Gravity.CENTER_VERTICAL));
        add(page, field, 12);
    }

    private abstract class ListTools<T> {
        final Bundle state;
        private final String prefix;
        private ValueAnimator reveal;
        int mask;
        final LinearLayout panel = column(), rows = column();
        final Button filter = button(tr("Filter"), false), sort = textButton("");
        final Map<T, TextView> counts = new LinkedHashMap<>();
        final Map<T, CheckBox> checks = new LinkedHashMap<>();
        final int panelFill = theme == ReaderTheme.ORIGINAL ? theme.shelfOne : theme.mast;
        final int panelInk = theme == ReaderTheme.ORIGINAL ? theme.mast : theme.brand;
        final int panelFocus = theme == ReaderTheme.ORIGINAL ? theme.mast : theme.mark;

        ListTools(Bundle state, String prefix) {
            this.state = state;
            this.prefix = prefix;
            mask = state.getInt("types");
        }

        abstract String choiceLabel(T kind);
        abstract void refresh(String reason);
        abstract void togglePanel();
        abstract void nextOrder();

        boolean checked(T kind) { return (mask & (1 << ((Enum<?>) kind).ordinal())) != 0; }

        int selectedCount() { return Integer.bitCount(mask); }

        void select(T kind, boolean value) {
            int bit = 1 << ((Enum<?>) kind).ordinal();
            mask = value ? mask | bit : mask & ~bit;
            state.putInt("types", mask);
        }

        Button statusTab() { return null; }
        void panelContent(boolean statusOpen) { }
        int selectedFor(T choice) { return selectedCount(); }

        final void tools(LinearLayout page, List<T> choices, String... orders) {
            filter.setTag(prefix + "-filter");
            filter.setMinHeight(dp(50));
            filter.setCompoundDrawablePadding(dp(9));
            filter.setPaddingRelative(dp(4), 0, dp(12), 0);
            filter.setOnClickListener(v -> togglePanel());
            sort.setTag(prefix + "-sort");
            sort.setMinHeight(dp(50));
            sort.setMinWidth(dp(48));
            sort.setMinimumWidth(dp(48));
            sort.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
            // The sort button overlaps the panel's top edge by 1 dp. Only the tab covers that edge.
            sort.setBackground(focusableBackground(Color.TRANSPARENT, Color.TRANSPARENT, theme.focus, theme.ink, 6));
            sort.setPadding(0, 0, 0, 0);
            sort.setTypeface(Typeface.DEFAULT_BOLD);
            sort.setTextColor(theme.action);
            sort.setCompoundDrawablePadding(dp(6));
            sort.setOnClickListener(v -> nextOrder());

            // Reserve the widest labels, so neither selecting a type nor changing order can
            // wrap the sort button between the tab and the panel.
            filter.setTypeface(Typeface.DEFAULT_BOLD);
            float needed = filter.getPaint().measureText(ReaderText.format("Filter (%1$d)", 3)) + dp(22 + 9 + 20 + 6 + 20 + 6);
            float longest = 0;
            for (String label : orders) longest = Math.max(longest, sort.getPaint().measureText(tr(label)));
            int contentWidth = Math.min(608, getResources().getConfiguration().screenWidthDp)
                - (showShelfArt() ? 32 : 24);
            // Keep the approved 12.5 em breakpoint even on Android's nonlinear large-text curve.
            boolean stack = contentWidth <= 200 * getResources().getConfiguration().fontScale
                || needed + longest > dp(contentWidth);
            LinearLayout line = new LinearLayout(NativeReaderActivity.this);
            line.setGravity(Gravity.BOTTOM);
            LinearLayout tabs = line;
            Button status = statusTab();
            boolean paired = true;
            if (status != null) {
                boolean narrow = contentWidth <= 326;
                int padding = dp(narrow ? 5 : 10), gap = dp(narrow ? 2 : 6);
                for (Button tab : new Button[]{filter, status}) {
                    tab.setMinHeight(dp(50));
                    tab.setMinimumWidth(dp(48));
                    tab.setPaddingRelative(padding, 0, padding, 0);
                    tab.setCompoundDrawablePadding(gap);
                }
                float both = filter.getPaint().measureText(ReaderText.format("Filter (%1$d)", 9))
                    + filter.getPaint().measureText(ReaderText.format("Status (%1$d)", 3)) + 4 * padding + 2 * gap + dp(40);
                paired = both <= dp(contentWidth);
                stack = both + longest + dp(34) > dp(contentWidth);
            }
            if (stack) {
                line.setOrientation(LinearLayout.VERTICAL);
                LinearLayout.LayoutParams end = new LinearLayout.LayoutParams(WRAP, WRAP);
                end.gravity = Gravity.END;
                line.addView(sort, end);
                if (status != null) {
                    tabs = new LinearLayout(NativeReaderActivity.this);
                    tabs.setGravity(Gravity.BOTTOM);
                    line.addView(tabs, MATCH, WRAP);
                }
            }
            if (paired) tabs.addView(filter, WRAP, WRAP);
            else tabs.addView(filter, new LinearLayout.LayoutParams(0, WRAP, 1));
            if (status != null) {
                LinearLayout.LayoutParams place = paired ? new LinearLayout.LayoutParams(WRAP, WRAP)
                    : new LinearLayout.LayoutParams(0, WRAP, 1);
                place.setMarginStart(dp(6));
                tabs.addView(status, place);
            }
            if (!stack) {
                line.addView(new View(NativeReaderActivity.this), new LinearLayout.LayoutParams(0, 0, 1));
                line.addView(sort, WRAP, WRAP);
            }
            add(page, line, 4);
            panel.setPaddingRelative(dp(8), dp(4), dp(12), dp(8));
            GradientDrawable background = rounded(panelFill, theme.edge, 8, 1);
            background.setCornerRadii(new float[]{0, 0, dp(8), dp(8), dp(8), dp(8), dp(8), dp(8)});
            panel.setBackground(background);
            boolean sources = !choices.isEmpty() && choices.get(0) instanceof String;
            if (sources && choices.size() > 7) {
                lookup = field(tr("Find a source"), state.getString("lookup", ""), 0);
                lookup.setContentDescription(tr("Find a source"));
                lookup.setTag("source-lookup");
                add(panel, lookup, 4);
                watchText(lookup, value -> {
                    state.putString("lookup", value);
                    displayChoices(true);
                    window.scrollTo(0, 0);
                });
                window = new ScrollView(NativeReaderActivity.this) {
                    @Override public boolean onInterceptTouchEvent(android.view.MotionEvent event) {
                        if (event.getActionMasked() == android.view.MotionEvent.ACTION_DOWN
                                && (canScrollVertically(1) || canScrollVertically(-1)))
                            getParent().requestDisallowInterceptTouchEvent(true);
                        return super.onInterceptTouchEvent(event);
                    }
                };
                window.setFocusable(false);
                window.addView(options, MATCH, WRAP);
                window.setOnScrollChangeListener((view, x, y, oldX, oldY) -> state.putInt("lookup-scroll", y));
                if (state.getBoolean("expanded")) {
                    int previous = state.getInt("lookup-scroll");
                    window.post(() -> { if (state.getBoolean("expanded")) window.scrollTo(0, previous); });
                }
                panel.addView(window, MATCH, WRAP);
                none = text(tr("No matching sources."), 14, panelInk);
                add(panel, none, 2);
            } else panel.addView(options, MATCH, WRAP);
            populateOptions(options, choices);
            TextView hint = text(tr(sources && session.shelf == BrowseCatalog.Shelf.GUIDES
                ? "No selection shows all subjects." : sources
                ? "No selection shows all sources." : "No selection shows all types."), 14, panelInk);
            hint.setPaddingRelative(dp(4), 0, 0, 0);
            add(panel, filterHint(hint), 2);
            if (lookup != null) {
                reset = textButton(tr("Clear selection"));
                reset.setTextColor(panelInk);
                reset.setOnClickListener(v -> {
                    for (T key : checks.keySet()) if (checked(key)) {
                        select(key, false);
                        checks.get(key).setChecked(false);
                    }
                    lookup.setText("");
                    refresh(tr("Showing all sources."));
                });
                addCompact(panel, reset, 2);
            }
            add(page, panel, -1);
            line.setTranslationZ(dp(1));
            rows.setClipChildren(false);
            updatePanel(false);
        }

        // The 22 dp box has a 2 dp gap and 2 dp outer focus ring. The full label remains clickable.
        private Drawable checkboxIndicator() {
            StateListDrawable states = new StateListDrawable();
            for (boolean checked : new boolean[]{true, false}) {
                for (boolean focused : new boolean[]{true, false}) {
                    GradientDrawable ring = rounded(Color.TRANSPARENT, panelFocus, 7, focused ? 2 : 0);
                    ring.setSize(dp(30), dp(30));
                    GradientDrawable square = rounded(checked ? panelInk : panelFill, panelInk, 4, 2);
                    // CompoundButton reapplies its tint when state changes. Paint the stroke
                    // directly and omit the mark entirely from unchecked states.
                    LayerDrawable indicator = new LayerDrawable(checked
                        ? new Drawable[]{ring, square, checkMark()} : new Drawable[]{ring, square});
                    indicator.setPaddingMode(LayerDrawable.PADDING_MODE_STACK);
                    indicator.setLayerInset(1, dp(4), dp(4), dp(4), dp(4));
                    if (checked) indicator.setLayerInset(2, dp(7), dp(7), dp(7), dp(7));
                    states.addState(new int[]{
                        checked ? android.R.attr.state_checked : -android.R.attr.state_checked,
                        focused ? android.R.attr.state_focused : -android.R.attr.state_focused
                    }, indicator);
                }
            }
            return states;
        }

        private Drawable checkMark() {
            Path tick = new Path();
            tick.moveTo(2, 8);
            tick.lineTo(6, 12);
            tick.lineTo(14, 4);
            ShapeDrawable mark = new ShapeDrawable(new PathShape(tick, 16, 16));
            Paint paint = mark.getPaint();
            paint.setColor(panelFill);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(2.5f);
            paint.setStrokeJoin(Paint.Join.ROUND);
            paint.setAntiAlias(true);
            return mark;
        }

        void populateOptions(LinearLayout parent, List<T> choices) {
            for (T kind : choices) parent.addView(choiceRow(kind), MATCH, WRAP);
        }

        TextView filterHint(TextView hint) { return hint; }

        String noSelection(T choice) {
            return tr(choice instanceof String ? "Showing all sources." : "Showing every type.");
        }

        final LinearLayout choiceRow(T kind) {
            LinearLayout choice = new LinearLayout(NativeReaderActivity.this);
            choice.setGravity(Gravity.CENTER_VERTICAL);
            CheckBox box = new CheckBox(NativeReaderActivity.this);
            box.setChecked(checked(kind));
            box.setTag(prefix + "-type:" + kind);
            box.setText(choiceLabel(kind));
            box.setAllCaps(false);
            box.setTextSize(16);
            box.setTextColor(panelInk);
            box.setButtonTintList(null);
            box.setButtonDrawable(checkboxIndicator());
            box.setBackground(null);
            box.setDefaultFocusHighlightEnabled(false);
            box.setPaddingRelative(dp(8), 0, 0, 0);
            box.setMinHeight(dp(48));
            box.setOnClickListener(v -> {
                select(kind, box.isChecked());
                refresh(selectedFor(kind) == 0 ? noSelection(kind)
                    : ReaderText.format("%1$d selected.", selectedFor(kind)));
            });
            TextView count = text("", 16, panelInk);
            count.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            count.setOnClickListener(v -> box.performClick());
            count.setFocusable(false);
            count.setMinHeight(dp(48));
            count.setGravity(Gravity.CENTER_VERTICAL);
            checks.put(kind, box);
            counts.put(kind, count);
            choice.addView(box, new LinearLayout.LayoutParams(0, WRAP, 1));
            choice.addView(count, WRAP, WRAP);
            return choice;
        }

        final LinearLayout options = column();
        private EditText lookup;
        private ScrollView window;
        private TextView none;
        private Button reset;

        final View sourceLookup(boolean open) {
            if (lookup == null || lookup.getVisibility() != View.VISIBLE) return null;
            if (open) return lookup;
            hideKeyboard();
            lookup.setText("");
            window.scrollTo(0, 0);
            return null;
        }

        final void displayChoices(boolean many) {
            String term = many ? state.getString("lookup", "").trim().toLowerCase(Locale.ROOT) : "";
            int visible = 0;
            for (T key : checks.keySet()) {
                boolean show = session.editionChoice((String) key)
                    && choiceLabel(key).toLowerCase(Locale.ROOT).contains(term);
                ((View) checks.get(key).getParent()).setVisibility(show ? View.VISIBLE : View.GONE);
                if (show) visible++;
            }
            if (lookup == null) return;
            lookup.setVisibility(many ? View.VISIBLE : View.GONE);
            reset.setVisibility(many && selectedCount() > 0 ? View.VISIBLE : View.GONE);
            none.setVisibility(many && visible == 0 ? View.VISIBLE : View.GONE);
            int height = getResources().getConfiguration().screenHeightDp;
            window.getLayoutParams().height = many && visible > 5 ? dp(Math.min(310, height * 2 / 5)) : WRAP;
            window.requestLayout();
        }

        final void updatePanel(boolean changed) {
            boolean open = state.getBoolean("expanded");
            boolean animate = changed && ValueAnimator.areAnimatorsEnabled();
            if (reveal != null) reveal.cancel();
            panel.setClipBounds(null);
            panel.setVisibility(open ? View.VISIBLE : View.GONE);
            // TalkBack can cache the clipped bounds when focus enters the newly opened panel.
            if (open && animate && !screenReaderActive()) {
                panel.setClipBounds(new Rect());
                reveal = ValueAnimator.ofFloat(0, 1);
                reveal.setDuration(190);
                reveal.setInterpolator(new android.view.animation.DecelerateInterpolator());
                reveal.addUpdateListener(animation -> {
                    float progress = (float) animation.getAnimatedValue();
                    panel.setClipBounds(progress == 1 ? null :
                        new Rect(0, 0, panel.getWidth(), Math.round(panel.getHeight() * progress)));
                });
                reveal.start();
            }
            Button status = statusTab();
            boolean statusOpen = status != null && open && state.getBoolean("status-open");
            panelContent(statusOpen);
            tabAppearance(filter, open && !statusOpen, animate);
            if (status != null) tabAppearance(status, statusOpen, animate);
        }

        private void tabAppearance(Button filter, boolean open, boolean animate) {
            animate &= filter.isActivated() != open;
            filter.setActivated(open);
            int fill = open ? panelFill : theme.paper;
            int ink = open ? panelInk : theme.action;
            ShapeDrawable marker = disclosureMarker(true);
            marker.getPaint().setColor(ink);
            RotateDrawable chevron = new RotateDrawable();
            chevron.setDrawable(marker);
            chevron.setFromDegrees(0);
            chevron.setToDegrees(180);
            chevron.setBounds(0, 0, dp(16), dp(16));
            filter.setCompoundDrawablesRelative(null, null, chevron, null);
            int level = open ? 10000 : 0;
            if (animate) {
                chevron.setLevel(10000 - level);
                ValueAnimator turn = ValueAnimator.ofInt(10000 - level, level);
                turn.setDuration(150);
                turn.addUpdateListener(animation -> chevron.setLevel((int) animation.getAnimatedValue()));
                turn.start();
            } else chevron.setLevel(level);
            filter.setTextColor(ink);
            StateListDrawable tab = new StateListDrawable();
            for (boolean focused : new boolean[]{true, false}) {
                GradientDrawable shape = rounded(fill, focused ? (open ? panelFocus : theme.mark)
                    : !open ? theme.paper : theme.edge,
                    8, focused ? 2 : 1);
                if (open) shape.setCornerRadii(new float[]{dp(8), dp(8), dp(8), dp(8), 0, 0, 0, 0});
                Drawable tabFace = shape;
                if (open && !focused) {
                    // Clip the bottom stroke where the tab meets the panel.
                    LayerDrawable joined = new LayerDrawable(new Drawable[]{shape});
                    joined.setLayerInset(0, 0, 0, 0, -dp(1));
                    tabFace = joined;
                } else if (!open && state.getBoolean("expanded")) {
                    // The inactive sibling, including its focus ring, must stop above the shared border.
                    LayerDrawable sibling = new LayerDrawable(new Drawable[]{shape});
                    sibling.setLayerInset(0, 0, 0, 0, dp(1));
                    tabFace = sibling;
                }
                tab.addState(focused ? new int[]{android.R.attr.state_focused} : new int[]{}, tabFace);
            }
            filter.setBackground(tab);
            if (Build.VERSION.SDK_INT >= 30) filter.setStateDescription(open ? tr("Expanded") : tr("Collapsed"));
        }

        final void updateOrder(String label, String description, String next, boolean down) {
            filter.setText(selectedCount() == 0 ? tr("Filter") : ReaderText.format("Filter (%1$d)", selectedCount()));
            filter.setTypeface(selectedCount() == 0 ? Typeface.DEFAULT : Typeface.DEFAULT_BOLD);
            sort.setText(tr(label));
            sort.setContentDescription(ReaderText.format("%1$s. Sort by %2$s. Tap to sort by %3$s.", tr(label), tr(description), tr(next)));
            Path arrow = new Path();
            arrow.moveTo(12, down ? 5 : 19);
            arrow.lineTo(12, down ? 19 : 5);
            arrow.moveTo(5, 12);
            arrow.lineTo(12, down ? 19 : 5);
            arrow.lineTo(19, 12);
            ShapeDrawable icon = new ShapeDrawable(new PathShape(arrow, 24, 24));
            icon.setBounds(0, 0, dp(20), dp(20));
            icon.getPaint().setColor(theme.action);
            icon.getPaint().setStyle(Paint.Style.STROKE);
            icon.getPaint().setStrokeWidth(2);
            icon.getPaint().setAntiAlias(true);
            sort.setCompoundDrawablesRelative(icon, null, null, null);
        }
    }

    private final class HomeSaved extends ListTools<Object> {
        private int categories = state.getInt("categories");
        private int availability = state.getInt("availability");
        private final Map<String,TransferFile.Item> pending = new HashMap<>();
        private TextView summary;
        private final Button status = button(tr("Status"), false);
        private final LinearLayout statuses = column();
        private Button clearStatus, clearTypes;

        @Override Button statusTab() {
            return articlesOnly || downloadedOnly ? null : status;
        }

        @Override String choiceLabel(Object choice) {
            if (choice instanceof Availability) return tr(((Availability) choice).label);
            return tr(choice instanceof Category ? ((Category) choice).label : ((Kind) choice).plural);
        }

        @Override boolean checked(Object choice) {
            if (choice instanceof Availability) return (availability & ((Availability) choice).bit()) != 0;
            return choice instanceof Category ? (categories & ((Category) choice).bit()) != 0 : super.checked(choice);
        }

        @Override void select(Object choice, boolean value) {
            if (choice instanceof Availability) {
                int bit = ((Availability) choice).bit();
                availability = value ? availability | bit : availability & ~bit;
                state.putInt("availability", availability);
            } else if (choice instanceof Category) {
                int bit = ((Category) choice).bit();
                categories = value ? categories | bit : categories & ~bit;
                state.putInt("categories", categories);
            } else super.select(choice, value);
        }

        @Override int selectedCount() { return super.selectedCount() + Integer.bitCount(categories); }

        @Override int selectedFor(Object choice) {
            return choice instanceof Availability ? Integer.bitCount(availability) : selectedCount();
        }

        @Override String noSelection(Object choice) {
            return tr(choice instanceof Availability ? "No selection shows all statuses." : "Filters cleared.");
        }

        @Override TextView filterHint(TextView hint) {
            summary = hint;
            return hint;
        }

        @Override void populateOptions(LinearLayout parent, List<Object> choices) {
            if (articlesOnly) {
                super.populateOptions(parent, choices);
                return;
            }
            group(parent, "Type", choices.toArray(), 7);
            divider(parent);
            group(parent, "Library category", Category.values(), 8);
            if (!downloadedOnly) {
                status.setTypeface(Typeface.DEFAULT);
                status.setTag("saved-status");
                status.setOnClickListener(v -> toggle(true));
                for (Availability value : Availability.values()) statuses.addView(choiceRow(value), MATCH, WRAP);
                TextView hint = text(tr("No selection shows all statuses."), 14, panelInk);
                hint.setPaddingRelative(dp(4), 0, 0, 0);
                add(statuses, hint, 8);
                clearStatus = clearButton(true);
                addCompact(statuses, clearStatus, 8);
                add(panel, statuses, 0);
            }
            for (TextView count : counts.values()) count.setPaddingRelative(dp(8), 0, 0, 0);
        }

        private Button clearButton(boolean states) {
            Button reset = textButton(tr(states ? "Clear status" : "Clear filters"));
            reset.setTag(states ? "saved-clear-status" : "saved-clear-types");
            reset.setTypeface(Typeface.DEFAULT_BOLD);
            reset.setTextColor(theme == ReaderTheme.ORIGINAL ? theme.action : panelInk);
            reset.setBackground(focusableBackground(panelFill, panelFill, panelFocus, panelInk, 6));
            reset.setOnClickListener(v -> clearSelection(states));
            return reset;
        }

        private void clearSelection(boolean states) {
            for (Object choice : checks.keySet()) {
                if ((choice instanceof Availability) != states) continue;
                select(choice, false);
                checks.get(choice).setChecked(false);
            }
            refresh(tr(states ? "No selection shows all statuses." : "Filters cleared."));
            restoreSavedFocus(states ? "saved-status" : "saved-filter", scroll.getScrollY(), true, false);
        }

        @Override void panelContent(boolean statusOpen) {
            if (articlesOnly) return;
            if (clearTypes == null) {
                clearTypes = clearButton(false);
                addCompact(panel, clearTypes, 4);
            }
            statuses.setVisibility(statusOpen ? View.VISIBLE : View.GONE);
            options.setVisibility(statusOpen ? View.GONE : View.VISIBLE);
            summary.setVisibility(statusOpen ? View.GONE : View.VISIBLE);
            clearTypes.setVisibility(!statusOpen && selectedCount() > 0 ? View.VISIBLE : View.GONE);
            GradientDrawable surface = rounded(panelFill, theme.edge, 8, 1);
            if (!statusOpen) surface.setCornerRadii(new float[]{0, 0, dp(8), dp(8), dp(8), dp(8), dp(8), dp(8)});
            panel.setBackground(surface);
        }

        private void divider(LinearLayout parent) {
            View divider = new View(NativeReaderActivity.this);
            divider.setBackgroundColor(theme.edge);
            LinearLayout.LayoutParams line = new LinearLayout.LayoutParams(MATCH, dp(1));
            line.topMargin = dp(5);
            line.setMarginStart(dp(4));
            parent.addView(divider, line);
        }

        private void group(LinearLayout parent, String title, Object[] choices, int gap) {
            TextView heading = text(tr(title), 14, panelInk);
            heading.setTypeface(Typeface.DEFAULT_BOLD);
            heading.setPaddingRelative(dp(4), 0, 0, dp(2));
            if (Build.VERSION.SDK_INT >= 28) heading.setAccessibilityHeading(true);
            add(parent, heading, gap);
            int width = Math.min(608, getResources().getConfiguration().screenWidthDp) - (showShelfArt() ? 32 : 24);
            boolean paired = width - 24 >= 18 + 288 * getResources().getConfiguration().fontScale;
            for (int i = 0; i < choices.length; i++) {
                LinearLayout first = choiceRow(choices[i]);
                if (!paired || i + 1 == choices.length) {
                    parent.addView(first, MATCH, WRAP);
                    continue;
                }
                LinearLayout row = new LinearLayout(NativeReaderActivity.this);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.addView(first, new LinearLayout.LayoutParams(0, WRAP, 1));
                LinearLayout.LayoutParams second = new LinearLayout.LayoutParams(0, WRAP, 1);
                second.setMarginStart(dp(14));
                row.addView(choiceRow(choices[++i]), second);
                parent.addView(row, MATCH, WRAP);
            }
        }

        @Override void nextOrder() {
            order = order.next();
            state.putString("order", order.name());
            refresh(ReaderText.format("Sorted by %1$s.", tr(order.description)));
        }

        @Override void togglePanel() { toggle(false); }

        void closePanel() { toggle(state.getBoolean("status-open")); }

        private void toggle(boolean states) {
            boolean open = !state.getBoolean("expanded") || state.getBoolean("status-open") != states;
            Map<String, Integer> before = visiblePositions();
            state.putBoolean("expanded", open);
            state.putBoolean("status-open", open && states);
            updatePanel(true);
            if (!(rows.getChildAt(0) instanceof LinearLayout)) refresh(null);
            if (rows.getChildAt(0) instanceof LinearLayout) {
                LinearLayout.LayoutParams first = (LinearLayout.LayoutParams) rows.getChildAt(0).getLayoutParams();
                first.topMargin = dp(open ? 12 : 8);
                rows.getChildAt(0).setLayoutParams(first);
            }
            String target = states ? (open ? "saved-type:AVAILABLE" : "saved-status")
                : (open ? "saved-type:ARTICLE" : "saved-filter");
            restoreSavedFocus(target, scroll.getScrollY(), true, false);
            slideRows(before);
        }


        HomeSaved() { super(savedArticles, "saved"); }
        private final String server = state.getString("server");
        private final SavedMapPlaces places = new SavedMapPlaces(NativeReaderActivity.this, library.server);
        private final WikiArchive downloads = new WikiArchive(getNoBackupFilesDir(), server);
        private final SavedCategories catalog = state.getBoolean("offline") || library.catalogUnavailable
            ? SavedCategories.cached(preferences.getStringSet("saved-categories-v1:" + server, Collections.emptySet()))
            : SavedCategories.from(library.books);
        private final boolean downloadedOnly = state.getBoolean("downloads");
        private final boolean articlesOnly = SAVED_LINK.equals(state.getString("trigger"));
        private final SavedList.Articles articles = new SavedList.Articles();
        private final List<SavedList.Item> items = new ArrayList<>();
        private final Set<Kind> unreadable = new HashSet<>();
        private final Map<String, VideoFiles.Copy> videoCopies = new LinkedHashMap<>();
        private List<VideoBookmarks.Entry> videos = Collections.emptyList();
        private final MedicineBookmarks medicines = new MedicineBookmarks(getNoBackupFilesDir(), server);
        private List<MedicineBookmarks.Entry> labels = Collections.emptyList();
        private List<SavedMapPlaces.Place> locations = Collections.emptyList();
        private final EditText query = field(tr("Search Saved"), state.getString("query", ""),
            InputType.TYPE_TEXT_VARIATION_FILTER);
        private Order order = Order.valueOf(state.getString("order", articlesOnly ? Order.NEWEST.name() : Order.AZ.name()));


        private BookmarkCollections collections;
        private String selected = state.getString("collection");
        private final Set<String> live = new HashSet<>();
        private final Set<String> explicitEditions = new HashSet<>();
        private final Map<String, String> memberKeys = new HashMap<>();

        private void collectionHeader(LinearLayout page, TextView heading) {
            try {
                collections = new BookmarkCollections(getNoBackupFilesDir(), server);
            } catch (IOException failure) {
                add(page, heading, 0);
                add(page, text(tr("Couldn’t read collections."), 16, theme.error), 8);
                savedTabs(page);
                return;
            }
            LinearLayout header = new LinearLayout(NativeReaderActivity.this);
            header.setGravity(Gravity.CENTER_VERTICAL);
            Button choose = textButton(tr("Collections"));
            choose.setTag("saved-collections");
            choose.setTypeface(Typeface.DEFAULT_BOLD);
            ShapeDrawable marker = disclosureMarker(true);
            marker.getPaint().setColor(theme.action);
            choose.setCompoundDrawablesRelative(null, null, marker, null);
            choose.setCompoundDrawablePadding(dp(6));
            choose.setOnClickListener(this::browse);
            if (heading.getPaint().measureText(heading.getText().toString())
                    + choose.getPaint().measureText(choose.getText().toString()) + dp(78)
                    > dp(getResources().getConfiguration().screenWidthDp)) {
                header.setOrientation(LinearLayout.VERTICAL);
                header.addView(heading, MATCH, WRAP);
            } else header.addView(heading, new LinearLayout.LayoutParams(0, WRAP, 1));
            header.addView(choose, WRAP, WRAP);
            add(page, header, 0);
            savedTabs(page);
            BookmarkCollections.Group group = collections.find(selected);
            if (group == null && !BookmarkCollections.UNFILED.equals(selected)) {
                selected = null;
                state.remove("collection");
                return;
            }
            LinearLayout scope = new LinearLayout(NativeReaderActivity.this);
            scope.setGravity(Gravity.CENTER_VERTICAL);
            scope.setPadding(dp(10), 0, dp(10), 0);
            scope.setBackground(rounded(theme.shelfOne, theme.shelfOne, 8, 0));
            Button name = textButton(group == null ? tr("Unfiled") : group.name);
            name.setTag("saved-scope");
            name.setOnClickListener(this::browse);
            Button clear = textButton(tr("Clear"));
            clear.setOnClickListener(v -> select(null));
            for (Button control : new Button[]{name, clear}) {
                control.setTypeface(Typeface.DEFAULT_BOLD);
                control.setBackground(focusableBackground(theme.shelfOne, theme.shelfOne, theme.focus, theme.ink, 6));
            }
            scope.addView(name, new LinearLayout.LayoutParams(0, WRAP, 1));
            scope.addView(clear, WRAP, WRAP);
            add(page, scope, 12);
        }

        private void select(String id) {
            state.putString("collection", id);
            state.putString("focus", "saved-collections");
            state.putInt("scroll", 0);
            draw();
            restoreSavedArticles();
        }

        private void browse(View opener) {
            try {
                new CollectionDialogs(NativeReaderActivity.this, theme, opener,
                    new BookmarkCollections(getNoBackupFilesDir(), server), this::select).browse(selected, live);
            } catch (IOException failure) { updateFailed(); }
        }

        private void organize(View opener, SavedList.Item item, int index) {
            try {
                new CollectionDialogs(NativeReaderActivity.this, theme, opener,
                    new BookmarkCollections(getNoBackupFilesDir(), server), ignored -> {
                        state.remove("removed");
                        redrawItem(item, index);
                    }).organize(item.title, memberKeys.get(item.key()), selected);
            } catch (IOException failure) { updateFailed(); }
        }

        private void remember(SavedList.Item item, String generation) {
            String key = BookmarkCollections.key(item, generation);
            memberKeys.put(item.key(), key);
            live.add(key);
        }

        void drawPage(LinearLayout page, LinearLayout root) {
            TextView heading = title(tr("Saved"), 26);
            heading.setTag("saved-title");
            heading.setDefaultFocusHighlightEnabled(false);
            collectionHeader(page, heading);
            watchText(query, value -> state.putString("query", value));
            searchField(page, query, tr("Search Saved"), tr("Search saved items"), this::search, "saved");
            List<Object> choices = new ArrayList<>();
            for (Kind kind : Kind.values()) {
                if (articlesOnly && kind != Kind.ARTICLE || downloadedOnly && SavedList.tabTypes(kind.bit(), true) == 0) continue;
                choices.add(kind);
            }
            List<String> orders = new ArrayList<>();
            for (Order value : Order.values()) orders.add(value.label);
            tools(page, choices, orders.toArray(new String[0]));
            readStores(page);
            add(page, rows, 0);
            refresh(null);
            Bundle removed = state.getBundle("removed");
            if (removed != null) {
                boolean savedAgain = Kind.ARTICLE.name().equals(removed.getString("kind"))
                    ? articles.bookmark(removed.getString("path")) != null
                    : items.stream().anyMatch(i -> i.index >= 0 && i.key().equals(removed.getString("key")));
                boolean unlink = removed.containsKey("unlink");
                boolean expired = removed.getLong("expires") <= SystemClock.elapsedRealtime();
                if (expired || (unlink ? collections == null || collections.find(removed.getString("unlink")) == null
                        || !live.contains(removed.getString("member")) : savedAgain))
                    state.remove("removed");
                else drawSavedUndo(root, removed);
            }
        }

        private boolean exactEdition(SavedList.Item item) {
            return !downloadedOnly && explicitEditions.contains(memberKeys.get(item.key()));
        }

        private void readStores(LinearLayout page) {
            int index = 0;
            for (WikiArchive.Copy copy : downloads.list()) articles.addCopy(copy);
            try {
                for (ArticleBookmarks.Entry entry : bookmarks.read(server))
                    articles.addBookmark(new SavedList.Item(Kind.ARTICLE, entry.path, entry.title, entry.source,
                        entry.savedAt, index++));
            } catch (JSONException | ClassCastException failure) {
                unreadable.add(Kind.ARTICLE);
                add(page, text(tr("Couldn’t read Saved articles."), 16, theme.error), 8);
            }
            for (SavedList.Item item : articles.rows(false))
                if (item.index >= 0) remember(item, Long.toString(item.savedAt));
            items.addAll(articles.rows(downloadedOnly));
            try {
                for (TransferFile.Item entry : TransferStore.bindings(getNoBackupFilesDir(), server).items.values()) {
                    if (entry.explicitEdition) explicitEditions.add(entry.binding);
                    if (entry.binding != null || articlesOnly) continue;
                    SavedList.Item item = entry.pending();
                    pending.put(item.key(), entry);
                    memberKeys.put(item.key(), entry.member());
                    live.add(entry.member());
                    if (!downloadedOnly) items.add(item);
                }
            } catch (IOException failure) {
                add(page, text(tr("Couldn’t update Saved. Try again."), 16, theme.error), 8);
            }
            if (articlesOnly) return;
            List<VideoFiles.Copy> localVideos = videoFiles().list();
            for (VideoFiles.Copy copy : localVideos)
                videoCopies.put(VideoBookmarks.key(copy.source.archive, copy.source.path), copy);
            Set<String> included = new HashSet<>();
            try {
                videos = videoBookmarks.list(server);
                index = 0;
                for (VideoBookmarks.Entry entry : videos) {
                    SavedList.Item saved = new SavedList.Item(Kind.VIDEO, entry.key(), entry.title, entry.source, entry.savedAt, index);
                    remember(saved, entry.saveId == null ? Long.toString(entry.savedAt) : entry.saveId);
                    if (!downloadedOnly || videoCopies.containsKey(entry.key())) {
                        items.add(new SavedList.Item(Kind.VIDEO, entry.key(), entry.title, entry.source,
                            downloadedOnly ? videoCopies.get(entry.key()).savedAt : entry.savedAt, index));
                        included.add(entry.key());
                    }
                    index++;
                }
            } catch (IOException failure) {
                unreadable.add(Kind.VIDEO);
                add(page, text(tr("Couldn’t read Saved videos."), 16, theme.error), 8);
            }
            for (Map.Entry<String, VideoFiles.Copy> entry : videoCopies.entrySet()) {
                VideoFiles.Copy copy = entry.getValue();
                if (!included.contains(entry.getKey()))
                    items.add(new SavedList.Item(Kind.VIDEO, entry.getKey(), copy.source.title,
                        copy.source.collection, copy.savedAt, -1));
            }
            try {
                labels = medicines.read();
                index = 0;
                for (MedicineBookmarks.Entry label : labels) {
                    SavedList.Item item = new SavedList.Item(Kind.MEDICINE, label.set, label.title, label.manufacturer,
                        label.savedAt, index++);
                    remember(item, Long.toString(item.savedAt));
                    if (!downloadedOnly) items.add(item);
                }
            } catch (IOException failure) {
                unreadable.add(Kind.MEDICINE);
                add(page, text(tr("Couldn’t read Saved medicine labels."), 16, theme.error), 8);
            }
            try {
                locations = places.read();
                index = 0;
                for (SavedMapPlaces.Place place : locations) {
                    SavedList.Item item = new SavedList.Item(Kind.PLACE, place.id, place.name, place.regionLabel(library.regions), place.savedAt, index++);
                    remember(item, place.id);
                    if (!downloadedOnly) items.add(item);
                }
            } catch (JSONException | ClassCastException failure) {
                unreadable.add(Kind.PLACE);
                add(page, text(tr("Couldn’t read Saved places."), 16, theme.error), 8);
            }
        }

        private void search() {
            hideKeyboard();
            String applied = query.getText().toString().trim();
            state.putString("applied", applied);
            refresh(applied.isEmpty() ? tr("Search cleared.") : tr("Search applied."));
        }

        private int membership(SavedList.Item item) {
            TransferFile.Item entry = pending.get(item.key());
            if (entry != null && entry.path != null) return catalog.forPath(entry.path, entry.archiveId);
            switch (item.kind) {
                case ARTICLE: return catalog.forPath(item.id, null);
                case VIDEO:
                    if (item.index >= 0) {
                        VideoBookmarks.Entry video = videos.get(item.index);
                        return catalog.forPath(video.path, video.archiveId);
                    }
                    VideoFiles.Copy copy = videoCopies.get(item.id);
                    return catalog.forPath(copy.source.path, copy.source.archive);
                case MEDICINE: return Category.HEALTH.bit();
                default: return Category.UNKNOWN.bit();
            }
        }

        @Override void refresh(String reason) {
            String applied = state.getString("applied", "");
            List<SavedList.Item> scoped = collections == null ? items : collections.scope(items, memberKeys, selected);
            SavedList result = new SavedList(scoped, applied, mask, order, categories, this::membership, availability);
            if (!articlesOnly) summary.setText(ReaderText.quantity(ReaderText.Count.MATCHES, result.rows.size())
                + " · " + tr("Leave a group empty to include all."));
            if (statusTab() != null) {
                status.setText(availability == 0 ? tr("Status") : ReaderText.format("Status (%1$d)", Integer.bitCount(availability)));
                clearStatus.setVisibility(availability == 0 ? View.GONE : View.VISIBLE);
            }
            if (clearTypes != null) clearTypes.setVisibility(!state.getBoolean("status-open") && selectedCount() > 0
                ? View.VISIBLE : View.GONE);
            updateOrder(order.label, order.description, order.next().description, order == Order.AZ || order == Order.NEWEST);
            for (Object choice : checks.keySet()) {
                int n = choice instanceof Availability ? result.availabilityCounts[((Availability) choice).ordinal()]
                    : choice instanceof Category ? result.categoryCounts[((Category) choice).ordinal()]
                    : result.counts[((Kind) choice).ordinal()];
                boolean missing = unreadable.contains(choice);
                String count = missing ? "(—)" : "(" + ReaderText.number(n) + ")";
                counts.get(choice).setText(count);
                String group = choice instanceof Availability ? tr("Status") : choice instanceof Category ? tr("Library category") : tr("Type");
                checks.get(choice).setContentDescription(articlesOnly
                    ? ReaderText.format("%1$s %2$s", choiceLabel(choice), missing ? tr("unavailable") : count)
                    : ReaderText.format("%1$s %2$s, %3$s", choiceLabel(choice), missing ? tr("unavailable") : count, group));
            }
            rows.removeAllViews();
            int index = 0;
            for (SavedList.Item item : result.rows) drawItem(item, index++);
            if (result.rows.isEmpty()) {
                boolean filtered = selectedCount() != 0 || availability != 0 || !applied.isEmpty();
                if (unreadable.isEmpty())
                    add(rows, text(filtered ? tr("No matching saved items.")
                        : selected != null ? tr(downloadedOnly ? "No downloads in this view."
                            : BookmarkCollections.UNFILED.equals(selected) ? "No unfiled bookmarks." : "No bookmarks in this collection.")
                        : downloadedOnly ? articlesOnly ? tr("No downloads yet. Open an article’s menu to download it.")
                            : tr("No downloads yet. Open an article’s or video’s menu to download it.")
                        : tr("Nothing saved here yet. Bookmark an article, video or medicine label, or save a place on the map."), 16, theme.muted), 13);
                if (availability != 0 && !state.getBoolean("status-open")) {
                    Button clear = textButton(tr("Clear status"));
                    clear.setOnClickListener(v -> clearSelection(true));
                    rows.addView(clear, WRAP, WRAP);
                }
                if ((selectedCount() != 0 || !applied.isEmpty())
                        && (articlesOnly || !state.getBoolean("expanded") || state.getBoolean("status-open") || selectedCount() == 0)) {
                    Button clear = textButton(tr("Clear filters"));
                    clear.setTag("saved-clear");
                    clear.setPaintFlags(clear.getPaintFlags() | Paint.UNDERLINE_TEXT_FLAG);
                    clear.setTypeface(Build.VERSION.SDK_INT >= 28
                        ? Typeface.create(Typeface.DEFAULT, 600, false) : Typeface.DEFAULT_BOLD);
                    clear.setOnClickListener(v -> {
                        query.setText("");
                        state.remove("applied");
                        mask = categories = 0;
                        state.putInt("types", 0);
                        state.remove("categories");
                        for (Object choice : checks.keySet())
                            if (!(choice instanceof Availability)) checks.get(choice).setChecked(false);
                        refresh(tr("Filters cleared."));
                        query.requestFocus();
                    });
                    rows.addView(clear, WRAP, WRAP);
                }
            }
            if (reason != null) {
                fadeIn(rows, 140);
                rows.announceForAccessibility(reason + " " + ReaderText.quantity(ReaderText.Count.ITEMS, index)
                    + (unreadable.isEmpty() ? "" : " " + tr("Some saved items are unavailable.")));
            }
        }

        // Animate only rows that remain visible. Never slide a distant restored row through the list.
        private Map<String, Integer> visiblePositions() {
            Map<String, Integer> positions = new HashMap<>();
            // Keep each card and its overflow action at their final accessibility bounds.
            if (!ValueAnimator.areAnimatorsEnabled() || screenReaderActive()) return positions;
            for (int i = 0; i < rows.getChildCount(); i++) {
                View card = rows.getChildAt(i);
                if (!(card instanceof LinearLayout)) continue;
                int y = rowTop(scroll, card) - scroll.getScrollY();
                if (y < scroll.getHeight() && y + card.getHeight() > 0)
                    positions.put((String) ((LinearLayout) card).getChildAt(0).getTag(), y);
            }
            return positions;
        }

        private void slideRows(Map<String, Integer> before) {
            if (before.isEmpty()) return;
            rows.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
                @Override public boolean onPreDraw() {
                    rows.getViewTreeObserver().removeOnPreDrawListener(this);
                    if (homeSaved != HomeSaved.this) return true;
                    for (int i = 0; i < rows.getChildCount(); i++) {
                        View card = rows.getChildAt(i);
                        if (!(card instanceof LinearLayout)) continue;
                        Integer old = before.get(((LinearLayout) card).getChildAt(0).getTag());
                        if (old == null) continue;
                        int y = rowTop(scroll, card) - scroll.getScrollY();
                        if (y + card.getHeight() <= 0 || y >= scroll.getHeight()) continue;
                        card.setTranslationY(old - y);
                        card.animate().translationY(0).setDuration(150).start();
                    }
                    return true;
                }
            });
        }

        private void fadeIn(View view, int duration) {
            if (!ValueAnimator.areAnimatorsEnabled()) return;
            view.setAlpha(.55f);
            view.animate().alpha(1).setDuration(duration).start();
        }

        private void drawItem(SavedList.Item item, int index) {
            boolean video = item.kind == Kind.VIDEO, place = item.kind == Kind.PLACE;
            WikiArchive.Copy copy = item.kind == Kind.ARTICLE ? articles.download(item.id, exactEdition(item)) : null;
            VideoFiles.Copy clip = video ? videoCopies.get(item.id) : null;
            boolean local = copy != null || clip != null;
            LinearLayout card = new LinearLayout(NativeReaderActivity.this);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setBackground(mixedCard(index));
            card.setElevation(dp(1));
            card.setPaddingRelative(dp(5), dp(1), dp(2), dp(1));
            LinearLayout open = new LinearLayout(NativeReaderActivity.this);
            open.setMinimumHeight(dp(74));
            open.setGravity(Gravity.CENTER_VERTICAL);
            open.setTag(item.key());
            open.setPaddingRelative(dp(11), dp(10), 0, dp(10));
            open.setFocusable(true);
            open.setBackground(focusableBackground(Color.TRANSPARENT, Color.TRANSPARENT, theme.focus, theme.ink, 6));
            if (showShelfArt()) {
                View medallion = medallion(video ? SearchSession.Icon.VIDEOS : place ? SearchSession.Icon.MAP
                    : item.kind == Kind.MEDICINE ? SearchSession.Icon.HEALTH
                    : item.id.startsWith("/content/wikipedia_") ? SearchSession.Icon.WIKIPEDIA : SearchSession.Icon.BOOK);
                open.addView(medallion, dp(48), dp(48));
            }
            String description = tr(item.kind.label) + (item.source.isEmpty() ? "" : " · " + item.source)
                + (local ? " · " + tr("On this phone").replace(' ', '\u00a0') : "");
            LinearLayout names = column();
            TextView title = text(item.title, 18, theme.ink);
            title.setTypeface(Typeface.create(theme.titleFont, Typeface.NORMAL));
            names.addView(title, MATCH, WRAP);
            add(names, text(description, 14, theme.ink), 3);
            if (item.availability != Availability.AVAILABLE) {
                TextView badge = text(tr(item.availability.label), 14, theme.error);
                badge.setTypeface(Typeface.DEFAULT_BOLD);
                add(names, badge, 3);
                description += ", " + tr(item.availability.label);
            }
            names.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            LinearLayout.LayoutParams namePosition = new LinearLayout.LayoutParams(0, WRAP, 1);
            namePosition.setMarginStart(showShelfArt() ? dp(12) : 0);
            open.addView(names, namePosition);
            open.setContentDescription(ReaderText.format("%1$s, %2$s", item.title, description));
            open.setOnClickListener(v -> open(item, index));
            card.addView(open, new LinearLayout.LayoutParams(0, WRAP, 1));

            Button more = button("⋮", false);
            more.setPadding(0, 0, 0, 0);
            more.setTextSize(23);
            more.setTextColor(theme.action);
            more.setId(View.generateViewId());
            more.setTag("saved-options:" + item.key());
            more.setContentDescription(item.kind == Kind.MEDICINE && !item.source.isEmpty()
                ? ReaderText.format("More options for %1$s, %2$s", item.title, item.source)
                : ReaderText.format("More options for %1$s", item.title));
            more.setBackground(focusableBackground(Color.TRANSPARENT, Color.TRANSPARENT, theme.focus, theme.ink, 6));
            more.setOnClickListener(v -> {
                FocusReturn origin = new FocusReturn(more);
                int style = theme == ReaderTheme.NIGHT ? android.R.style.Theme_Material
                    : android.R.style.Theme_Material_Light;
                PopupMenu menu = new PopupMenu(new ContextThemeWrapper(NativeReaderActivity.this, style), more, Gravity.END);
                if (pending.containsKey(item.key()))
                    menu.getMenu().add(0, 5, 0, tr("Check availability"));
                if (item.index >= 0 && collections != null) {
                    menu.getMenu().add(0, 3, 0, tr("Organize bookmark"));
                    if (collections.find(selected) != null)
                        menu.getMenu().add(0, 4, 1, tr("Remove from this collection"));
                }
                if (local) menu.getMenu().add(0, 2, 2, tr("Remove download"));
                if (item.index >= 0) menu.getMenu().add(0, 0, 3, tr("Remove from Saved"));
                else if (!unreadable.contains(item.kind)) menu.getMenu().add(0, 1, 3, tr("Add bookmark"));
                menu.setOnMenuItemClickListener(option -> {
                    if (option.getItemId() == 5) open(item, index);
                    else if (option.getItemId() == 3) organize(more, item, index);
                    else if (option.getItemId() == 4) unlink(item);
                    else if (option.getItemId() == 0) BookmarkRemoval.confirm(NativeReaderActivity.this, theme, more,
                        item.title + (item.source.isEmpty() ? "" : " · " + item.source), local,
                        () -> remove(item.kind == Kind.ARTICLE && !pending.containsKey(item.key()) ? articles.bookmark(item.id) : item));
                    else if (option.getItemId() == 2) {
                        long bytes = clip == null ? copy.file.length() : clip.bytes;
                        DownloadViews.confirmRemoval(NativeReaderActivity.this, theme, more, item.title, bytes,
                            item.index >= 0, () -> {
                                boolean deleted = clip == null ? downloads.remove(item.id) : videoFiles().remove(clip);
                                if (deleted) redrawItem(item, index);
                                else Toast.makeText(NativeReaderActivity.this,
                                    tr("Couldn’t remove download."), Toast.LENGTH_SHORT).show();
                            });
                    } else try {
                        boolean added = video
                            ? videoBookmarks.save(server, new VideoBookmarks.Entry(clip.source.archive,
                                clip.source.path, clip.source.title, clip.source.collection))
                            : bookmarks.change(server, new ArticleBookmarks.Entry(item.id, item.title, item.source),
                                Integer.MAX_VALUE, true);
                        if (added) redrawItem(item, index);
                        else updateFailed();
                    } catch (IOException failure) { updateFailed(); }
                    return true;
                });
                menu.setOnDismissListener(ignored -> {
                    if (more.isAttachedToWindow()) origin.restore(more.getId());
                });
                menu.show();
            });
            card.addView(more, dp(48), WRAP);
            add(rows, card, index == 0 && state.getBoolean("expanded") ? 12 : 8);
        }

        private void redrawItem(SavedList.Item item, int index) {
            state.putInt("scroll", scroll.getScrollY());
            state.putString("focus", "saved-options:" + item.key());
            state.putInt("opened-index", index);
            draw();
            restoreSavedArticles();
        }

        private void open(SavedList.Item item, int index) {
            if (state.containsKey("opened")) return;
            Intent intent;
            if (pending.containsKey(item.key())) {
                intent = new Intent(NativeReaderActivity.this, TransferActivity.class)
                    .putExtra("pending", pending.get(item.key()).id);
            } else if (item.kind == Kind.MEDICINE) {
                intent = NativeMedicineLabelActivity.savedIntent(NativeReaderActivity.this,
                    URI.create(server), labels.get(item.index), theme);
            } else if (item.kind == Kind.PLACE) {
                intent = MapReaderActivity.savedPlaceIntent(NativeReaderActivity.this, library, theme, item.id);
            } else if (item.kind == Kind.VIDEO) {
                VideoFiles.Copy clip = videoCopies.get(item.id);
                VideoBookmarks.Entry entry = item.index >= 0 ? videos.get(item.index) : new VideoBookmarks.Entry(
                    clip.source.archive, clip.source.path, clip.source.title, clip.source.collection);
                Book archive = BrowseCatalog.byId(library.books, entry.archiveId);
                if (clip == null && (archive == null || !entry.path.startsWith(archive.path + "/") || library.articleBase() == null)) {
                    unavailable(item);
                    return;
                }
                intent = NativeVideoActivity.intent(NativeReaderActivity.this, server, library.articleBase(),
                    entry.archiveId, entry.path, theme, entry.source, entry.title, true);
                intent.putExtra("from-home-saved", true).putExtra("offline", offlineSaved());
            } else {
                if (library.articleBase() == null && articles.download(item.id, exactEdition(item)) == null) {
                    unavailable(item);
                    return;
                }
                intent = NativeArticleActivity.intent(NativeReaderActivity.this, server, library.articleBase(),
                    item.id, theme, item.source, item.title);
                if (exactEdition(item)) intent.putExtra(NativeArticleActivity.EXACT_EDITION, true);
            }
            state.putInt("scroll", scroll.getScrollY());
            state.putString("opened", item.key());
            state.putInt("opened-index", index);
            hideKeyboard();
            startActivityForResult(intent, READ_HOME_SAVED);
        }

        private void unavailable(SavedList.Item item) {
            AlertDialog unavailable = dialog().setMessage(tr("This collection is unavailable."))
                .setPositiveButton(tr("OK"), null).create();
            unavailable.setOnDismissListener(ignored -> restoreSavedFocus(item.key(), null, true, false));
            unavailable.show();
        }

        private void unlink(SavedList.Item item) {
            Bundle removed = new Bundle();
            removed.putString("unlink", selected);
            removed.putString("member", memberKeys.get(item.key()));
            removed.putString("key", item.key());
            removed.putString("title", item.title);
            removed.putLong("expires", SystemClock.elapsedRealtime() + 9000);
            change(removed, false);
        }

        private void remove(SavedList.Item item) {
            Bundle removed = new Bundle();
            removed.putLong("expires", SystemClock.elapsedRealtime() + 9000);
            removed.putBoolean("bookmark-only", item.kind == Kind.ARTICLE && articles.download(item.id, exactEdition(item)) != null);
            removed.putString("key", item.key());
            removed.putString("kind", item.kind.name());
            removed.putString("path", item.id);
            removed.putString("title", item.title);
            removed.putString("source", item.source);
            removed.putLong("savedAt", item.savedAt);
            removed.putInt("index", item.index);
            if (pending.containsKey(item.key())) {
                TransferFile transfer = new TransferFile();
                TransferFile.Item entry = pending.get(item.key());
                transfer.items.put(entry.id, entry);
                try { removed.putByteArray("pending", transfer.encode(true)); }
                catch (IOException failure) { updateFailed(); return; }
            } else if (item.kind == Kind.MEDICINE) {
                removed.putString("label-row", labels.get(item.index).row);
            } else if (item.kind == Kind.VIDEO) {
                VideoBookmarks.Entry video = videos.get(item.index);
                removed.putBoolean("bookmark-only", videoCopies.containsKey(item.id));
                removed.putLong("savedAt", video.savedAt);
                removed.putString("archive", video.archiveId);
                removed.putString("path", video.path);
                removed.putString("saveId", video.saveId);
            } else if (item.kind == Kind.PLACE) {
                try {
                    removed.putString("place", locations.get(item.index).json().toString());
                } catch (JSONException failure) {
                    updateFailed();
                    return;
                }
            }
            change(removed, false);
        }

        private void updateFailed() {
            Toast.makeText(NativeReaderActivity.this, tr("Couldn’t update Saved. Try again."), Toast.LENGTH_SHORT).show();
        }

        void change(Bundle removed, boolean restore) {
            int index = removed.getInt("index");
            String path = removed.getString("path"), title = removed.getString("title"), source = removed.getString("source");
            long savedAt = removed.getLong("savedAt");
            try {
                if (removed.containsKey("unlink")) {
                    BookmarkCollections draft = new BookmarkCollections(getNoBackupFilesDir(), server);
                    BookmarkCollections.Group group = draft.find(removed.getString("unlink"));
                    String key = removed.getString("member");
                    if (group == null || !live.contains(key)) { updateFailed(); return; }
                    if (restore) group.members.add(key);
                    else group.members.remove(key);
                    draft.save();
                } else if (removed.containsKey("pending")) {
                    TransferFile transfer = TransferFile.parse(removed.getByteArray("pending"), true);
                    TransferStore.changePending(getNoBackupFilesDir(), server, transfer.items.values().iterator().next(), restore);
                } else switch (Kind.valueOf(removed.getString("kind"))) {
                    case MEDICINE:
                        medicines.change(new MedicineBookmarks.Entry(path, removed.getString("label-row"),
                            title, source, savedAt), index, restore);
                        break;
                    case VIDEO:
                        VideoBookmarks.Entry video = new VideoBookmarks.Entry(removed.getString("archive"), path,
                            title, source, removed.getString("saveId"), savedAt);
                        if (restore) videoBookmarks.restoreOne(server, video, index);
                        else videoBookmarks.remove(server, Collections.singleton(video.key()));
                        break;
                    case PLACE:
                        places.change(SavedMapPlaces.decode(new org.json.JSONObject(removed.getString("place"))), index, restore);
                        break;
                    case ARTICLE:
                        if (!bookmarks.change(server, new ArticleBookmarks.Entry(path, title, source, savedAt), index, restore)) {
                            updateFailed();
                            return;
                        }
                }
            } catch (IOException | JSONException failure) {
                updateFailed();
                return;
            }
            Map<String, Integer> before = visiblePositions();
            state.putBundle("removed", restore ? null : removed);
            state.putInt("scroll", scroll.getScrollY());
            state.putString("focus", restore ? "saved-options:" + removed.getString("key") : SAVED_UNDO);
            hideKeyboard();
            draw();
            restoreSavedArticles();
            homeSaved.slideRows(before);
        }
    }

    private void drawSavedUndo(LinearLayout root, Bundle removed) {
        int fill = theme == ReaderTheme.DAYLIGHT ? theme.ink : theme.mast;
        int ink = theme == ReaderTheme.DAYLIGHT ? theme.paper : theme.brand;
        BoundedColumn footer = new BoundedColumn(608);
        int inset = dp(12);
        footer.setPadding(inset, dp(4), inset, dp(12));
        LinearLayout.LayoutParams position = new LinearLayout.LayoutParams(MATCH, WRAP);
        position.gravity = Gravity.CENTER_HORIZONTAL;
        root.addView(footer, position);

        LinearLayout notice = new LinearLayout(this);
        notice.setGravity(Gravity.CENTER_VERTICAL);
        notice.setPaddingRelative(dp(12), dp(4), dp(5), dp(4));
        notice.setBackground(rounded(fill, fill, 8, 0));
        String title = removed.getString("title");
        boolean shortCopy = title.length() > 24 || getResources().getConfiguration().screenWidthDp < 360;
        String label = removed.containsKey("unlink") ? tr("Removed from collection. Bookmark kept.")
            : removed.getBoolean("bookmark-only") ? tr("Bookmark removed. Download kept.")
            : shortCopy ? tr("Item removed") : ReaderText.format("%1$s removed from Saved.", title);
        TextView message = text(label, 16, ink);
        message.setMaxLines(2);
        message.setEllipsize(android.text.TextUtils.TruncateAt.END);
        message.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        notice.addView(message, new LinearLayout.LayoutParams(0, WRAP, 1));

        Button undo = resultButton(tr("Undo"), false);
        undo.setMinWidth(dp(56));
        undo.setPadding(dp(8), 0, dp(8), 0);
        undo.setTextColor(ink);
        int undoFocus = theme == ReaderTheme.DAYLIGHT ? theme.paper : theme.mark;
        undo.setBackground(focusableBackground(fill, fill, undoFocus, ink, 4));
        undo.setTag(SAVED_UNDO);
        undo.setOnClickListener(v -> homeSaved.change(removed, true));
        notice.addView(undo, WRAP, WRAP);
        footer.addView(notice, MATCH, WRAP);
        if (ValueAnimator.areAnimatorsEnabled()) {
            notice.setAlpha(0);
            notice.setTranslationY(dp(8));
            notice.animate().alpha(1).translationY(0).setDuration(150)
                .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
        }
        scheduleUndo(footer, undo, removed);
    }

    /** Keep a single elapsed-time deadline across redraws. Focus pauses it until the reader leaves Undo. */
    private void scheduleUndo(View footer, Button undo, Bundle removed) {
        Bundle state = savedArticles;
        Runnable expire = new Runnable() {
            @Override public void run() {
                if (!footer.isAttachedToWindow() || state.getBundle("removed") != removed) return;
                if (undo.hasFocus()) {
                    removed.putLong("expires", Long.MAX_VALUE);
                    return;
                }
                if (screenReaderActive() || undo.isHovered()) {
                    removed.putLong("expires", Long.MAX_VALUE);
                    footer.postDelayed(this, 1000);
                    return;
                }
                if (removed.getLong("expires") == Long.MAX_VALUE)
                    removed.putLong("expires", SystemClock.elapsedRealtime() + 6500);
                long remaining = removed.getLong("expires") - SystemClock.elapsedRealtime();
                if (remaining > 0) footer.postDelayed(this, remaining);
                else {
                    state.remove("removed");
                    footer.setVisibility(View.GONE);
                }
            }
        };
        undo.setOnFocusChangeListener((v, focused) -> {
            footer.removeCallbacks(expire);
            removed.putLong("expires", focused ? Long.MAX_VALUE : SystemClock.elapsedRealtime() + 6500);
            if (!focused) footer.post(expire);
        });
        footer.post(expire);
    }

    private Drawable bookmarkIcon(int resource, int size) {
        Drawable icon = getDrawable(resource).mutate();
        icon.setTint(theme.art);
        icon.setBounds(0, 0, size, size);
        return icon;
    }

    private VideoFiles videoFiles() {
        return new VideoFiles(getNoBackupFilesDir(), library.server.toString());
    }

    private boolean downloaded(VideoBookmarks.Entry entry) {
        return videoFiles().find(entry.archiveId, entry.path) != null;
    }

    private Bundle downloadsState(boolean offline) {
        Bundle state = new Bundle();
        state.putString("server", library.server.toString());
        state.putBoolean("tabbed", true);
        state.putBoolean("downloads", true);
        state.putBoolean("standalone", true);
        state.putBoolean("offline", offline);
        return state;
    }

    private Button downloadsLink() {
        Button link = browsing() ? textButton(tr("Downloads")) : resultButton(tr("Downloads"), false);
        link.setTag(VIDEO_DOWNLOADS_LINK);
        link.setOnClickListener(v -> {
            Bundle state = downloadsState(offlineSaved());
            state.putInt("parent-scroll", scroll.getScrollY());
            savedVideos = new SavedVideos(state);
            hideKeyboard();
            draw();
            savedVideos.restoreFocus();
        });
        return link;
    }

    private void videoDownloadRow(LinearLayout page, VideoFiles.Copy copy, boolean marked, String key, int top,
                                  Runnable open, Runnable bookmarkAction, Runnable removed) {
        VideoFiles.Source source = copy.source;
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(9), dp(6), dp(6), dp(6));
        row.setBackground(shelfLayers(theme.shelfOne, theme.action, theme.edge, 1));
        LinearLayout watch = new LinearLayout(this);
        watch.setGravity(Gravity.CENTER_VERTICAL);
        watch.setTag(key);
        watch.setFocusable(true);
        watch.setBackground(focusableBackground(Color.TRANSPARENT, Color.TRANSPARENT, theme.focus, theme.ink, 6));
        watch.setOnClickListener(v -> open.run());
        TextView icon = text("▶", 20, theme.action);
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        icon.setGravity(Gravity.CENTER);
        icon.setBackground(rounded(theme.field, theme.field, 21, 0));
        watch.addView(icon, dp(42), dp(42));
        LinearLayout names = column();
        names.setPadding(dp(9), dp(2), dp(2), dp(2));
        String duration = VideoInformationView.duration(source.seconds);
        String byline = source.collection + (duration.isEmpty() ? "" : " · " + duration);
        String status = tr("On this phone") + " · " + DownloadViews.size(copy.bytes);
        TextView name = text(source.title, compactVideoTabs() ? 17 : 20, theme.ink);
        name.setTypeface(Typeface.create(theme.titleFont, Typeface.NORMAL));
        names.addView(name, MATCH, WRAP);
        add(names, text(byline, 14, theme.muted), 4);
        add(names, text(status, 14, theme.muted), 4);
        names.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        watch.setContentDescription(ReaderText.format("%1$s, %2$s, %3$s", source.title, byline, status));
        watch.addView(names, new LinearLayout.LayoutParams(0, WRAP, 1));
        row.addView(watch, new LinearLayout.LayoutParams(0, WRAP, 1));
        Button more = textButton("⋮");
        more.setTextSize(24);
        more.setTag("saved-options:" + key);
        more.setGravity(Gravity.CENTER);
        more.setContentDescription(ReaderText.format("Video options, %1$s", source.title));
        more.setBackground(focusableBackground(Color.TRANSPARENT, Color.TRANSPARENT, theme.focus, theme.ink, 6));
        more.setOnClickListener(v -> {
            int style = theme == ReaderTheme.NIGHT ? android.R.style.Theme_Material : android.R.style.Theme_Material_Light;
            PopupMenu popup = new PopupMenu(new ContextThemeWrapper(this, style), more, Gravity.END);
            popup.getMenu().add(0, 1, 0, tr("Remove download"));
            popup.getMenu().add(0, 2, 1, marked ? tr("Remove bookmark") : tr("Save video"));
            popup.setOnMenuItemClickListener(choice -> {
                if (choice.getItemId() == 1) DownloadViews.remove(this, theme, more, copy, marked, () -> {
                    if (videoFiles().remove(copy)) removed.run();
                    else Toast.makeText(this, tr("Couldn’t remove download."), Toast.LENGTH_SHORT).show();
                });
                else bookmarkAction.run();
                return true;
            });
            popup.setOnDismissListener(ignored -> {
                if (!more.isAttachedToWindow()) return;
                if (screenReaderActive()) focusForTalkBack(more);
                else if (!more.isInTouchMode()) more.requestFocus();
            });
            popup.show();
        });
        row.addView(more, dp(48), WRAP);
        add(page, row, top);
    }

    private boolean videoTabs() {
        if (home && savedVideos != null && savedVideos.standalone) return true;
        return home && results && session != null && session.scoped() && !session.editions() && browsing()
            && browseShelf() == BrowseCatalog.Shelf.VIDEOS;
    }

    private boolean compactVideoTabs() {
        return getResources().getConfiguration().screenWidthDp <= 350;
    }

    private LinearLayout videoToolbar() {
        LinearLayout header = column();
        header.setBackgroundColor(theme.mast);
        LinearLayout row = videoToolbarRow();
        ImageButton more = videoHeaderIcon(R.drawable.article_overflow, tr("More options"), () -> {
            View button = findViewById(moreOptionsId);
            int style = theme == ReaderTheme.NIGHT ? android.R.style.Theme_Material : android.R.style.Theme_Material_Light;
            PopupMenu popup = new PopupMenu(new ContextThemeWrapper(this, style), button, Gravity.END);
            popup.getMenu().add(tr("Settings"));
            popup.setOnMenuItemClickListener(choice -> { openPreferences(); return true; });
            popup.show();
        });
        more.setId(moreOptionsId);
        row.addView(more, dp(48), WRAP);
        header.addView(row, MATCH, WRAP);
        addDaylightHeaderRule(header);
        return header;
    }

    private LinearLayout videoToolbarRow() {
        LinearLayout row = videoHeaderRow();
        String backLabel = savedVideos != null && savedVideos.standalone
            ? savedVideos.offline ? ReaderText.backToScreen("Connection")
                : browsing() ? tr("Back to Videos") : ReaderText.backToScreen("Library")
            : broaderSearch == null ? ReaderText.format("Back to %1$s", browseTitle(browsePage())) : tr("Back to results");
        ImageButton back = videoHeaderIcon(R.drawable.article_back, backLabel, this::onBackPressed);
        row.addView(back, dp(48), dp(48));
        TextView title = text(tr("Videos"), 24, theme.brand);
        title.setTypeface(Typeface.create(theme.titleFont, Typeface.NORMAL));
        title.setId(resultsHeadingId);
        if (Build.VERSION.SDK_INT >= 28) title.setAccessibilityHeading(true);
        row.addView(title, new LinearLayout.LayoutParams(0, WRAP, 1));
        return row;
    }

    private LinearLayout videoHeaderRow() {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(64));
        row.setPadding(dp(8), 0, dp(8), 0);
        return row;
    }

    private ImageButton videoHeaderIcon(int icon, String label, Runnable action) {
        ImageButton button = new ImageButton(this);
        button.setImageResource(icon);
        button.setImageTintList(ColorStateList.valueOf(theme.brand));
        button.setContentDescription(label);
        button.setBackground(focusableBackground(theme.mast, theme.mast, theme.mark, theme.brand, 6));
        button.setOnClickListener(v -> action.run());
        return button;
    }

    private void addDaylightHeaderRule(LinearLayout header) {
        if (theme == ReaderTheme.DAYLIGHT) {
            View rule = new View(this);
            rule.setBackgroundColor(0xffadbed0);
            header.addView(rule, MATCH, dp(1));
        }
    }

    private LinearLayout videoTabBar() {
        LinearLayout bar = column();
        LinearLayout tabs = new LinearLayout(this);
        tabs.setPadding(dp(12), 0, dp(12), 0);
        tabs.setMinimumHeight(dp(52));
        tabs.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName("android.widget.TabWidget");
                info.setCollectionInfo(AccessibilityNodeInfo.CollectionInfo.obtain(1, 3, false,
                    AccessibilityNodeInfo.CollectionInfo.SELECTION_MODE_SINGLE));
            }
        });
        tabs.addView(videoTab(tr("Search"), 0), new LinearLayout.LayoutParams(0, MATCH, 1));
        tabs.addView(videoTab(tr("Saved videos"), 1), new LinearLayout.LayoutParams(0, MATCH, 1));
        tabs.addView(videoTab(tr("Downloads"), 2), new LinearLayout.LayoutParams(0, MATCH, 1));
        bar.addView(tabs, MATCH, WRAP);
        addWarningRule(bar, 0);
        return bar;
    }

    private Button videoTab(String label, int index) {
        boolean selected = index == (savedVideos == null || savedVideos.offlineSearch ? 0 : savedVideos.downloads ? 2 : 1);
        Button tab = button(label, false);
        tab.setTag(index == 0 ? VIDEO_SEARCH_TAB : index == 1 ? VIDEO_SAVED_TAB : VIDEO_DOWNLOADS_TAB);
        tab.setTextSize(compactVideoTabs() ? 14 : 15);
        tab.setSelected(selected);
        tab.setGravity(Gravity.CENTER);
        tab.setMinimumHeight(dp(52));
        tab.setMinHeight(dp(52));
        tab.setPadding(dp(5), dp(8), dp(5), dp(8));
        tab.setSingleLine(false);
        tab.setTypeface(Typeface.DEFAULT, selected ? Typeface.BOLD : Typeface.NORMAL);
        tab.setTextColor(selected ? theme.action : theme.muted);
        Drawable background = focusableBackground(theme.paper, theme.paper, theme.focus, theme.ink, 0);
        GradientDrawable underline = new GradientDrawable();
        underline.setColor(selected ? theme.action : Color.TRANSPARENT);
        LayerDrawable layers = new LayerDrawable(new Drawable[]{background, underline});
        layers.setLayerGravity(1, Gravity.BOTTOM | Gravity.FILL_HORIZONTAL);
        layers.setLayerHeight(1, dp(3));
        tab.setBackground(layers);
        tab.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setCollectionItemInfo(AccessibilityNodeInfo.CollectionItemInfo.obtain(0, 1,
                    index, 1, false, selected));
            }
        });
        tab.setOnClickListener(v -> {
            if (selected) return;
            if (savedVideos != null && index == 0 && savedVideos.standalone && !savedVideos.offline) {
                if (!browsing()) {
                    savedVideos = null;
                    savedArticles = null;
                    openBrowsePage(BrowseCatalog.Shelf.VIDEOS, null, BROWSE_VIDEOS);
                } else savedVideos.back();
                return;
            }
            if (index == 0 && !offlineSaved()) { returnToVideoSearch(); return; }
            hideKeyboard();
            if (savedVideos == null) {
                resultsPosition = currentResultsPosition();
                Bundle state = new Bundle();
                state.putString("server", library.server.toString());
                state.putBoolean("tabbed", true);
                savedVideos = pausedVideosTab == null ? new SavedVideos(state) : pausedVideosTab;
                pausedVideosTab = null;
            } else {
                savedVideos.pause();
            }
            savedVideos.downloads = index == 2;
            savedVideos.offlineSearch = index == 0;
            savedVideos.state.putInt("scroll", savedVideos.state.getInt(index == 2 ? "download-scroll" : "saved-scroll"));
            savedVideos.state.remove("focus");
            draw();
            savedVideos.restoreFocus();
        });
        return tab;
    }

    private void returnToVideoSearch() {
        hideKeyboard();
        pausedVideosTab = savedVideos;
        pausedVideosTab.pause();
        savedVideos = null;
        draw();
        showResults(false);
        focusVideoTab(false);
    }

    private void focusVideoTab(boolean savedTab) {
        View tab = getWindow().getDecorView().findViewWithTag(savedTab ? VIDEO_SAVED_TAB : VIDEO_SEARCH_TAB);
        if (tab == null) return;
        if (screenReaderActive()) focusForTalkBack(tab);
        else if (!tab.isInTouchMode()) tab.requestFocus();
    }

    private boolean hasSavedVideos() {
        if (!videoFiles().list().isEmpty()) return true;
        try {
            return !videoBookmarks.list(library.server.toString()).isEmpty();
        } catch (IOException unreadable) {
            return true; // Keep recovery reachable when the local list cannot be read.
        }
    }

    private Button savedVideosLink() {
        Button link = textButton(tr("Saved videos"));
        link.setTag(SAVED_VIDEOS_LINK);
        link.setOnClickListener(v -> {
            Bundle state = new Bundle();
            state.putString("server", library.server.toString());
            state.putInt("parent-scroll", scroll.getScrollY());
            savedVideos = new SavedVideos(state);
            hideKeyboard();
            draw();
            savedVideos.restoreFocus();
        });
        return link;
    }

    /** The Videos shortcut keeps its own selection state and leaves the broader Saved screen alone. */
    private final class SavedVideos {
        private static final String HEADING = "saved-videos-heading";
        private static final String UNDO = "saved-videos-undo";
        private static final String MENU = "saved-videos-menu";
        private static final String ROW_TAG = "saved-video:";
        private final Bundle state;
        private final String server;
        private final boolean tabbed, standalone;
        private boolean offline;
        private boolean downloads, offlineSearch;
        private final Set<String> selected = new LinkedHashSet<>();
        private final Map<String, VideoRow> rows = new LinkedHashMap<>();
        private String firstSelection;
        private boolean selecting;
        private VideoBookmarks.Removal undo;
        private String undoFocus;
        private View mastheadNormal, mastheadSelection, backButton, undoBar;
        private ImageButton trash;
        private TextView count;

        SavedVideos(Bundle state) {
            this.state = state;
            server = state.getString("server");
            tabbed = state.getBoolean("tabbed");
            standalone = state.getBoolean("standalone");
            offline = state.getBoolean("offline");
            downloads = state.getBoolean("downloads");
            offlineSearch = state.getBoolean("offline-search");
            selecting = state.getBoolean("selecting");
            firstSelection = state.getString("first-selection");
            undoFocus = state.getString("undo-focus");
            ArrayList<String> keys = state.getStringArrayList("selected");
            if (keys != null) selected.addAll(keys);
        }

        void reconnected() {
            if (!offline) return;
            offline = false;
            state.remove("offline");
            // An offline launch has no preceding collection search to restore.
            if (offlineSearch) {
                offlineSearch = false;
                downloads = true;
                state.putInt("scroll", state.getInt("download-scroll"));
            }
        }

        Bundle saveState() {
            if (home) {
                state.putInt("scroll", scroll.getScrollY());
                View focused = getCurrentFocus();
                if (focused != null && focused.getTag() instanceof String) {
                    String key = (String) focused.getTag();
                    state.putString("focus", key.startsWith(ROW_TAG) ? key.substring(ROW_TAG.length()) : key);
                }
            }
            state.putBoolean("downloads", downloads);
            state.putBoolean("offline-search", offlineSearch);
            state.putBoolean("selecting", selecting);
            state.putString("first-selection", firstSelection);
            state.putString("undo-focus", undoFocus);
            state.putStringArrayList("selected", new ArrayList<>(selected));
            return state;
        }

        void pause() {
            if (!offlineSearch) state.putInt(downloads ? "download-scroll" : "saved-scroll", scroll.getScrollY());
            selecting = false;
            selected.clear();
            firstSelection = null;
            saveState();
            rows.clear();
            mastheadNormal = mastheadSelection = backButton = undoBar = null;
            count = null;
            trash = null;
        }

        void back() {
            if (selecting) {
                finishSelection();
                return;
            }
            savedVideos = null;
            if (offline) {
                library = null;
                home = false;
                connectionFromLibrary = false;
                NativeReaderActivity.this.draw();
                if (!permissionGranted()) permissionMessage();
                else feedback("Could not reach NOMAD. Check the address and connect to its Wi-Fi, then try again.", true, false);
            } else if (standalone) {
                NativeReaderActivity.this.draw();
                if (browsing()) restoreSavedFocus(VIDEO_DOWNLOADS_LINK, state.getInt("parent-scroll"), false, false);
                else restoreBrowseFocus(BROWSE_VIDEOS, homeScroll);
            } else if (tabbed) leaveResults();
            else drawParent();
        }

        private void drawParent() {
            NativeReaderActivity.this.draw();
            if (results && session != null) {
                showResults();
                restoreSavedFocus(SAVED_VIDEOS_LINK, null, false, false);
            } else restoreSavedFocus(SAVED_VIDEOS_LINK, state.getInt("parent-scroll"), false, false);
        }

        LinearLayout header() {
            LinearLayout header = column();
            header.setBackgroundColor(theme.mast);
            android.widget.FrameLayout bar = new android.widget.FrameLayout(NativeReaderActivity.this);
            LinearLayout normal = tabbed ? videoToolbarRow() : videoHeaderRow();
            if (!tabbed) addWordmark(normal);
            Button menu = button("⋮", false);
            menu.setContentDescription(tr("More options"));
            menu.setTextSize(25);
            menu.setTextColor(theme.brand);
            menu.setTag(MENU);
            menu.setId(moreOptionsId);
            menu.setBackground(focusableBackground(theme.mast, theme.mast, theme.mark, theme.brand, 6));
            menu.setOnClickListener(v -> showMenu(menu));
            normal.addView(menu, dp(48), WRAP);
            mastheadNormal = normal;
            bar.addView(normal, MATCH, WRAP);

            LinearLayout contextual = videoHeaderRow();
            ImageButton close = videoHeaderIcon(R.drawable.reader_close, tr("Close selection"), this::finishSelection);
            contextual.addView(close, dp(48), dp(48));
            count = text("", 16, theme.brand);
            count.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            contextual.addView(count, new LinearLayout.LayoutParams(0, WRAP, 1));
            trash = videoHeaderIcon(R.drawable.reader_remove, tr("Remove selected videos"), this::removeSelected);
            contextual.addView(trash, dp(48), dp(48));
            mastheadSelection = contextual;
            bar.addView(contextual, MATCH, WRAP);
            header.addView(bar, MATCH, WRAP);
            addDaylightHeaderRule(header);
            return header;
        }

        private void addWordmark(LinearLayout normal) {
            normal.setPadding(dp(16), 0, dp(16), 0);
            TextView wordmark = text("", 22, theme.brand);
            wordmark.setTypeface(Typeface.create(theme.brandFont, Typeface.NORMAL));
            SpannableString brand = new SpannableString("◧ Nomadus");
            brand.setSpan(new ForegroundColorSpan(theme.mark), 0, 1, 0);
            wordmark.setText(brand);
            wordmark.setContentDescription("Nomadus");
            normal.addView(wordmark, new LinearLayout.LayoutParams(0, WRAP, 1));
        }

        private void showMenu(View anchor) {
            FocusReturn focus = new FocusReturn(anchor);
            int style = theme == ReaderTheme.NIGHT ? android.R.style.Theme_Material : android.R.style.Theme_Material_Light;
            PopupMenu popup = new PopupMenu(new ContextThemeWrapper(NativeReaderActivity.this, style), anchor);
            if (!rows.isEmpty()) popup.getMenu().add(0, 1, 0, tr("Select items"));
            popup.getMenu().add(0, 2, 1, tr("Settings"));
            boolean[] chosen = {false};
            popup.setOnMenuItemClickListener(item -> {
                chosen[0] = true;
                if (item.getItemId() == 1) {
                    selecting = true;
                    firstSelection = null;
                    refreshSelection();
                    focusRow(rows.keySet().iterator().next());
                } else {
                    state.putInt("scroll", scroll.getScrollY());
                    state.putString("focus", MENU);
                    openPreferences();
                }
                return true;
            });
            popup.setOnDismissListener(ignored -> { if (!chosen[0]) focus.restore(moreOptionsId); });
            popup.show();
        }

        private void drawDownloads(LinearLayout page) {
            VideoFiles files = videoFiles();
            DownloadViews.Progress progress = new DownloadViews.Progress(NativeReaderActivity.this, theme);
            progress.bind(files.active(), () -> {
                if (savedVideos == this && downloads && page.isAttachedToWindow()) redraw(state.getString("focus"));
            });
            page.addView(progress, MATCH, WRAP);
            Set<String> marked = new HashSet<>();
            try {
                for (VideoBookmarks.Entry entry : videoBookmarks.list(server)) marked.add(entry.key());
            } catch (IOException failure) { notifyFailure(tr("Couldn’t read Saved videos. Try again.")); }
            List<VideoFiles.Copy> copies = files.list();
            if (copies.isEmpty() && progress.getVisibility() == View.GONE)
                add(page, text(tr("No downloads yet. Open a video’s menu to download it."), 16, theme.ink), 6);
            int top = progress.getVisibility() == View.GONE ? 0 : 12;
            for (VideoFiles.Copy copy : copies) {
                VideoFiles.Source source = copy.source;
                VideoBookmarks.Entry entry = new VideoBookmarks.Entry(source.archive, source.path, source.title, source.collection);
                String key = entry.key();
                videoDownloadRow(page, copy, marked.contains(key), videoTag(key), top, () -> {
                    if (state.containsKey("opened")) return;
                    state.putInt("scroll", scroll.getScrollY());
                    state.putString("opened", key);
                    Intent intent = NativeVideoActivity.intent(NativeReaderActivity.this, server, library.articleBase(),
                        source.archive, source.path, theme, source.collection, source.title, true);
                    intent.putExtra("from-downloads", true).putExtra("offline", offline);
                    startActivityForResult(intent, READ_SAVED_VIDEO);
                }, () -> {
                    if (marked.contains(key)) {
                        View anchor = page.findViewWithTag("saved-options:" + videoTag(key));
                        BookmarkRemoval.confirm(NativeReaderActivity.this, theme, anchor, source.title + " · " + source.collection, true, () -> {
                            try {
                                VideoBookmarks.Removal removed = videoBookmarks.remove(server, Collections.singleton(key));
                                redraw("saved-options:" + videoTag(key));
                                BookmarkRemoval.undo(NativeReaderActivity.this, theme, true, () -> {
                                    videoBookmarks.undo(server, removed);
                                    redraw("saved-options:" + videoTag(key));
                                });
                            } catch (IOException failure) { notifyFailure(tr("Couldn’t update Saved videos. Try again.")); }
                        });
                        return;
                    }
                    try {
                        videoBookmarks.save(server, entry);
                        redraw("saved-options:" + videoTag(key));
                    } catch (IOException failure) { notifyFailure(tr("Couldn’t update Saved videos. Try again.")); }
                }, () -> redraw(null));
                top = 12;
            }
        }

        void draw(LinearLayout page, LinearLayout root) {
            rows.clear();
            if (downloads || offlineSearch) {
                selecting = false;
                refreshSelection();
                if (downloads) drawDownloads(page);
                else add(page, text(tr("Connect to NOMAD to search for videos."), 16, theme.muted), 6);
                return;
            }
            if (!tabbed) {
                backButton = readerBack(results ? tr("Back to results") : tr("Back to Videos"), this::back);
                page.addView(backButton, MATCH, WRAP);
                TextView heading = title(tr("Saved videos"), 26);
                heading.setTag(HEADING);
                if (Build.VERSION.SDK_INT >= 28) heading.setAccessibilityHeading(true);
                add(page, heading, 6);
            }
            try {
                List<VideoBookmarks.Entry> items = videoBookmarks.list(server);
                if (items.isEmpty()) add(page, text(tr("Use the bookmark in a video’s toolbar to save it here."), 16, theme.muted), 10);
                for (VideoBookmarks.Entry entry : items) {
                    VideoRow row = new VideoRow(entry);
                    rows.put(entry.key(), row);
                    add(page, row.view, tabbed && rows.size() == 1 ? 0 : 8);
                }
                selected.retainAll(rows.keySet());
                if (rows.isEmpty()) selecting = false;
            } catch (IOException unreadable) {
                add(page, text(tr("Saved videos could not be read on this device."), 16, theme.error), 10);
                Button retry = resultButton(tr("Try again"), false);
                retry.setOnClickListener(v -> redraw(HEADING));
                addCompact(page, retry, 6);
            }
            if (undo != null) {
                LinearLayout footer = new LinearLayout(NativeReaderActivity.this);
                footer.setGravity(Gravity.CENTER_VERTICAL);
                footer.setPadding(dp(16), dp(4), dp(16), dp(4));
                footer.setBackgroundColor(theme.field);
                int size = undo.entries.size();
                TextView notice = text(ReaderText.quantity(ReaderText.Count.REMOVED, size), 16, theme.ink);
                notice.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
                footer.addView(notice, new LinearLayout.LayoutParams(0, WRAP, 1));
                Button restore = resultButton(tr("Undo"), false);
                restore.setTag(UNDO);
                restore.setOnClickListener(v -> undoRemoval());
                footer.addView(restore, WRAP, WRAP);
                root.addView(footer, MATCH, WRAP);
                undoBar = footer;
            } else undoBar = null;
            refreshSelection();
        }

        private void refreshSelection() {
            mastheadNormal.setVisibility(selecting ? View.INVISIBLE : View.VISIBLE);
            mastheadSelection.setVisibility(selecting ? View.VISIBLE : View.INVISIBLE);
            if (backButton != null) backButton.setVisibility(selecting ? View.INVISIBLE : View.VISIBLE);
            if (undoBar != null) undoBar.setVisibility(selecting ? View.INVISIBLE : View.VISIBLE);
            count.setText(ReaderText.format("%1$d selected", selected.size()));
            trash.setVisibility(selected.isEmpty() ? View.INVISIBLE : View.VISIBLE);
            for (VideoRow row : rows.values()) row.refresh();
        }

        private void pick(VideoRow row) {
            String key = row.entry.key();
            if (!selecting) {
                selecting = true;
                firstSelection = key;
            } else if (firstSelection == null) firstSelection = key;
            if (!selected.add(key)) selected.remove(key);
            if (selected.isEmpty()) {
                finishSelection();
                return;
            }
            refreshSelection();
            // Android suppresses the click after a handled long press. Retain the same measured
            // row and trailing column throughout the hold so releasing can't target another item.
        }

        private void finishSelection() {
            selecting = false;
            selected.clear();
            String focus = firstSelection;
            firstSelection = null;
            refreshSelection();
            if (focus == null && !rows.isEmpty()) focus = rows.keySet().iterator().next();
            focusRow(focus);
        }

        private void removeSelected() {
            List<String> titles = new ArrayList<>();
            boolean copies = false;
            for (String key : selected) {
                VideoRow row = rows.get(key);
                if (row == null) return;
                titles.add(row.entry.title + " · " + row.entry.source);
                copies |= downloaded(row.entry);
            }
            BookmarkRemoval.confirm(NativeReaderActivity.this, theme, trash, String.join("\n", titles), copies,
                titles.size() > 1, this::removeConfirmed);
        }

        private void removeConfirmed() {
            try {
                VideoBookmarks.Removal removed = videoBookmarks.remove(server, selected);
                undo = removed.entries.isEmpty() ? null : removed;
                undoFocus = firstSelection;
                selected.clear();
                selecting = false;
                firstSelection = null;
                redraw(undo == null ? HEADING : UNDO);
            } catch (IOException failure) {
                notifyFailure(tr("Couldn’t remove the selected bookmarks. Try again."));
            }
        }

        private void undoRemoval() {
            if (undo == null) return;
            try {
                videoBookmarks.undo(server, undo);
                undo = null;
                redraw(undoFocus);
            } catch (IOException failure) {
                notifyFailure(tr("Couldn’t restore the bookmarks. Try again."));
            }
        }

        private void openVideo(VideoRow row) {
            VideoBookmarks.Entry entry = row.entry;
            Book archive = BrowseCatalog.byId(library.books, entry.archiveId);
            if (!downloaded(entry) && (archive == null || !entry.path.startsWith(archive.path + "/") || library.articleBase() == null)) {
                AlertDialog unavailable = dialog().setMessage(tr("This video’s collection is unavailable."))
                    .setPositiveButton(tr("OK"), null).create();
                unavailable.setOnDismissListener(ignored -> focusRow(entry.key()));
                unavailable.show();
                return;
            }
            undo = null;
            state.putInt("scroll", scroll.getScrollY());
            state.putString("opened", entry.key());
            state.putString("last-opened", entry.key());
            Intent player = NativeVideoActivity.intent(NativeReaderActivity.this, server, library.articleBase(),
                entry.archiveId, entry.path, theme, entry.source, entry.title, true);
            player.putExtra("offline", offline);
            startActivityForResult(player, READ_SAVED_VIDEO);
        }

        void returnFromPlayer(boolean languageChanged) {
            String opened = state.getString("opened");
            if (opened != null) {
                state.remove("opened");
                state.putString("focus", opened);
            }
            if (languageChanged) {
                recreate();
                return;
            }
            theme = ReaderTheme.fromLabel(preferences.getString(THEME, theme.label));
            if (home) {
                NativeReaderActivity.this.draw();
                restoreFocus();
            }
        }

        private void redraw(String key) {
            state.putInt("scroll", scroll.getScrollY());
            state.putString("focus", key);
            NativeReaderActivity.this.draw();
            restoreFocus();
        }

        void restoreFocus() {
            String key = state.getString("focus");
            if (downloads || offlineSearch) {
                String target = key == null ? null : key.startsWith("saved-options:") ? key : videoTag(key);
                if (target != null && scroll.findViewWithTag(target) != null)
                    restoreSavedFocus(target, state.getInt("scroll"), true, false);
                else {
                    restoreSavedFocus(null, state.getInt("scroll"));
                    focusActiveTab();
                }
                return;
            }
            if (UNDO.equals(key) || MENU.equals(key)) {
                View target = getWindow().getDecorView().findViewWithTag(key);
                if (target != null) {
                    restoreSavedFocus(null, state.getInt("scroll"));
                    focusControl(target);
                    return;
                }
            }
            if (tabbed && !rows.containsKey(key)) {
                restoreSavedFocus(null, state.getInt("scroll"));
                focusVideoTab(true);
            } else restoreSavedFocus(rows.containsKey(key) ? videoTag(key) : HEADING, state.getInt("scroll"), true, false);
        }

        private void focusRow(String key) {
            VideoRow row = rows.get(key);
            if (row == null && tabbed) focusVideoTab(true);
            else restoreSavedFocus(row == null ? HEADING : videoTag(key), scroll.getScrollY(), true, false);
        }

        private void focusActiveTab() {
            String tag = offlineSearch ? VIDEO_SEARCH_TAB : downloads ? VIDEO_DOWNLOADS_TAB : VIDEO_SAVED_TAB;
            View tab = getWindow().getDecorView().findViewWithTag(tag);
            if (tab != null && (screenReaderActive() || !tab.isInTouchMode())) focusControl(tab);
        }

        private void focusControl(View control) {
            if (screenReaderActive()) focusForTalkBack(control);
            else control.requestFocusFromTouch();
        }

        private void notifyFailure(String message) {
            Toast.makeText(NativeReaderActivity.this, message, Toast.LENGTH_SHORT).show();
        }

        private String videoTag(String key) { return ROW_TAG + key; }

        private final class VideoRow {
            final VideoBookmarks.Entry entry;
            final LinearLayout view;
            final TextView indicator;
            final String details;

            VideoRow(VideoBookmarks.Entry entry) {
                this.entry = entry;
                details = ReaderText.format("Video · %1$s", entry.source) + (downloaded(entry) ? " · " + tr("On this phone") : "");
                view = new LinearLayout(NativeReaderActivity.this);
                view.setGravity(Gravity.CENTER_VERTICAL);
                boolean compact = tabbed && compactVideoTabs();
                view.setPadding(dp(compact ? 8 : 13), dp(12), dp(10), dp(12));
                view.setMinimumHeight(dp(60));
                view.setFocusable(true);
                view.setTag(videoTag(entry.key()));
                Book book = BrowseCatalog.byId(library.books, entry.archiveId);
                ShelfArt.Motif art = book == null ? ShelfArt.Motif.VIDEOS : browseBookMotif(book);
                int artSize = dp(compact ? 40 : 48);
                view.addView(new ShelfArt(NativeReaderActivity.this, theme, art), artSize, artSize);
                LinearLayout labels = column();
                labels.addView(title(entry.title, tabbed ? 18 : 19), MATCH, WRAP);
                labels.addView(text(details, 14, theme.ink), MATCH, WRAP);
                labels.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
                LinearLayout.LayoutParams space = new LinearLayout.LayoutParams(0, WRAP, 1);
                space.setMarginStart(dp(compact ? 8 : 10));
                space.setMarginEnd(dp(6));
                view.addView(labels, space);
                indicator = text("", 20, theme.action);
                indicator.setGravity(Gravity.CENTER);
                indicator.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                view.addView(indicator, dp(26), WRAP);
                view.setOnClickListener(v -> { if (selecting) pick(this); else openVideo(this); });
                view.setOnLongClickListener(v -> { if (!selecting) pick(this); return true; });
                view.setAccessibilityDelegate(new View.AccessibilityDelegate() {
                    @Override public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
                        super.onInitializeAccessibilityNodeInfo(host, info);
                        info.setClassName(Button.class.getName());
                        info.setCheckable(selecting);
                        info.setChecked(selecting && selected.contains(entry.key()));
                    }
                });
            }

            void refresh() {
                boolean picked = selected.contains(entry.key());
                indicator.setText(!selecting ? "›" : picked ? "☑" : "☐");
                view.setContentDescription(ReaderText.format("%1$s, %2$s", entry.title, details));
                boolean previous = tabbed && !selecting && entry.key().equals(state.getString("last-opened"));
                Drawable fill;
                if (picked) fill = checkedVideoBackground();
                else if (previous) fill = shelfBackground(theme.shelfOne, theme.art, theme.focus, 2);
                else fill = shelfBackground(theme.shelfOne, theme.art);
                ColorStateList ripple = picked ? new ColorStateList(
                    new int[][]{{android.R.attr.state_pressed}, {}}, new int[]{0x22000000, Color.TRANSPARENT})
                    : ColorStateList.valueOf(0x22000000);
                view.setBackground(new RippleDrawable(ripple, fill, null));
            }
        }
    }

    private boolean browsing() { return !browsePages.isEmpty(); }

    private Bundle browsePage() { return browsePages.get(browsePages.size() - 1); }

    private BrowseCatalog.Shelf browseShelf() {
        return BrowseCatalog.Shelf.valueOf(browsePage().getString("shelf"));
    }

    private String browseTitle(Bundle page) {
        Book book = BrowseCatalog.byId(library.books, page.getString("book"));
        BrowseCatalog.Shelf shelf = BrowseCatalog.Shelf.valueOf(page.getString("shelf"));
        return book == null ? tr(shelf == BrowseCatalog.Shelf.VIDEOS ? "Videos" : shelf.title) : BrowseCatalog.sourceTitle(book, library.books);
    }

    private void openBrowsePage(BrowseCatalog.Shelf shelf, Book book, String trigger) {
        if (browsing()) {
            browsePage().putInt("scroll", scroll.getScrollY());
            browsePage().putString("focus", trigger);
        }
        Bundle page = new Bundle();
        page.putString("shelf", shelf.name());
        if (book != null) page.putString("book", book.id);
        browsePages.add(page);
        clearQueryError();
        hideKeyboard();
        draw();
        if (screenReaderActive()) focusForTalkBack(scroll.findViewWithTag("browse-heading"));
    }

    private void leaveBrowsePage() {
        hideKeyboard();
        clearQueryError();
        BrowseCatalog.Shelf leaving = browseShelf();
        browsePages.remove(browsePages.size() - 1);
        draw();
        if (browsing()) restoreBrowsePage();
        else restoreBrowseFocus(leaving == BrowseCatalog.Shelf.VIDEOS ? BROWSE_VIDEOS : BROWSE_GUIDES, homeScroll);
    }

    private void clearBrowse() {
        browsePages.clear();
        clearBroaderSearch();
        narrowOpen = false;
    }

    private void clearBroaderSearch() {
        if (broaderSearch != null) broaderSearch.abandon();
        broaderSearch = null;
        broaderState = null;
        broaderSearchFile().delete();
    }

    private void restoreBrowsePage() {
        Bundle page = browsePage();
        restoreBrowseFocus(page.getString("focus"), page.getInt("scroll"));
    }

    /** Apply scroll after keyboard focus, which can move the viewport on Android. */
    private void restoreBrowseFocus(String key, Integer position) {
        boolean sourceShelf = browsing();
        ScrollView viewport = scroll;
        viewport.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override public boolean onPreDraw() {
                viewport.getViewTreeObserver().removeOnPreDrawListener(this);
                if (scroll != viewport) return true;
                int target = position == null ? viewport.getScrollY() : position;
                View view = key == null ? null : viewport.findViewWithTag(key);
                if (view != null) {
                    if (screenReaderActive()) focusForTalkBack(view);
                    // Restore a source without consuming its next touch.
                    else if (sourceShelf) view.requestFocusFromTouch();
                    else {
                        view.setFocusableInTouchMode(true);
                        view.requestFocus();
                    }
                    int top = rowTop(viewport, view);
                    if (top + view.getHeight() <= target || top >= target + viewport.getHeight())
                        target = top - Math.max(0, (viewport.getHeight() - view.getHeight()) / 2);
                }
                viewport.scrollTo(0, target);
                return true;
            }
        });
    }

    private void drawBrowse(LinearLayout page) {
        Bundle state = browsePage();
        BrowseCatalog.Shelf shelf = browseShelf();
        boolean detail = state.containsKey("book");
        Book book = BrowseCatalog.byId(library.books, state.getString("book"));
        TextView heading = title(browseTitle(state), 26);
        heading.setTag("browse-heading");
        add(page, heading, 0);
        List<Book> books = new ArrayList<>(BrowseCatalog.books(library.books, shelf));
        if (!detail && !books.isEmpty()) drawBrowseSearch(page, state, browseHint());
        if (shelf == BrowseCatalog.Shelf.VIDEOS && !detail) {
            WrapRow links = new WrapRow();
            Button saved = savedVideosLink(), downloads = downloadsLink();
            saved.setTypeface(Typeface.DEFAULT_BOLD);
            downloads.setTypeface(Typeface.DEFAULT_BOLD);
            links.addView(saved, new ViewGroup.LayoutParams(WRAP, WRAP));
            links.addView(downloads, new ViewGroup.LayoutParams(WRAP, WRAP));
            add(page, links, 0);
        }
        if (detail) {
            if (book == null) {
                add(page, text(tr("This collection is unavailable."), 16, theme.ink), 14);
                return;
            }
            add(page, text(BrowseCatalog.sourceSubtitle(book), 16, theme.muted), 4);
            drawBrowseSearch(page, state, ReaderText.format("Search in %1$s", browseTitle(state)));
            if (library.kiwix != null) {
                Button open = textButton(tr("Open collection") + " ›");
                open.setOnClickListener(v -> {
                    Uri uri = Uri.parse(NomadAddress.endpoint(library.kiwix, book.path).toString());
                    try {
                        startActivity(new Intent(Intent.ACTION_VIEW, uri));
                    } catch (ActivityNotFoundException missingBrowser) {
                        dialog().setMessage(tr("No browser is available.")).setPositiveButton(tr("OK"), null).show();
                    }
                });
                addCompact(page, open, 12);
            }
            return;
        }

        if (books.isEmpty()) {
            if (library.catalogUnavailable) catalogWarning(page);
            else add(page, text(tr("No collections are available."), 16, theme.muted), 12);
            return;
        }
        books.sort(java.util.Comparator.comparing(b -> BrowseCatalog.sourceTitle(b, library.books),
            String.CASE_INSENSITIVE_ORDER));
        drawBrowseCatalog(page, state, shelf, books);
    }

    private String browseHint() {
        switch (browseShelf()) {
            case GUIDES: return tr("Search books and guides");
            case ALL: return tr("Search all collections");
            case VIDEOS: return tr("Search all videos");
            default: return ReaderText.format("Search in %1$s", browseTitle(browsePage()));
        }
    }

    private void drawBrowseSearch(LinearLayout page, Bundle state, String label) {
        Book direct = BrowseCatalog.byId(library.books, state.getString("book"));
        String hint = label;
        if (direct != null) {
            String sample = direct.name.startsWith("ted_") ? "cockroach" : direct.health ? "aspirin"
                : BrowseCatalog.subject(direct) == BrowseCatalog.Shelf.REPAIR ? "hinge" : "water";
            hint = ReaderText.format("Try %1$s", sample);
        }
        EditText field = field(hint, state.getString("query", ""), 0);
        watchText(field, value -> { state.putString("query", value); clearQueryError(); });
        searchField(page, field, label, tr("Search"), () -> {
            state.putString("focus", BROWSE_QUERY);
            search(field.getText().toString(), field);
        }, "browse");
        add(page, queryErrorView(), 6);
    }

    private void drawBrowseCatalog(LinearLayout page, Bundle state, BrowseCatalog.Shelf shelf, List<Book> books) {
        boolean structured = shelf == BrowseCatalog.Shelf.GUIDES;
        LinearLayout filters = column();
        LinearLayout collections = column();
        LinearLayout subjects = column();
        Button disclose = browseDisclosure(tr("Find a collection"));
        disclose.setTag("browse-filter");
        disclose.setTypeface(Typeface.DEFAULT_BOLD);
        addCompact(page, disclose, 4);
        EditText field = field(tr("Filter by collection name"), state.getString("filter", ""), 0);
        field.setContentDescription(tr("Filter by collection name"));
        TextView count = text("", 15, theme.muted);
        count.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        add(filters, field, 6);
        add(filters, count, 8);
        add(page, filters, 4);
        if (structured) {
            int order = 0;
            for (BrowseCatalog.Shelf subject : BrowseCatalog.Shelf.values()) {
                if (!subject.isSubject() || BrowseCatalog.books(library.books, subject).isEmpty()) continue;
                browseSubject(subjects, subject, order++);
            }
            browseSubject(subjects, BrowseCatalog.Shelf.ALL, order);
            add(page, subjects, 0);
        }
        add(page, collections, 0);

        Runnable update = () -> {
            boolean open = state.getBoolean("filter-open");
            filters.setVisibility(open ? View.VISIBLE : View.GONE);
            subjects.setVisibility(structured && !open ? View.VISIBLE : View.GONE);
            collections.setVisibility(!structured || open ? View.VISIBLE : View.GONE);
            setBrowseDisclosure(disclose, open);
            if (structured && !open) return;
            String term = state.getString("filter", "").trim().toLowerCase(Locale.ROOT);
            collections.removeAllViews();
            int matches = 0;
            for (Book book : books) {
                if (!BrowseCatalog.sourceTitle(book, library.books).toLowerCase(Locale.ROOT).contains(term)) continue;
                browseBook(collections, book, matches++, () -> openBrowsePage(shelf, book, book.id));
            }
            count.setText(term.isEmpty() ? "" : matches == 0 ? tr("No collections match. Try another name.")
                : ReaderText.quantity(ReaderText.Count.COLLECTIONS, matches));
            count.setVisibility(term.isEmpty() ? View.GONE : View.VISIBLE);
            if (books.isEmpty()) add(collections, text(tr("No collections are available."), 16, theme.muted), 8);
        };
        watchText(field, value -> { state.putString("filter", value); update.run(); });
        disclose.setOnClickListener(v -> {
            boolean open = !state.getBoolean("filter-open");
            state.putBoolean("filter-open", open);
            if (!open) {
                hideKeyboard();
                field.setText("");
                disclose.requestFocus();
            }
            update.run();
        });
        update.run();
    }

    private void browseSubject(LinearLayout page, BrowseCatalog.Shelf shelf, int order) {
        LinearLayout row = sourceCard(page, order, shelf.name(), tr(shelf.title), tr(shelf.description), SearchSession.Icon.BOOK);
        row.setTag(shelf.name());
        row.setOnClickListener(v -> openBrowsePage(shelf, null, shelf.name()));
    }

    private static ShelfArt.Motif browseMotif(BrowseCatalog.Shelf shelf) {
        switch (shelf) {
            case REPAIR: return ShelfArt.Motif.HAMMER;
            case COOKING: return ShelfArt.Motif.COOKING;
            case OUTDOORS: return ShelfArt.Motif.OUTDOORS;
            case LEARNING: return ShelfArt.Motif.LEARNING;
            case TECHNOLOGY: return ShelfArt.Motif.TECHNOLOGY;
            case ALL: return ShelfArt.Motif.LIBRARY;
            default: return ShelfArt.Motif.GUIDES;
        }
    }

    private ShelfArt.Motif browseBookMotif(Book book) {
        switch (book.name) {
            case "ifixit_en_all": return ShelfArt.Motif.SCREWDRIVER;
            case "diy.stackexchange.com_en_all": return ShelfArt.Motif.HOUSE;
            case "woodworking.stackexchange.com_en_all": return ShelfArt.Motif.SAW;
            case "mechanics.stackexchange.com_en_all": return ShelfArt.Motif.WHEEL;
            case "ted_mul_ted-ed": return ShelfArt.Motif.LESSON;
            case "ted_mul_ted-conference": return ShelfArt.Motif.MICROPHONE;
            case "urban-prepper_en_all": return ShelfArt.Motif.PACK;
            case "wikiversity_en_all": return ShelfArt.Motif.CAMPUS;
            default: return book.wiki || book.video || book.health ? motif(book.icon()) : browseMotif(browseShelf());
        }
    }

    private void browseBook(LinearLayout page, Book book, int order, Runnable open) {
        LinearLayout row = sourceCard(page, order, book.id, BrowseCatalog.sourceTitle(book, library.books),
            BrowseCatalog.sourceSubtitle(book), browseShelf() == BrowseCatalog.Shelf.VIDEOS
                || (book.video && !book.name.startsWith("ifixit_")) ? SearchSession.Icon.VIDEOS : book.wikiMed() || book.generalWikipedia()
                ? SearchSession.Icon.WIKIPEDIA : SearchSession.Icon.BOOK);
        row.setTag(book.id);
        row.setOnClickListener(v -> open.run());
    }

    private void openScopedResults(String query, List<Book> scope, boolean collectionScope) {
        session = NomadSearch.openScoped(library, query, scope, collectionScope);
        pendingResultsPosition = null;
        resultsDraft = query;
        resultsPosition = new ResultsPosition(0, null, null, 0);
        results = true;
        draw();
        hideKeyboard();
        if (screenReaderActive()) focusForTalkBack(findViewById(resultsHeadingId));
        startReading();
    }

    private void narrowTo(Book book) {
        ResultsPosition position = currentResultsPosition();
        broaderState = new Bundle();
        broaderState.putString("draft", resultsDraft);
        broaderState.putString("focus", book.id);
        broaderState.putInt("scroll", position.absolute);
        broaderState.putString("type", position.type);
        broaderState.putString("row", position.row);
        broaderState.putInt("offset", position.offset);
        broaderSearch = session;
        broaderSearch.pause();
        clearQueryError();
        openScopedResults(broaderSearch.query(), Collections.singletonList(book), true);
    }

    private boolean directBrowseResults() {
        return browsing() && session != null && session.editions() && session.collectionScoped()
            && browsePage().containsKey("book") && session.previousSearch == null && broaderSearch == null;
    }

    private void leaveBrowseResults() {
        boolean direct = directBrowseResults();
        closeResults();
        if (direct) {
            leaveBrowsePage();
            return;
        }
        if (broaderSearch != null && broaderState != null) {
            session = broaderSearch;
            broaderSearch = null;
            Bundle previous = broaderState;
            clearBroaderSearch();
            resultsDraft = previous.getString("draft", session.query());
            resultsPosition = new ResultsPosition(previous.getInt("scroll"), previous.getString("type"),
                previous.getString("row"), previous.getInt("offset"));
            results = true;
            draw();
            showResults();
            restoreBrowseFocus(previous.getString("focus"), null);
        } else {
            clearBroaderSearch();
            narrowOpen = false;
            draw();
            restoreBrowsePage();
        }
    }

    private void drawNarrowing(LinearLayout page, List<Book> scope) {
        if (scope.isEmpty()) return;
        Button disclose = browseDisclosure(tr("Narrow to a collection"));
        LinearLayout choices = column();
        for (int i = 0; i < scope.size(); i++) {
            Book book = scope.get(i);
            browseBook(choices, book, i, () -> narrowTo(book));
        }
        addCompact(page, disclose, 16);
        add(page, choices, 4);
        Runnable visibility = () -> {
            choices.setVisibility(narrowOpen ? View.VISIBLE : View.GONE);
            setBrowseDisclosure(disclose, narrowOpen);
        };
        disclose.setOnClickListener(v -> { narrowOpen = !narrowOpen; visibility.run(); });
        visibility.run();
    }

    private Button browseDisclosure(String label) {
        Button button = textButton(label);
        button.setCompoundDrawablePadding(dp(6));
        return button;
    }

    private void setBrowseDisclosure(Button button, boolean open) {
        ShapeDrawable marker = disclosureMarker(true);
        marker.getPaint().setColor(theme.action);
        RotateDrawable arrow = new RotateDrawable();
        arrow.setDrawable(marker);
        arrow.setFromDegrees(0);
        arrow.setToDegrees(180);
        arrow.setBounds(0, 0, dp(16), dp(16));
        arrow.setLevel(open ? 10000 : 0);
        button.setCompoundDrawablesRelative(null, null, arrow, null);
        if (Build.VERSION.SDK_INT >= 30) button.setStateDescription(open ? tr("Expanded") : tr("Collapsed"));
    }

    /** Searches the library from the Home field or the results field. An empty query asks for a word. */
    private void search(String raw, EditText from) {
        String query = raw.trim();
        if (query.isEmpty()) {
            queryError = true;
            View message = findViewById(queryErrorId);
            if (message != null) message.setVisibility(View.VISIBLE);
            if (from != null) from.requestFocus();
            return;
        }
        clearQueryError();
        if (section == null && !browsing()) searchDraft = query;
        boolean narrowing = results && session != null && session.selectionChanged() && !session.editionSelection().isEmpty();
        if (results && session != null && session.query().equals(query) && !narrowing) { hideKeyboard(); return; }
        if ((section != null || browsing()) && (!results || session.scoped())) {
            searchSection(query, narrowing);
            return;
        }
        byte[] previous = results && session != null ? session.previousSearch : null;
        if (!results) {
            homeScroll = scroll.getScrollY();
            searchTools = new Bundle();
        }
        closeResults();
        session = NomadSearch.open(library, query, searchTools.getInt("types"));
        session.previousSearch = previous;
        resultsDraft = query;
        resultsPosition = new ResultsPosition(0, null, null, 0);
        results = true;
        draw();
        hideKeyboard();
        if (screenReaderActive()) focusForTalkBack(findViewById(resultsHeadingId));
        startReading();
    }

    /** Reads the sources of every list that has not been read yet. */
    private void startReading() {
        SearchSession search = session;
        if (search == null) return;
        for (SearchSession.Pane pane : search.panes()) {
            if (search.busy(pane)) continue;
            SearchSession.Action pending = search.pending(pane);
            if (pending != null) load(search, pane, pending);
            else if (search.needsInitial(pane)) load(search, pane, SearchSession.Action.INITIAL);
        }
    }

    /** The search field and its button: side by side, or stacked with large text or on a narrow screen. */
    private LinearLayout searchForm(EditText search, Button searchButton) {
        LinearLayout form = new LinearLayout(this);
        boolean stacked = getResources().getConfiguration().fontScale >= 1.5f
            || getResources().getConfiguration().screenWidthDp < 350;
        if (stacked) {
            form.setOrientation(LinearLayout.VERTICAL);
            form.addView(search, MATCH, WRAP);
            if (results) addCompact(form, searchButton, 6);
            else add(form, searchButton, 6);
        } else {
            form.addView(search, new LinearLayout.LayoutParams(0, WRAP, 1));
            LinearLayout.LayoutParams action = new LinearLayout.LayoutParams(WRAP, WRAP);
            action.setMarginStart(dp(8));
            form.addView(searchButton, action);
        }
        return form;
    }

    /** Asks for a word when the reader searches with an empty field. Hidden the rest of the time. */
    private TextView queryErrorView() {
        String label = results || browsing() ? tr("Enter a search term.") : tr("Enter a word or choose a topic below.");
        TextView message = text(label, 16, theme.error);
        message.setId(queryErrorId);
        message.setVisibility(queryError ? View.VISIBLE : View.GONE);
        message.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        return message;
    }

    private void clearQueryError() {
        queryError = false;
        View message = findViewById(queryErrorId);
        if (message != null) message.setVisibility(View.GONE);
    }

    /** Leaves the results: the search is dropped and its sources stop mattering. */
    private void closeResults() {
        pausedVideosTab = null;
        abandonSearch();
        pendingResultsPosition = null;
        articleReturn = null;
        discardRestoredSearch();
        clearQueryError();
        results = false;
        session = null;
    }

    private void abandonSearch() {
        if (session != null) session.abandon();
    }

    private void discardRestoredSearch() {
        restored = null;
        restoredServer = "";
        savedSearchFile().delete();
    }

    /** Results saved before a process restart return once the library has been discovered again. */
    private boolean attachRestoredSearch() {
        if (restored == null) return false;
        if (!library.server.toString().equals(restoredServer)) {
            discardRestoredSearch();
            return false;
        }
        session = restored;
        restored = null;
        restoredServer = "";
        // The library is back, so the saved lists get their sources before anything is drawn.
        NomadSearch.reconnect(library, session);
        return true;
    }

    /** After the results screen is drawn: its scroll position, the result the reader opened, then any unread sources. */
    private void showResults() {
        showResults(true);
    }

    private void showResults(boolean focus) {
        SearchSession search = session;
        if (!search.wired()) NomadSearch.reconnect(library, search);
        if (savedArticles != null) {
            restoreSavedArticles();
            return;
        }
        if (savedVideos != null) {
            savedVideos.restoreFocus();
            return;
        }
        if (articleReturn != null && articleReturn.getBoolean("returned")) {
            restoreArticleResult();
        } else {
            restoreResultsPosition(resultsPosition);
            View selected = selectedResult();
            View target = selected == null ? findViewById(resultsHeadingId) : selected;
            if (focus && screenReaderActive()) focusForTalkBack(target);
            else if (focus && !getWindow().getDecorView().isInTouchMode()) target.requestFocus();
        }
        startReading();
    }

    private View selectedResult() {
        SearchSession.Type opened = session.selectedType();
        if (global != null) return global.find(opened, session.selectedRow());
        PaneViews list = opened == null ? null : lists.get(opened);
        if (list == null || session.visible() == null || opened != session.visible().type) return null;
        int index = indexOf(session.showing(session.pane(opened)), session.selectedRow());
        return index < 0 ? null : list.rows.getChildAt(index);
    }

    private boolean refreshLibrary() {
        if (library == null || !permissionGranted()) return false;
        NomadLibrary refreshed = ReaderSettingsActivity.refresh.take(getTaskId(), library.server);
        if (refreshed == null) return false;
        acceptLibrary(refreshed);
        removedEditions.clear();
        if (savedVideos != null) savedVideos.reconnected();
        if (savedArticles != null) savedArticles.remove("offline");
        // Keep published rows and query positions, but reattach live sources to the new catalog.
        if (session != null) {
            session.pause();
            NomadSearch.reconnect(library, session);
        }
        if (broaderSearch != null) NomadSearch.reconnect(library, broaderSearch);
        return true;
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        // A single switch makes reusing any child request code a compile-time error.
        switch (requestCode) {
            case CONTINUE_ARTICLE:
                String server = preferences.getString(SERVER, "");
                ReadingPosition position = ReadingPosition.read(getNoBackupFilesDir(), server);
                if (position != null && continueCard != null) {
                    if (resultCode == RESULT_CANCELED) {
                        draw();
                        restoreSavedFocus(CONTINUE, continueScroll, true, false);
                    } else positionProblem(server, position, resultCode);
                }
                return;
            case ReaderHelpActivity.REQUEST:
                // Help leaves the current query, filters and list views intact.
                restorePreferencesOrigin();
                return;
            case ReaderSettingsActivity.REQUEST:
            case OPEN_MAPS:
            case OPEN_MEDICINES:
            case READ_SAVED_VIDEO:
            case READ_HOME_SAVED:
            case READ_ARTICLE:
            case READ_MEDICINE_LABEL:
                break;
            default:
                return;
        }
        boolean refreshed = refreshLibrary();
        // The framework supplies accessibility state, selection menus and IME labels from
        // the Activity context. Reattach it after a language change, retaining navigation.
        boolean languageChanged = !ReaderText.language().equals(
            getResources().getConfiguration().getLocales().get(0).toLanguageTag());
        if (requestCode == ReaderSettingsActivity.REQUEST) {
            if (languageChanged) {
                recreate();
                return;
            }
            theme = ReaderTheme.fromLabel(preferences.getString(THEME, theme.label));
            draw();
            if (home && refreshed && results && savedArticles == null && savedVideos == null) startReading();
            restorePreferencesOrigin();
            return;
        }
        if (requestCode == OPEN_MAPS) {
            restoreMapsFocus = true;
            restoreHomeTile();
            return;
        }
        if (requestCode == OPEN_MEDICINES) {
            if (section != null) {
                if (languageChanged) recreate();
                else restoreSavedFocus(section.getString("origin"), section.getInt("scroll"), false, false);
                return;
            }
            restoreHealthFocus = true;
            restoreHomeTile();
            return;
        }
        if (requestCode == READ_SAVED_VIDEO && savedVideos != null) {
            savedVideos.returnFromPlayer(languageChanged);
            return;
        }
        if (requestCode == READ_HOME_SAVED && savedArticles != null) {
            theme = ReaderTheme.fromLabel(preferences.getString(THEME, theme.label));
            String opened = savedArticles.getString("opened");
            savedArticles.remove("opened");
            savedArticles.putString("focus", opened);
            if (languageChanged) {
                savedArticles.putString("return-focus", opened);
                recreate();
                return;
            }
            if (home) {
                draw();
                restoreSavedArticles();
            }
            return;
        }
        if ((requestCode != READ_ARTICLE && requestCode != READ_MEDICINE_LABEL) || articleReturn == null) return;
        articleReturn.putBoolean("returned", true);
        if (languageChanged) {
            recreate();
            return;
        }
        if (results && session != null) {
            ReaderTheme currentTheme = ReaderTheme.fromLabel(preferences.getString(THEME, theme.label));
            if (refreshed || currentTheme != theme) {
                theme = currentTheme;
                draw();
            } else {
                render();
            }
            restoreArticleResult();
            if (refreshed) startReading();
        }
    }

    private void restoreArticleResult() {
        restoreResultsPosition(resultsPosition);
        ScrollView viewport = scroll;
        viewport.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override public boolean onPreDraw() {
                viewport.getViewTreeObserver().removeOnPreDrawListener(this);
                if (scroll != viewport || session == null || articleReturn == null) return true;
                View row = selectedResult();
                if (row != null) {
                    int target = viewport.getScrollY();
                    int top = rowTop(viewport, row);
                    boolean reflowed = articleReturn.getInt("width") != viewport.getWidth()
                        || articleReturn.getInt("height") != viewport.getHeight()
                        || articleReturn.getFloat("font") != getResources().getConfiguration().fontScale;
                    if (reflowed || top + row.getHeight() <= target || top >= target + viewport.getHeight()) {
                        int offset = Math.max(0, Math.min(articleReturn.getInt("offset"),
                            viewport.getHeight() - row.getHeight()));
                        target = top - offset;
                    }
                    if (screenReaderActive()) focusForTalkBack(row);
                    else if (videoTabs()) row.requestFocusFromTouch();
                    else {
                        row.setFocusableInTouchMode(true);
                        row.requestFocus();
                    }
                    // Focus can scroll the row. The launch offset takes precedence at the same layout.
                    viewport.scrollTo(0, target);
                }
                articleReturn = null;
                return true;
            }
        });
    }

    private static int indexOf(List<SearchSession.Row> rows, String id) {
        for (int i = 0; i < rows.size(); i++) if (rows.get(i).id.equals(id)) return i;
        return -1;
    }

    /** Saves the first row crossing the top of the results viewport, plus the offset within it. */
    private ResultsPosition currentResultsPosition() {
        if (pendingResultsPosition != null) return pendingResultsPosition;
        int top = scroll.getScrollY();
        if (global != null) return global.position(top);
        SearchSession.Pane pane = session.visible();
        PaneViews views = pane == null ? null : lists.get(pane.type);
        if (views != null && views.rows.getChildCount() != 0 && top >= rowTop(scroll, views.rows.getChildAt(0))) {
            List<SearchSession.Row> rows = session.showing(pane);
            int count = Math.min(rows.size(), views.rows.getChildCount());
            for (int i = 0; i < count; i++) {
                View row = views.rows.getChildAt(i);
                int start = rowTop(scroll, row);
                if (start + row.getHeight() > top)
                    return new ResultsPosition(top, pane.type.name(), rows.get(i).id, top - start);
            }
        }
        return new ResultsPosition(top, null, null, 0);
    }

    private static int rowTop(ScrollView viewport, View row) {
        Rect bounds = new Rect();
        row.getDrawingRect(bounds);
        viewport.offsetDescendantRectToMyCoords(row, bounds);
        return bounds.top;
    }

    private void restoreResultsPosition(ResultsPosition position) {
        ScrollView viewport = scroll;
        pendingResultsPosition = position;
        ViewTreeObserver observer = viewport.getViewTreeObserver();
        observer.addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override public boolean onPreDraw() {
                if (viewport.getViewTreeObserver().isAlive()) viewport.getViewTreeObserver().removeOnPreDrawListener(this);
                if (scroll != viewport || session == null) return true;
                int target = position.absolute;
                SearchSession.Pane pane = session.visible();
                if (global != null && position.type != null) {
                    View row = global.find(SearchSession.Type.valueOf(position.type), position.row);
                    if (row != null) target = rowTop(viewport, row) + Math.min(position.offset, row.getHeight() - 1);
                } else if (pane != null && pane.type.name().equals(position.type)) {
                    PaneViews views = lists.get(pane.type);
                    int index = indexOf(session.showing(pane), position.row);
                    View row = views == null || index < 0 ? null : views.rows.getChildAt(index);
                    if (row != null) target = rowTop(viewport, row) + Math.min(position.offset, row.getHeight() - 1);
                }
                viewport.scrollTo(0, target);
                pendingResultsPosition = null;
                return true;
            }
        });
    }

    private void load(SearchSession search, SearchSession.Pane pane, SearchSession.Action action) {
        if (search.busy(pane)) return;
        PaneViews views = lists.get(pane.type);
        if (views != null) {
            View control = action == SearchSession.Action.INITIAL ? null : views.control(action);
            // Whether the control that starts this load holds focus, to hand it on once the list has changed.
            views.keyboard = control != null && control.isFocused();
            views.accessibility = control != null && control.isAccessibilityFocused();
            views.follow = control != null;
        }
        loader.load(search, pane, action, this::loaded);
        render();
    }

    /** A load has ended: show what changed, and hand focus on from the control that started the load. */
    private void loaded(SearchSession search, SearchSession.Pane pane, SearchSession.Action action, int run) {
        if (isDestroyed() || session != search || !search.current(pane, run)) return;
        PaneViews views = lists.get(pane.type);
        View control = views == null ? null : views.control(action);
        boolean visible = global != null ? global.includes(pane.type) : search.visible() == pane;
        boolean keyboard = visible && control != null && views.keyboard && control.isFocused();
        boolean accessibility = visible && control != null && views.accessibility && control.isAccessibilityFocused();
        render();
        if (views != null && views.follow) finishLoadFocus(search, pane, action, views, control, visible, keyboard, accessibility);
        // Rediscovery may have added sources outside the saved request's set of keys.
        if (search.needsInitial(pane)) load(search, pane, SearchSession.Action.INITIAL);
    }

    private void finishLoadFocus(SearchSession search, SearchSession.Pane pane, SearchSession.Action action,
                                 PaneViews views, View control, boolean visible, boolean keyboard, boolean accessibility) {
        views.follow = false;
        int before = search.before(pane);
        List<SearchSession.Row> rows = search.showing(pane);
        boolean added = rows.size() > before;
        if (added && action != SearchSession.Action.INITIAL && visible)
            getWindow().getDecorView().announceForAccessibility(ReaderText.quantity(ReaderText.Count.MORE_RESULTS, rows.size() - before));
        View first = added && views.rows.getChildCount() > before ? views.rows.getChildAt(before) : null;
        if (global != null && added) first = global.find(pane.type,
            search.editions() ? global.shown.get(before).row.id : rows.get(before).id);
        if (first != null) {
            if (keyboard) first.requestFocus();
            if (accessibility) focusForTalkBack(first);
        } else if (control == null || !control.isShown()) {
            // Return to the warning when Retry disappears and some collections are still skipped.
            View next = action == SearchSession.Action.RETRY && views.disclosure != null && views.disclosure.isShown()
                ? views.disclosure : searchListFallback(views);
            if (keyboard) next.requestFocus();
            if (accessibility) focusForTalkBack(next);
        }
    }

    private View searchListFallback(PaneViews views) {
        if (views.status.getText().length() > 0) return views.status;
        if (global != null) return global.filter.isShown() ? global.filter
            : global.sort.isShown() ? global.sort : findViewById(resultsHeadingId);
        return videoTabs() ? views.status : findViewById(resultsHeadingId);
    }

    private Button readerBack(String label, Runnable action) {
        Button back = textButton("");
        if (standardResultsText()) {
            back.setText(label);
            back.setCompoundDrawablesRelative(backChevron(), null, null, null);
            back.setCompoundDrawablePadding(dp(8));
        } else {
            SpannableString backLabel = new SpannableString("‹   " + label);
            backLabel.setSpan(new RelativeSizeSpan(1.55f), 0, 1, 0);
            back.setText(backLabel);
        }
        back.setTypeface(Typeface.DEFAULT);
        back.setTextColor(theme.ink);
        back.setOnClickListener(v -> action.run());
        return back;
    }

    private View medallion(SearchSession.Icon icon) {
        View medallion;
        if (icon == SearchSession.Icon.WIKIPEDIA) {
            TextView letter = text("W", 26, theme.art);
            letter.setTypeface(Typeface.SERIF);
            letter.setGravity(Gravity.CENTER);
            medallion = letter;
        } else if (icon == SearchSession.Icon.HEALTH) {
            medallion = new ShelfArt(this, theme, ShelfArt.Motif.HEALTH);
        } else {
            android.widget.ImageView picture = new android.widget.ImageView(NativeReaderActivity.this);
            picture.setImageResource(icon == SearchSession.Icon.VIDEOS ? R.drawable.saved_video : icon == SearchSession.Icon.MAP ? R.drawable.saved_place : R.drawable.saved_book);
            picture.setImageTintList(ColorStateList.valueOf(theme.art));
            picture.setScaleType(android.widget.ImageView.ScaleType.CENTER);
            medallion = picture;
        }
        medallion.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        medallion.setBackground(rounded(theme.field, theme.field, 24, 0));
        return medallion;
    }

    private Drawable mixedCard(int index) {
        boolean warm = index % 3 == 0;
        int fill = warm ? theme.shelfTwo : index % 3 == 1 ? theme.shelfThree : theme.shelfOne;
        int seam = (theme.seam & 0x00ffffff) | 0x73000000;
        int warmSpine = theme == ReaderTheme.NIGHT ? theme.spine : theme.artDetail;
        return shelfLayers(fill, warm ? warmSpine : theme.art, seam, 1);
    }

    /** One mixed view of independently paged sources. The stable key includes type and item path. */
    private final class GlobalResults extends ListTools<Object> {
        private final String[] labels = {"Relevance", "A–Z", "Z–A"};
        private final TextView message = text("", 16, theme.ink);
        private final TextView coverage = text("", 14, theme.muted);
        private final Map<String, LinearLayout> cards = new LinkedHashMap<>();
        private List<SearchSession.Match> shown = Collections.emptyList();
        private int order = state.getInt("order");

        private Button broaden;
        GlobalResults() { super(searchTools, "search"); }

        @Override String choiceLabel(Object choice) {
            return session.filterLabel(choice);
        }

        @Override boolean checked(Object choice) {
            if (choice instanceof String) return session.editionSelection().contains(choice);
            return super.checked(choice);
        }

        @Override int selectedCount() {
            return session.editions() ? session.editionSelection().size() : super.selectedCount();
        }

        @Override void select(Object choice, boolean value) {
            if (choice instanceof String) session.checkEdition((String) choice, value, SearchSession.Order.values()[order]);
            else super.select(choice, value);
        }

        boolean includes(SearchSession.Type type) { return mask == 0 || (mask & (1 << type.ordinal())) != 0; }

        void drawPage(LinearLayout page) {
            Book direct = session.editions() && session.collectionScoped() ? session.articleScope().get(0) : null;
            String headingText = direct == null ? tr("Search results")
                : session.shelf == null ? direct.searchTitle() : BrowseCatalog.sourceTitle(direct, library.books);
            if (session.previousSearch != null) headingText = !session.scoped() ? tr("Library")
                : section != null ? tr(sectionTitle()) : browseTitle(browsePage());
            TextView heading = title(headingText, 26);
            heading.setId(resultsHeadingId);
            add(page, heading, 0);
            if (direct != null) add(page, text(session.shelf == null ? direct.searchSubtitle()
                : BrowseCatalog.sourceSubtitle(direct), 16, theme.muted), 4);
            EditText field = field("", resultsDraft, 0);
            watchText(field, value -> { resultsDraft = value; clearQueryError(); });
            String scope = !session.editions() ? tr("Search your library") : direct != null ? session.sourceName(direct)
                : session.shelf != null ? browseHint() : tr(healthSection() ? "Search health and medicine" : "Search all editions");
            field.setHint(scope);
            searchField(page, field, scope, tr("Search"), () -> search(resultsDraft, field), "search");
            add(page, queryErrorView(), 6);
            List<Object> types = new ArrayList<>();
            int available = 0;
            for (SearchSession.Pane pane : session.panes()) {
                types.add(pane.type);
                available |= 1 << pane.type.ordinal();
                lists.put(pane.type, new PaneViews());
            }
            mask &= available;
            state.putInt("types", mask);
            if (session.editions()) {
                types.clear();
                if (direct == null) types.addAll(session.choices());
            }
            if (!types.isEmpty() || session.editions()) tools(page, types, labels);
            if (types.isEmpty()) filter.setVisibility(View.GONE);
            if (session.editions()) {
                add(page, message, 8);
                PaneViews views = lists.get(SearchSession.Type.ARTICLES);
                views.retry = resultButton(tr("Try again"), false);
                views.retry.setOnClickListener(v -> load(session, session.pane(SearchSession.Type.ARTICLES),
                    SearchSession.Action.RETRY));
                addCompact(page, views.retry, 10);
                broaden = textButton(tr("Search entire library"));
                broaden.setTag("broaden");
                broaden.setOnClickListener(v -> broadenSearch(false));
                addCompact(page, broaden, 4);
                if (session.sectionLabels && library.catalogUnavailable) catalogWarning(page);
            }
            add(page, rows, 0);
            message.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            if (!session.editions()) add(page, message, 10);
            add(page, coverage, 10);
            for (SearchSession.Pane pane : session.panes()) add(page, list(pane), 0);
            if (!session.editions()) for (String problem : library.problems)
                if (!NomadLibrary.LABELS_UNAVAILABLE.equals(problem)) add(page, text(tr(problem), 16, theme.error), 10);
            refresh("");
        }

        @Override void nextOrder() {
            order = (order + 1) % labels.length;
            state.putInt("order", order);
            refresh(ReaderText.format("Sorted by %1$s.", tr(labels[order])));
        }

        @Override void togglePanel() {
            if (checks.isEmpty()) return;
            boolean open = !state.getBoolean("expanded");
            state.putBoolean("expanded", open);
            updatePanel(true);
            if (session.editions()) filter.setVisibility(open || session.showEditionFilter() ? View.VISIBLE : View.GONE);
            rows.setPadding(0, dp(open ? 12 : 8), 0, 0);
            View target = filter.getVisibility() == View.VISIBLE ? filter : sort;
            View input = sourceLookup(open);
            if (input != null) target = input;
            else if (open) for (CheckBox choice : checks.values()) {
                if (((View) choice.getParent()).getVisibility() == View.VISIBLE) {
                    target = choice;
                    break;
                }
            }
            if (screenReaderActive()) focusForTalkBack(target);
            else target.requestFocusFromTouch();
        }

        @Override void refresh(String reason) {
            updateOrder(labels[order], labels[order], labels[(order + 1) % labels.length], order != 2);
            String titles = "";
            for (SearchSession.Pane pane : session.panes()) {
                if (session.editions()) {
                    int available = 0;
                    for (Object choice : checks.keySet()) {
                        String key = (String) choice;
                        if (session.editionChoice(key)) available++;
                        String count = session.editionCount(key);
                        counts.get(key).setText(count);
                        checks.get(key).setContentDescription(ReaderText.format("%1$s %2$s", choiceLabel(key), count));
                    }
                    displayChoices(available > 7);
                    List<String> names = session.titlesOnly(pane);
                    if (!names.isEmpty()) titles = ReaderText.format("Titles only in %1$s.", names.size() == 2 ? ReaderText.format("%1$s and %2$s", names.get(0), names.get(1)) : String.join(", ", names));
                    List<String> unsupported = session.unsupportedSources();
                    if (!unsupported.isEmpty()) titles += (titles.isEmpty() ? "" : " ")
                        + ReaderText.format("Couldn’t search %1$s.", String.join(", ", unsupported));
                    filter.setVisibility(session.showEditionFilter() || state.getBoolean("expanded") ? View.VISIBLE : View.GONE);
                    PaneViews views = lists.get(pane.type);
                    views.status.setVisibility(View.GONE);
                    boolean retrying = session.pending(pane) == SearchSession.Action.RETRY;
                    views.retry.setVisibility(session.editionFailures().isEmpty() ? View.GONE : View.VISIBLE);
                    describeLoad(views.retry, retrying ? tr("Retrying…") : null);
                    views.more.setText(tr("More results"));
                    views.more.setVisibility(session.moreVisible(pane) ? View.VISIBLE : View.GONE);
                    describeLoad(views.more, session.pending(pane) == SearchSession.Action.MORE ? tr("Loading…") : null);
                    message.setTextColor(session.editionFailures().isEmpty() || retrying ? theme.ink : theme.error);
                    continue;
                }
                String count = session.countLabel(pane);
                counts.get(pane.type).setText(count);
                checks.get(pane.type).setContentDescription(ReaderText.format("%1$s %2$s", choiceLabel(pane.type),
                    "(—)".equals(count) ? tr(session.busy(pane) ? "Searching…" : "unavailable") : count));
                PaneViews views = lists.get(pane.type);
                views.section.setVisibility(includes(pane.type) ? View.VISIBLE : View.GONE);
                if (!includes(pane.type)) continue;
                List<String> failed = session.failures(pane);
                if (pane.type == SearchSession.Type.VIDEOS) {
                    List<String> names = session.titlesOnly(pane);
                    if (!names.isEmpty()) titles = ReaderText.format("Titles only in %1$s.", String.join(", ", names));
                }
                boolean retrying = session.pending(pane) == SearchSession.Action.RETRY;
                if (pane.type == SearchSession.Type.ARTICLES) {
                    renderArticleWarning(session, pane, views, retrying);
                } else if (views.retry != null) {
                    views.retry.setVisibility(session.hasRetryableFailure(pane) ? View.VISIBLE : View.GONE);
                    describeLoad(views.retry, retrying ? tr("Retrying…") : null);
                }
                String status = session.notice(pane);
                views.status.setTextColor(retrying || failed.isEmpty() ? theme.ink : theme.error);
                views.status.setText(status);
                views.status.setVisibility(status.isEmpty() ? View.GONE : View.VISIBLE);
                views.more.setText(pane.type.message("More %1$s"));
                views.more.setVisibility(session.moreVisible(pane) ? View.VISIBLE : View.GONE);
                describeLoad(views.more, session.pending(pane) == SearchSession.Action.MORE ? tr("Loading…") : null);
            }
            coverage.setText(titles);
            coverage.setVisibility(titles.isEmpty() ? View.GONE : View.VISIBLE);
            shown = session.mixed(mask, SearchSession.Order.values()[order]);
            if (session.editions()) {
                SearchSession.Pane articles = session.pane(SearchSession.Type.ARTICLES);
                broaden.setVisibility(!session.busy(articles) && (!session.editionFailures().isEmpty()
                    || (shown.isEmpty() && !session.needsInitial(articles))) ? View.VISIBLE : View.GONE);
                boolean showChoices = !shown.isEmpty() || selectedCount() > 0 || state.getBoolean("expanded");
                ((View) sort.getParent()).setVisibility(showChoices ? View.VISIBLE : View.GONE);
            }
            String note = session.editions() ? session.editionStatus() : session.mixedStatus(mask);
            message.setText(note);
            message.setVisibility(note.isEmpty() ? View.GONE : View.VISIBLE);
            rows.setPadding(0, dp(state.getBoolean("expanded") ? 12 : 8), 0, 0);
            Set<String> saved = new HashSet<>();
            for (ArticleBookmarks.Entry entry : bookmarks.list(library.server.toString())) saved.add(entry.path);
            int index = 0;
            List<Book> editions = session.editions() ? session.articleScope() : null;
            for (SearchSession.Match match : shown) {
                Book source = editions == null ? null : BrowseCatalog.containing(editions, match.row.id);
                boolean playable = source != null && SearchSession.videoItem(source, match.row.id);
                LinearLayout card = cards.get(match.key());
                if (card == null) {
                    card = resultRow(match.pane.type);
                    cards.put(match.key(), card);
                    prepareCard(card, playable ? SearchSession.Icon.VIDEOS : source != null
                        ? (source.generalWikipedia() || source.wikiMed() ? SearchSession.Icon.WIKIPEDIA : SearchSession.Icon.BOOK)
                        : match.row.icon);
                }
                // Sorted edition hits may come from beyond the published relevance batch.
                card.setOnClickListener(v -> openResult(match.pane, match.row, v));
                if (rows.getChildAt(index) != card) {
                    if (card.getParent() != null) rows.removeView(card);
                    rows.addView(card, index, new LinearLayout.LayoutParams(MATCH, WRAP));
                }
                ((LinearLayout.LayoutParams) card.getLayoutParams()).topMargin = index == 0 ? 0 : dp(8);
                SearchSession.Row row = match.row;
                String detail = tr(match.pane.type.one);
                if (source != null) {
                    String sourceLabel = session.collectionScoped() && session.shelf != null
                        ? BrowseCatalog.sourceTitle(source, library.books) : session.sourceName(source);
                    detail = tr(playable ? "Video" : "Article") + " · " + sourceLabel;
                    if (!playable && session.shelf != null && !detail.contains(source.sourceLanguage()))
                        detail += " · " + source.sourceLanguage();
                } else if (session.editions() && row.medicine != null) {
                    detail = tr("Medicine");
                } else if (match.pane.type != SearchSession.Type.LABELS && !row.detail.isEmpty()) detail += " · " + row.detail;
                bind(card, index, new SearchSession.Row(row.id, row.title, detail, row.note, row.icon),
                    match.pane.type == SearchSession.Type.ARTICLES && saved.contains(row.id), null);
                if (row.medicine != null || match.pane.type == SearchSession.Type.LABELS) bindManufacturer(session, card, row);
                index++;
            }
            while (rows.getChildCount() > index) rows.removeViewAt(index);
            if (!reason.isEmpty()) rows.announceForAccessibility(reason);
        }

        void manufacturer(View card, SearchSession.Row item, String name) {
            if (name.isEmpty()) return;
            RowViews parts = (RowViews) card.getTag();
            String detail = tr(session.editions() ? "Medicine" : "Medicine label") + " · " + name;
            parts.detail.setText(detail);
            card.setContentDescription(ReaderText.format("%1$s, %2$s", item.title, detail));
        }

        View find(SearchSession.Type type, String id) {
            if (type == null) return null;
            View card = cards.get(type.name() + "\n" + id);
            return card != null && card.getParent() == rows ? card : null;
        }

        ResultsPosition position(int top) {
            for (int i = 0; i < shown.size(); i++) {
                View card = rows.getChildAt(i);
                int start = rowTop(scroll, card);
                if (start > top) break;
                if (start + card.getHeight() > top) {
                    SearchSession.Match match = shown.get(i);
                    return new ResultsPosition(top, match.pane.type.name(), match.row.id, top - start);
                }
            }
            return new ResultsPosition(top, null, null, 0);
        }
    }

    /** The approved search results screen: Back, its heading, the query, the result types and the list on screen. */
    private void drawResults(LinearLayout page) {
        SearchSession search = session;
        if (!search.scoped() || search.editions()) {
            global = new GlobalResults();
            global.drawPage(page);
            return;
        }
        boolean videoScope = videoTabs();
        if (!videoScope) {
            String backLabel = broaderSearch != null ? tr("Back to results") : ReaderText.format("Back to %1$s", browseTitle(browsePage()));
            page.addView(readerBack(backLabel, this::leaveResults), MATCH, WRAP);
            TextView heading = title(tr("Search results"), 26);
            heading.setId(resultsHeadingId);
            add(page, heading, 6);
        }
        List<Book> scope = search.articleScope();
        boolean collectionScope = search.collectionScoped();
        String label = ReaderText.format("Search in %1$s", (collectionScope ? BrowseCatalog.title(scope.get(0)) : tr(browseShelf().title)));
        String hint = BrowseCatalog.searchHint(browseShelf(), collectionScope ? scope.get(0) : null);
        EditText field = field(hint, resultsDraft, 0);
        field.setContentDescription(label);
        field.setId(View.generateViewId());
        TextView caption = text(label, 16, theme.ink);
        caption.setLabelFor(field.getId());
        add(page, caption, videoScope ? 0 : 10);
        if (collectionScope) {
            Book book = scope.get(0);
            String edition = BrowseCatalog.scopeEdition(book, library.books);
            if (!edition.isEmpty()) add(page, text(edition, 14, theme.muted), 4);
        }
        field.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        watchText(field, value -> { resultsDraft = value; clearQueryError(); });
        Button searchButton = resultButton(tr("Search"), true);
        searchButton.setOnClickListener(v -> search(resultsDraft, null));
        field.setOnEditorActionListener((v, action, event) -> {
            if (action != EditorInfo.IME_ACTION_SEARCH) return false;
            search(resultsDraft, field);return true;
        });
        add(page, searchForm(field, searchButton), 10);
        add(page, queryErrorView(), 6);
        if (!collectionScope) drawNarrowing(page, scope);
        for (SearchSession.Pane pane : search.panes()) {
            lists.put(pane.type, new PaneViews());
            add(page, list(pane), 17);
        }
        render();
    }

    /** One result list: its rows, a status line, More, and for articles the failure disclosure. */
    private LinearLayout list(SearchSession.Pane pane) {
        PaneViews views = lists.get(pane.type);
        LinearLayout section = column();
        views.section = section;
        views.rows = column();
        section.addView(views.rows, MATCH, WRAP);
        views.status = text("", 16, theme.ink);
        views.status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        views.status.setFocusable(true);
        add(section, views.status, 10);
        views.more = resultButton("", false);
        views.more.setOnClickListener(v -> load(session, pane, SearchSession.Action.MORE));
        addCompact(section, views.more, 12);
        if (session.editions()) return section;
        if (pane.type == SearchSession.Type.ARTICLES && !session.collectionScoped()) {
            add(section, articleWarning(pane, views), 16);
        } else if (pane.type == SearchSession.Type.LABELS || pane.type == SearchSession.Type.VIDEOS || session.collectionScoped()) {
            views.retry = resultButton(pane.type == SearchSession.Type.LABELS ? tr("Try medicine labels again") : tr("Try again"), false);
            views.retry.setOnClickListener(v -> load(session, pane, SearchSession.Action.RETRY));
            addCompact(section, views.retry, 10);
        }
        return section;
    }

    private View articleWarning(SearchSession.Pane pane, PaneViews views) {
        LinearLayout panel = column();
        views.warning = panel;
        GradientDrawable spine = new GradientDrawable();
        spine.setColor(theme.art);
        LayerDrawable background = new LayerDrawable(new android.graphics.drawable.Drawable[]{
            rounded(theme.field, theme.edge, 10, 1), spine
        });
        background.setLayerGravity(1, Gravity.START | Gravity.FILL_VERTICAL);
        background.setLayerWidth(1, dp(3));
        panel.setBackground(background);
        panel.setClipToOutline(true);
        panel.setPaddingRelative(dp(3), dp(1), dp(1), dp(1));

        views.disclosure = button("", false);
        views.disclosure.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        views.disclosure.setTypeface(Typeface.DEFAULT_BOLD);
        views.disclosure.setMinHeight(dp(52));
        views.disclosure.setPadding(dp(14), dp(10), dp(14), dp(10));
        views.disclosure.setBackground(focusableBackground(theme.artWash, theme.artWash, theme.focus, theme.ink, 0));
        views.collapsedMarker = disclosureMarker(false);
        views.expandedMarker = disclosureMarker(true);
        views.disclosure.setCompoundDrawablePadding(dp(12));
        views.disclosure.setOnClickListener(v -> { session.expand(pane, !pane.expanded); render(); });
        panel.addView(views.disclosure, MATCH, WRAP);

        views.details = column();
        panel.addView(views.details, MATCH, WRAP);
        addWarningRule(views.details, 0);
        LinearLayout body = column();
        body.setPadding(dp(14), dp(13), dp(14), dp(15));
        views.details.addView(body, MATCH, WRAP);

        views.restricted = column();
        body.addView(views.restricted, MATCH, WRAP);
        views.explanation = text("", 16, theme.ink);
        views.restricted.addView(views.explanation, MATCH, WRAP);
        views.restrictedNames = column();
        add(views.restricted, views.restrictedNames, 8);

        views.unavailable = column();
        add(body, views.unavailable, 0);
        TextView heading = text(tr("Unavailable collections"), 16, theme.ink);
        heading.setTypeface(Typeface.DEFAULT_BOLD);
        if (Build.VERSION.SDK_INT >= 28) heading.setAccessibilityHeading(true);
        views.unavailable.addView(heading, MATCH, WRAP);
        views.unavailableNames = column();
        add(views.unavailable, views.unavailableNames, 3);
        addWarningRule(views.unavailable, 10);
        views.retry = resultButton("", false);
        views.retry.setTextColor(theme.action);
        views.retry.setBackground(focusableBackground(theme.field, theme.action, theme.focus, theme.ink,
            theme.controlRadius));
        views.retry.setOnClickListener(v -> load(session, pane, SearchSession.Action.RETRY));
        addCompact(views.unavailable, views.retry, 11);
        views.inside = text("", 14, theme.muted);
        views.inside.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        add(views.unavailable, views.inside, 7);
        return panel;
    }

    private void addWarningRule(LinearLayout parent, int top) {
        View line = new View(this);
        line.setBackgroundColor(theme.seam);
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(MATCH, dp(1));
        size.topMargin = dp(top);
        parent.addView(line, size);
    }

    private void bindCollectionNames(LinearLayout list, List<String> names) {
        while (list.getChildCount() > names.size()) list.removeViewAt(list.getChildCount() - 1);
        for (int i = 0; i < names.size(); i++) {
            TextView item;
            if (i == list.getChildCount()) {
                item = text("", 16, theme.ink);
                item.setPadding(0, dp(5), 0, dp(5));
                list.addView(item, MATCH, WRAP);
            } else {
                item = (TextView) list.getChildAt(i);
            }
            String name = names.get(i);
            if (!name.contentEquals(item.getText())) {
                SpannableString bullet = new SpannableString(name);
                BulletSpan marker = Build.VERSION.SDK_INT >= 28
                    ? new BulletSpan(dp(10), theme.art, dp(2)) : new BulletSpan(dp(10), theme.art);
                bullet.setSpan(marker, 0, bullet.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                item.setText(bullet);
            }
        }
    }

    /** Adds a button as wide as its label, at the left, as the design shows More and Retry. */
    private void addCompact(LinearLayout layout, View child, int top) {
        LinearLayout.LayoutParams position = new LinearLayout.LayoutParams(WRAP, WRAP);
        position.topMargin = dp(top);
        layout.addView(child, position);
    }

    /** Updates the result types and every list in place, so focus does not move while a list changes. */
    private void render() {
        SearchSession search = session;
        if (search == null) return;
        if (global != null) { global.refresh(""); return; }
        SearchSession.Pane shown = search.visible();
        String server = library.server.toString();
        Set<String> saved = new HashSet<>();
        for (ArticleBookmarks.Entry entry : bookmarks.list(server)) saved.add(entry.path);
        Map<String, VideoBookmarks.Entry> savedClips = new HashMap<>();
        if (search.scoped()) {
            try {
                for (VideoBookmarks.Entry entry : videoBookmarks.list(server)) savedClips.put(entry.key(), entry);
            } catch (IOException unreadable) {
                Log.w("NomadusSearch", "Could not read video bookmarks", unreadable);
            }
        }
        for (SearchSession.Pane pane : search.panes()) {
            PaneViews views = lists.get(pane.type);
            if (views == null) continue;
            boolean selected = pane == shown;
            views.section.setVisibility(selected ? View.VISIBLE : View.GONE);
            renderList(search, pane, views, saved, savedClips);
        }
    }

    private void renderList(SearchSession search, SearchSession.Pane pane, PaneViews views, Set<String> saved,
                            Map<String, VideoBookmarks.Entry> savedClips) {
        List<SearchSession.Row> rows = search.showing(pane);
        while (views.rows.getChildCount() < rows.size()) {
            int index = views.rows.getChildCount();
            LinearLayout row = resultRow(pane.type);
            row.setOnClickListener(v -> openResult(pane, index, v));
            LinearLayout.LayoutParams position = new LinearLayout.LayoutParams(MATCH, WRAP);
            if (index > 0) position.topMargin = dp(8);
            views.rows.addView(row, position);
        }
        for (int i = 0; i < rows.size(); i++) {
            SearchSession.Row item = rows.get(i);
            LinearLayout row = (LinearLayout) views.rows.getChildAt(i);
            Book archive = search.scoped() && pane.type == SearchSession.Type.ARTICLES
                ? BrowseCatalog.containing(search.articleScope(), item.id) : null;
            VideoBookmarks.Entry savedVideo = archive != null && archive.video
                ? savedClips.get(VideoBookmarks.key(archive.id, item.id)) : null;
            bind(row, i, item, pane.type == SearchSession.Type.ARTICLES && saved.contains(item.id), savedVideo);
            if (pane.type == SearchSession.Type.LABELS && pane == search.visible()) bindManufacturer(search, row, item);
        }
        SearchSession.Action pending = search.pending(pane);
        String status = search.status(pane);
        if (search.collectionScoped() && !search.busy(pane)) {
            String collection = BrowseCatalog.title(search.articleScope().get(0));
            if (!search.failures(pane).isEmpty()) {
                if (!search.retryNote(pane).isEmpty()) status = ReaderText.format("Search is still unavailable in %1$s.", collection);
                else if (rows.isEmpty()) status = ReaderText.format("Search is unavailable in %1$s.", collection);
                else status = ReaderText.format("More results couldn’t be loaded from %1$s.", collection);
            } else if (rows.isEmpty() && !status.isEmpty() && !search.needsInitial(pane)) {
                status = ReaderText.format("No matches in %1$s. Try another word.", collection);
            }
        }
        views.status.setText(status);
        views.status.setVisibility(status.isEmpty() ? View.GONE : View.VISIBLE);
        views.more.setText(videoTabs() ? tr("More results") : pane.type.message("More %1$s"));
        views.more.setVisibility(search.moreVisible(pane) ? View.VISIBLE : View.GONE);
        describeLoad(views.more, pending == SearchSession.Action.MORE ? tr("Loading…") : null);
        if (pane.type == SearchSession.Type.ARTICLES && !search.collectionScoped()) {
            renderArticleWarning(search, pane, views, pending == SearchSession.Action.RETRY);
        } else if (pane.type == SearchSession.Type.LABELS || search.collectionScoped()) {
            views.retry.setVisibility(search.hasRetryableFailure(pane) ? View.VISIBLE : View.GONE);
            describeLoad(views.retry, pending == SearchSession.Action.RETRY ? tr("Retrying…") : null);
        }
    }

    private void renderArticleWarning(SearchSession search, SearchSession.Pane pane, PaneViews views, boolean retrying) {
        SearchSession.ArticleFailures failures = search.articleFailures(pane);
        boolean holdRetry = retrying && failures.unavailable.isEmpty() && views.unavailable.isShown();
        boolean visible = !failures.empty() || holdRetry;
        // A collapse can redraw after the retry settles but before its completion callback.
        boolean headerKeyboard = !visible && views.disclosure.isFocused();
        boolean headerAccessibility = !visible && views.disclosure.isAccessibilityFocused();
        views.warning.setVisibility(visible ? View.VISIBLE : View.GONE);
        if (headerKeyboard) searchListFallback(views).requestFocus();
        if (headerAccessibility) focusForTalkBack(searchListFallback(views));
        views.details.setVisibility(visible && pane.expanded ? View.VISIBLE : View.GONE);
        views.disclosure.setCompoundDrawablesRelative(null, null,
            pane.expanded ? views.expandedMarker : views.collapsedMarker, null);
        if (Build.VERSION.SDK_INT >= 30) views.disclosure.setStateDescription(pane.expanded ? tr("Expanded") : tr("Collapsed"));
        if (!holdRetry) {
            views.disclosure.setText(failures.summary());
            views.unavailable.setVisibility(failures.unavailable.isEmpty() ? View.GONE : View.VISIBLE);
            bindCollectionNames(views.unavailableNames, failures.unavailable);
            views.retry.setText(failures.unavailable.size() == 1
                ? tr("Retry unavailable collection") : tr("Retry unavailable collections"));
        }
        views.restricted.setVisibility(failures.restricted.isEmpty() ? View.GONE : View.VISIBLE);
        views.explanation.setText(failures.explanation);
        bindCollectionNames(views.restrictedNames, failures.restricted);
        LinearLayout.LayoutParams spacing = (LinearLayout.LayoutParams) views.unavailable.getLayoutParams();
        int top = failures.restricted.isEmpty() ? 0 : dp(12);
        if (spacing.topMargin != top) {
            spacing.topMargin = top;
            views.unavailable.setLayoutParams(spacing);
        }
        describeLoad(views.retry, retrying ? tr("Retrying…") : null);
        String note = search.retryNote(pane);
        views.inside.setText(note);
        views.inside.setVisibility(note.isEmpty() ? View.GONE : View.VISIBLE);
    }

    /** Keeps focus on the initiating button while load() suppresses repeat activations. */
    private void describeLoad(Button button, String description) {
        if (Build.VERSION.SDK_INT >= 30) button.setStateDescription(description);
    }

    /** Grouped search metadata can describe a different label. Read the manufacturer by the exact row ID. */
    private void bindManufacturer(SearchSession search, LinearLayout row, SearchSession.Row item) {
        if (manufacturerSearch != search) {
            manufacturerSearch = search;
            manufacturers.clear();
        }
        if (manufacturers.containsKey(item.id)) {
            if (global != null) global.manufacturer(row, item, manufacturers.get(item.id));
            else showManufacturer(row, item, manufacturers.get(item.id));
            return;
        }
        if (!NomadMedicineLabel.validId(item.id)) return;
        manufacturers.put(item.id, "");
        URI server = library.server;
        labelDetails.execute(() -> {
            if (!search.beginRead()) return;
            String name = "";
            try {
                NomadMedicineLabel label = NomadMedicineLabel.read(server, item.id);
                if (label != null) name = label.text("manufacturer");
            } catch (IOException unavailable) {
                // A failed lookup leaves the Search row usable. Opening it makes a fresh detail request.
            } finally {
                search.endRead();
            }
            String manufacturer = name;
            runOnUiThread(() -> applyManufacturer(search, server, item, manufacturer));
        });
    }

    private void applyManufacturer(SearchSession search, URI server, SearchSession.Row item, String name) {
        if (isDestroyed() || session != search || manufacturerSearch != search
            || library == null || !server.equals(library.server)) return;
        manufacturers.put(item.id, name);
        if (global != null) {
            View card = global.find(search.editions() ? SearchSession.Type.ARTICLES : SearchSession.Type.LABELS, item.id);
            if (card != null) global.manufacturer(card, item, name);
            return;
        }
        SearchSession.Pane pane = search.visible();
        if (name.isEmpty() || pane == null || pane.type != SearchSession.Type.LABELS) return;
        PaneViews views = lists.get(pane.type);
        int index = indexOf(search.showing(pane), item.id);
        View row = views == null || index < 0 ? null : views.rows.getChildAt(index);
        if (row == null) return;
        ResultsPosition position = rowTop(scroll, row) < scroll.getScrollY() ? currentResultsPosition() : null;
        showManufacturer(row, item, name);
        if (position != null) restoreResultsPosition(position);
    }

    private void showManufacturer(View row, SearchSession.Row item, String name) {
        if (name.isEmpty()) return;
        RowViews views = (RowViews) row.getTag();
        views.note.setText(name);
        views.note.setVisibility(View.VISIBLE);
        row.setContentDescription(ReaderText.format("%1$s, %2$s", item.description(), name));
    }

    private void rememberReaderReturn(View row) {
        cancelCatalogRetry();
        resultsPosition = currentResultsPosition();
        articleReturn = new Bundle();
        articleReturn.putInt("width", scroll.getWidth());
        articleReturn.putInt("height", scroll.getHeight());
        articleReturn.putInt("offset", rowTop(scroll, row) - scroll.getScrollY());
        articleReturn.putFloat("font", getResources().getConfiguration().fontScale);
    }

    private void openResult(SearchSession.Pane pane, int index, View row) {
        if (articleReturn != null) return;
        List<SearchSession.Row> rows = session.showing(pane);
        if (index >= rows.size()) return;
        openResult(pane, rows.get(index), row);
    }

    private void openResult(SearchSession.Pane pane, SearchSession.Row hit, View row) {
        if (articleReturn != null) return;
        session.select(pane.type, hit.id);
        if ((pane.type == SearchSession.Type.LABELS || hit.medicine != null) && NomadMedicineLabel.validId(hit.id)) {
            rememberReaderReturn(row);
            hideKeyboard();
            startActivityForResult(NativeMedicineLabelActivity.intent(this, library.server, hit.id, hit.title, theme),
                READ_MEDICINE_LABEL);
            return;
        }
        Book scopedBook = BrowseCatalog.containing(session.scoped() ? session.articleScope() : library.books, hit.id);
        if (scopedBook == null && pane.type == SearchSession.Type.VIDEOS) {
            for (List<Book> group : session.articleGroups()) {
                scopedBook = BrowseCatalog.containing(group, hit.id);
                if (scopedBook != null) break;
            }
        }
        boolean wikipedia = wikipediaResult(hit);
        String source = scopedBook != null ? (session.shelf != null ? BrowseCatalog.sourceTitle(scopedBook, library.books)
            : session.editions() ? scopedBook.sectionName() : BrowseCatalog.title(scopedBook))
            : wikipedia ? "Wikipedia" : null;
        if ((pane.type != SearchSession.Type.ARTICLES && pane.type != SearchSession.Type.VIDEOS) || source == null) {
            later(row, tr(pane.type.one));
            return;
        }
        rememberReaderReturn(row);
        hideKeyboard();
        String server = library.server.toString();
        Intent reader = scopedBook != null && (pane.type == SearchSession.Type.VIDEOS || (session.scoped() && SearchSession.videoItem(scopedBook, hit.id)))
            ? NativeVideoActivity.intent(this, server, library.articleBase(), scopedBook.id, hit.id, theme, source, hit.title, false)
            : NativeArticleActivity.intent(this, wikipedia ? server : null, library.articleBase(), hit.id, theme, source, hit.title)
                .putExtra(NativeArticleActivity.LIBRARY, server);
        startActivityForResult(reader, READ_ARTICLE);
    }

    private boolean wikipediaResult(SearchSession.Row hit) {
        String archive = NativeArticleActivity.archivePath(hit.id);
        if (archive == null) return false;
        for (Book book : library.books) {
            if (archive.equals(book.path)) return book.wikipediaReader();
        }
        // A saved results list can still contain hits from an edition that has disappeared.
        return hit.icon == SearchSession.Icon.WIKIPEDIA || archive.startsWith("/content/wikipedia_");
    }

    /** An empty result row with the approved card shape: a medallion, up to three lines and a chevron. */
    private LinearLayout resultRow(SearchSession.Type type) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(76));
        boolean video = videoTabs();
        boolean compact = video && compactVideoTabs();
        row.setPadding(dp(compact ? 8 : 16), dp(13), dp(compact ? 10 : 14), dp(13));
        row.setElevation(dp(1));
        row.setFocusable(true);
        row.setClickable(true);
        row.setId(View.generateViewId());
        RowViews views = new RowViews();
        boolean illustrated = video || showShelfArt() || (section == null && session != null && !session.editions() && session.scoped() && showCompactBrowseArt());
        if (illustrated) {
            views.art = new ShelfArt(this, theme, ShelfArt.Motif.GUIDES);
            int artSize = dp(compact ? 40 : 48);
            row.addView(views.art, artSize, artSize);
        }
        LinearLayout titles = column();
        views.title = text("", 18, theme.ink);
        views.title.setTypeface(Typeface.create(theme.titleFont, Typeface.NORMAL));
        titles.addView(views.title, MATCH, WRAP);
        views.detail = text("", 14, theme.ink);
        if (global == null && type == SearchSession.Type.LABELS && standardResultsText()) {
            views.title.setLetterSpacing(0.012f);
            views.title.setLineSpacing(0, 1.25f);
            views.detail.setLineSpacing(0, 1.45f);
            views.detail.setPadding(0, dp(1), 0, 0);
        }
        titles.addView(views.detail, MATCH, WRAP);
        views.note = text("", 14, theme.ink);
        titles.addView(views.note, MATCH, WRAP);
        // The row speaks as one line, so its parts stay out of the accessibility tree.
        titles.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        LinearLayout.LayoutParams textPosition = new LinearLayout.LayoutParams(0, WRAP, 1);
        int artGap = compact ? 8 : 12;
        textPosition.setMargins(dp(illustrated ? artGap : 0), 0, dp(10), 0);
        row.addView(titles, textPosition);
        TextView chevron = text("›", 22, theme.action);
        chevron.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        row.addView(chevron, WRAP, WRAP);
        row.setTag(views);
        return row;
    }

    /** Fills a result row. Cards take the shelf colors in turn, with a spine on every second one. */
    private void bind(LinearLayout row, int index, SearchSession.Row result, boolean saved,
                      VideoBookmarks.Entry savedVideo) {
        RowViews views = (RowViews) row.getTag();
        boolean second = (index + 1) % 3 == 2, third = (index + 1) % 3 == 0;
        int fill = second ? theme.shelfTwo
            : third || result.icon == SearchSession.Icon.MAP
                ? theme.shelfThree : theme.shelfOne;
        int spine = second || result.icon == SearchSession.Icon.VIDEOS ? theme.spine : theme.art;
        boolean previous = videoTabs() && session.selectedType() == SearchSession.Type.ARTICLES
            && result.id.equals(session.selectedRow());
        Drawable card = previous ? shelfBackground(fill, spine, theme.focus, 2) : shelfBackground(fill, spine);
        if (global != null || section != null || (browsing() && savedVideos == null && !results)) card = mixedCard(index);
        row.setBackground(new RippleDrawable(ColorStateList.valueOf(0x22000000), card, null));
        Book book = session != null && session.collectionScoped() ? BrowseCatalog.containing(session.articleScope(), result.id) : null;
        if (views.art != null) views.art.setMotif(book == null ? motif(result.icon) : browseBookMotif(book));
        views.title.setText(result.title);
        String detail = savedVideo == null ? result.detail : ReaderText.format("Video · %1$s", savedVideo.source);
        boolean marked = saved || savedVideo != null;
        views.detail.setText(detail);
        views.detail.setVisibility(detail.isEmpty() && !marked ? View.GONE : View.VISIBLE);
        views.detail.setCompoundDrawablePadding(dp(4));
        views.detail.setCompoundDrawablesRelative(marked ? bookmarkIcon(R.drawable.bookmark_filled, dp(13)) : null,
            null, null, null);
        views.note.setText(result.note);
        views.note.setVisibility(result.note.isEmpty() ? View.GONE : View.VISIBLE);
        String description = savedVideo == null ? result.description()
            : result.title + ", " + detail + (result.note.isEmpty() ? "" : ", " + result.note);
        row.setContentDescription(marked ? ReaderText.format("%1$s, Bookmarked", description) : description);
    }

    private static ShelfArt.Motif motif(SearchSession.Icon icon) {
        switch (icon) {
            case WIKIPEDIA: return ShelfArt.Motif.WIKIPEDIA;
            case HEALTH: return ShelfArt.Motif.HEALTH;
            case MAP: return ShelfArt.Motif.MAP;
            case VIDEOS: return ShelfArt.Motif.VIDEOS;
            default: return ShelfArt.Motif.GUIDES;
        }
    }


    /** Lines its children up from the left and continues on a new row when they do not fit. */
    private final class WrapRow extends ViewGroup {
        private int[] lefts = new int[0], tops = new int[0];

        WrapRow() { super(NativeReaderActivity.this); }

        @Override protected void onMeasure(int width, int height) {
            if (lefts.length != getChildCount()) { lefts = new int[getChildCount()]; tops = new int[getChildCount()]; }
            int available = Math.max(0, MeasureSpec.getSize(width) - getPaddingLeft() - getPaddingRight());
            int gap = dp(8), x = 0, y = 0, rowHeight = 0, widest = 0;
            for (int i = 0; i < getChildCount(); i++) {
                View child = getChildAt(i);
                lefts[i] = x;
                tops[i] = y;
                if (child.getVisibility() == GONE) continue;
                child.measure(MeasureSpec.makeMeasureSpec(available, MeasureSpec.AT_MOST), height);
                int w = child.getMeasuredWidth();
                if (x > 0 && x + w > available) {
                    x = 0;
                    y += rowHeight + gap;
                    rowHeight = 0;
                    lefts[i] = x;
                    tops[i] = y;
                }
                x += w + gap;
                rowHeight = Math.max(rowHeight, child.getMeasuredHeight());
                widest = Math.max(widest, x - gap);
            }
            setMeasuredDimension(resolveSize(widest + getPaddingLeft() + getPaddingRight(), width),
                resolveSize(y + rowHeight + getPaddingTop() + getPaddingBottom(), height));
        }

        @Override protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
            for (int i = 0; i < getChildCount(); i++) {
                View child = getChildAt(i);
                if (child.getVisibility() == GONE) continue;
                int x = getPaddingLeft() + lefts[i], y = getPaddingTop() + tops[i];
                child.layout(x, y, x + child.getMeasuredWidth(), y + child.getMeasuredHeight());
            }
        }
    }

    /** The views of one result list in the current results screen. */
    private static final class PaneViews {
        LinearLayout section, rows, details;
        LinearLayout warning;
        LinearLayout restricted, restrictedNames, unavailable, unavailableNames;
        Button more, retry, disclosure;
        ShapeDrawable collapsedMarker, expandedMarker;
        TextView status, inside, explanation;
        /** Whether focus should follow a load once it has changed the list. */
        boolean follow, keyboard, accessibility;

        /** The button that starts a More or a retry. An initial load has none. */
        View control(SearchSession.Action action) {
            if (action == SearchSession.Action.INITIAL) return null;
            return action == SearchSession.Action.MORE ? more : retry;
        }
    }

    private static final class RowViews {
        ShelfArt art;
        TextView title, detail, note;
    }

    private static final class ResultsPosition {
        final int absolute, offset;
        final String type, row;

        ResultsPosition(int absolute, String type, String row, int offset) {
            this.absolute = absolute;
            this.type = type;
            this.row = row;
            this.offset = offset;
        }
    }

    private static final class Kept {
        final String server;
        final NomadLibrary library;
        final SearchSession session;
        final VideoBookmarks.Removal savedVideoUndo;

        Kept(String server, NomadLibrary library, SearchSession session, VideoBookmarks.Removal savedVideoUndo) {
            this.server = server;
            this.library = library;
            this.session = session;
            this.savedVideoUndo = savedVideoUndo;
        }
    }

    private boolean showShelfArt() {
        return getResources().getConfiguration().screenWidthDp > 350;
    }

    private boolean showCompactBrowseArt() {
        return getResources().getConfiguration().screenWidthDp >= 320
            && getResources().getConfiguration().fontScale < 1.7f;
    }

    private StateListDrawable shelfBackground(int fill, int spine) {
        return shelfBackground(fill, spine, theme.seam, 1);
    }

    private StateListDrawable shelfBackground(int fill, int spine, int stroke, int strokeWidth) {
        StateListDrawable state = new StateListDrawable();
        GradientDrawable focus = rounded(fill, theme.focus, 0, 3);
        focus.setCornerRadii(shelfCorners(4, 13));
        state.addState(new int[]{android.R.attr.state_focused}, focus);
        state.addState(new int[]{}, shelfLayers(fill, spine, stroke, strokeWidth));
        return state;
    }

    private StateListDrawable checkedVideoBackground() {
        int shelf = theme.shelfOne;
        int ink = theme.ink;
        int fill = Color.rgb(
            Math.round(.90f * Color.red(shelf) + .10f * Color.red(ink)),
            Math.round(.90f * Color.green(shelf) + .10f * Color.green(ink)),
            Math.round(.90f * Color.blue(shelf) + .10f * Color.blue(ink)));
        GradientDrawable outline = rounded(Color.TRANSPARENT, theme.focus, 0, 3);
        outline.setCornerRadii(shelfCorners(2, 9));
        LayerDrawable focused = new LayerDrawable(new Drawable[]{shelfLayers(fill, theme.art, theme.action, 2), outline});
        // Keep the checked edge and spine visible when keyboard focus follows the row.
        focused.setLayerInset(1, dp(5), dp(4), dp(4), dp(4));
        StateListDrawable state = new StateListDrawable();
        state.addState(new int[]{android.R.attr.state_focused}, focused);
        state.addState(new int[]{}, shelfLayers(fill, theme.art, theme.action, 2));
        return state;
    }

    private LayerDrawable shelfLayers(int fill, int spine, int stroke, int strokeWidth) {
        GradientDrawable cover = rounded(fill, stroke, 0, strokeWidth);
        cover.setCornerRadii(shelfCorners(4, 13));
        GradientDrawable edge = new GradientDrawable();
        edge.setColor(spine);
        edge.setCornerRadii(shelfCorners(4, 0));
        LayerDrawable layers = new LayerDrawable(new Drawable[]{cover, edge});
        layers.setLayerGravity(1, Gravity.START | Gravity.FILL_VERTICAL);
        layers.setLayerWidth(1, dp(4));
        return layers;
    }

    private float[] shelfCorners(int start, int end) {
        return new float[]{dp(start), dp(start), dp(end), dp(end), dp(end), dp(end), dp(start), dp(start)};
    }

    private AlertDialog.Builder dialog() {
        return new AlertDialog.Builder(this, theme == ReaderTheme.NIGHT
            ? android.R.style.Theme_Material_Dialog_Alert : android.R.style.Theme_Material_Light_Dialog_Alert);
    }

    /** Keyboard and accessibility focus a control had before it opened a dialog or menu. */
    private final class FocusReturn {
        private final boolean keyboard, accessibility;

        FocusReturn(View origin) {
            keyboard = origin.isFocused();
            accessibility = origin.isAccessibilityFocused();
        }

        /** Runs once the window has closed and a redraw may have replaced the control. */
        void restore(int controlId) {
            getWindow().getDecorView().post(() -> {
                View target = findViewById(controlId);
                if (target == null) return;
                if (keyboard) target.requestFocus();
                if (accessibility) target.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null);
            });
        }
    }

    /** Whether a screen reader is following the content, as TalkBack does while navigating. */
    private boolean screenReaderActive() {
        return getSystemService(AccessibilityManager.class).isTouchExplorationEnabled()
            || hasAccessibilityFocus(getWindow().getDecorView());
    }

    private static boolean hasAccessibilityFocus(View view) {
        if (view.isAccessibilityFocused()) return true;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++)
                if (hasAccessibilityFocus(group.getChildAt(i))) return true;
        }
        return false;
    }

    /** Moves accessibility focus after a redraw replaced the content a screen reader was following. */
    private void focusForTalkBack(View target) {
        if (target != null) target.post(() ->
            target.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null));
    }

    private void openMaps() {
        if (library == null || !permissionGranted()) return;
        hideKeyboard();
        homeScroll = scroll.getScrollY();
        startActivityForResult(MapReaderActivity.intent(this, library, theme), OPEN_MAPS);
    }

    private final int wikiTileId = View.generateViewId();
    // The section survives settings, rotation and a trip through the article reader.
    private Bundle section;
    private CatalogRetry catalogRetry;

    // Each attempt owns its button and task. Even the same button can launch a new attempt
    // while the first attempt's completion is waiting on the UI thread.
    private static final class CatalogRetry {
        final Button button;
        Future<?> task;

        CatalogRetry(Button button) { this.button = button; }
    }

    private void cancelCatalogRetry() {
        CatalogRetry retry = catalogRetry;
        if (retry == null) return;
        catalogRetry = null;
        retry.task.cancel(true);
        retry.button.setEnabled(true);
        retry.button.setText(tr("Try again"));
    }

    private boolean healthSection() { return section != null && section.getBoolean("health"); }

    private String sectionTitle() { return healthSection() ? "Health & medicine" : "Wikipedia"; }

    private List<Book> availableEditions() {
        List<Book> books = Book.editions(library.books);
        books.removeIf(book -> removedEditions.contains(book.id));
        return books;
    }

    private List<Book> sectionBooks() {
        List<Book> books = new ArrayList<>();
        if (healthSection()) {
            for (Book book : library.books)
                if (book.health && !book.video && book.path != null && !book.id.isEmpty()) books.add(book);
            books.sort((a, b) -> Integer.compare(a.healthOrder(), b.healthOrder()));
        } else return availableEditions();
        books.removeIf(book -> removedEditions.contains(book.id));
        return books;
    }

    private void enterSection(boolean health) {
        hideKeyboard();
        homeScroll = scroll.getScrollY();
        section = new Bundle();
        section.putBoolean("health", health);
        section.putString("server", library.server.toString());
        clearQueryError();
        draw();
    }

    private void leaveSection() {
        hideKeyboard();
        clearQueryError();
        cancelCatalogRetry();
        if (results) {
            for (Book book : session.articleScope()) {
                if (session.removed(book)) removedEditions.add(book.id);
            }
            closeResults();
        } else if (!section.containsKey("book")) {
            int tile = healthSection() ? healthTileId : wikiTileId;
            section = null;
            draw();
            View origin = findViewById(tile);
            if (origin != null) {
                if (screenReaderActive()) focusForTalkBack(origin);
                else origin.requestFocusFromTouch();
            }
            restoreSavedFocus(null, homeScroll, false);
            return;
        }
        section.remove("book");
        draw();
    }

    private final Set<String> removedEditions = new HashSet<>();

    private void catalogWarning(LinearLayout page) {
        add(page, text(tr(healthSection() ? "Health guides are unavailable."
            : "The collection catalog is unavailable."), 16, theme.error), 12);
        Button retry = button(tr("Try again"), false);
        retry.setOnClickListener(v -> retrySection(retry));
        addCompact(page, retry, 12);
    }

    private void retrySection(Button button) {
        if (catalogRetry != null || articleReturn != null || !permissionGranted()) return;
        button.setEnabled(false);
        button.setText(tr("Retrying…"));
        SearchSession previous = session;
        URI address = library.server;
        CatalogRetry retry = new CatalogRetry(button);
        catalogRetry = retry;
        retry.task = worker.submit(() -> {
            NomadLibrary found = null;
            try {
                found = NomadLibrary.discover(address);
            } catch (IOException | JSONException unavailable) {
                // Keep the existing library and its retry action.
            } catch (InterruptedException stopped) {
                Thread.currentThread().interrupt();
                return;
            }
            NomadLibrary refreshed = found;
            runOnUiThread(() -> {
                if (catalogRetry != retry) return;
                catalogRetry = null;
                if (isDestroyed() || !button.isAttachedToWindow() || !home || session != previous
                        || library == null || !address.equals(library.server)) return;
                button.setEnabled(true);
                button.setText(tr("Try again"));
                if (refreshed == null || refreshed.catalogUnavailable) return;
                acceptLibrary(refreshed);
                removedEditions.clear();
                if (results && healthSection() && session.sectionLabels) {
                    String draft = resultsDraft;
                    SearchSession next = NomadSearch.openSection(library, session.query(), sectionBooks(),
                        false, session.editionSelection(), null, true);
                    next.previousSearch = session.previousSearch;
                    displaySearch(next, draft);
                } else draw();
            });
        });
    }

    private void drawSection(LinearLayout page) {
        List<Book> books = sectionBooks();
        String id = section.getString("book");
        Book selected = id == null ? null : BrowseCatalog.byId(books, id);
        add(page, title(selected == null ? tr(sectionTitle()) : selected.searchTitle(), 26), 0);
        boolean labelsAvailable = healthSection() && id == null && (library.labels || library.labelsUnchecked);
        if ((library.catalogUnavailable && !labelsAvailable) || (id != null && selected == null)) {
            add(page, text(tr(library.catalogUnavailable ? (healthSection()
                ? "The collection catalog is unavailable." : "Couldn’t load the Wikipedia editions.")
                : "This edition is no longer available."), 16, theme.error), 12);
            Button retry = button(tr("Try again"), false);
            retry.setOnClickListener(v -> retrySection(retry));
            addCompact(page, retry, 12);
            return;
        }
        if (selected != null) add(page, text(selected.searchSubtitle(), 16, theme.muted), 4);
        if (selected != null || !books.isEmpty() || labelsAvailable) {
            String hint = selected == null ? tr(healthSection() ? "Search health and medicine" : "Search all editions") : selected.searchHint();
            EditText input = field(hint, section.getString(selected == null ? "query" : "draft", ""), 0);
            Bundle pageState = section;
            watchText(input, value -> { pageState.putString(selected == null ? "query" : "draft", value); clearQueryError(); });
            searchField(page, input, hint, tr("Search"), () -> search(input.getText().toString(), input), "section");
            add(page, queryErrorView(), 6);
            if (selected != null) return;
        }
        int index = 0;
        if (labelsAvailable) {
            sectionCard(page, index++, "medicines", tr("Medicines"), tr("Find and read medicine labels"),
                SearchSession.Icon.HEALTH, this::openMedicines);
            if (library.catalogUnavailable) catalogWarning(page);
        }
        for (Book book : books) {
            String subtitle = book.sourceLanguage();
            if (!healthSection() || book.wikiMed()) subtitle += " · " + book.editionKind();
            sectionCard(page, index++, book.id, book.sectionName(), subtitle,
                healthSection() && !book.wikiMed() ? SearchSession.Icon.BOOK : SearchSession.Icon.WIKIPEDIA, () -> {
                    hideKeyboard();
                    section.putString("book", book.id);
                    section.remove("draft");
                    clearQueryError();
                    draw();
                });
        }
        if (index == 0) add(page, text(tr(healthSection() ? "No collections are available." : "No Wikipedia editions are installed."), 16, theme.muted), 12);
        restoreSavedFocus(section.getString("origin"), section.getInt("scroll"), false, false);
    }

    private void sectionCard(LinearLayout page, int index, String key, String title, String detail,
                             SearchSession.Icon icon, Runnable open) {
        LinearLayout row = sourceCard(page, index, key, title, detail, icon);
        String tag = "source-" + key;
        row.setTag(tag);
        row.setOnClickListener(v -> {
            section.putString("origin", tag);
            section.putInt("scroll", scroll.getScrollY());
            open.run();
        });
    }

    private LinearLayout sourceCard(LinearLayout page, int index, String key, String title, String detail,
                                    SearchSession.Icon icon) {
        LinearLayout row = resultRow(SearchSession.Type.ARTICLES);
        prepareCard(row, icon);
        bind(row, index, new SearchSession.Row(key, title, detail, "", icon), false, null);
        add(page, row, 8);
        return row;
    }

    private void prepareCard(LinearLayout card, SearchSession.Icon icon) {
        card.setPaddingRelative(dp(16), dp(10), dp(12), dp(10));
        RowViews parts = (RowViews) card.getTag();
        parts.detail.setPadding(0, dp(3), 0, 0);
        if (showShelfArt()) {
            card.removeView(parts.art);
            card.addView(medallion(icon), 0, new LinearLayout.LayoutParams(dp(48), dp(48)));
            parts.art = null;
        }
    }

    private void searchSection(String query, boolean narrowing) {
        Bundle origin = section == null ? browsePage() : section;
        boolean direct = origin.containsKey("book");
        boolean labels = healthSection() && !direct && (library.labels || library.labelsUnchecked);
        BrowseCatalog.Shelf shelf = section == null ? browseShelf() : null;
        List<Book> scope;
        Set<String> selection = Collections.emptySet();
        if (results) {
            scope = session.articleScope();
            selection = session.editionSelection();
            labels = session.sectionLabels;
        } else {
            searchTools = new Bundle();
            scope = section == null ? new ArrayList<>(BrowseCatalog.books(library.books, shelf)) : sectionBooks();
            if (direct) scope.removeIf(book -> !book.id.equals(origin.getString("book")));
            if (section == null || !direct) {
                origin.putInt("scroll", scroll.getScrollY());
                if (section != null) section.putString("origin", "section-query");
            }
        }
        if (scope.isEmpty() && !labels) return;
        SearchSession next = NomadSearch.openSection(library, query, scope, direct, selection, shelf, labels);
        if (narrowing) {
            searchTools.putInt("order", session.broaderOrder().ordinal());
            session.revertSelection();
            rememberSearch(next, "search-filter", session.query());
        } else if (results) next.previousSearch = session.previousSearch;
        searchTools.remove("lookup");
        searchTools.remove("lookup-scroll");
        searchTools.putBoolean("expanded", false);
        searchTools.putInt("order", 0);
        displaySearch(next);
    }

    private void rememberSearch(SearchSession next, String trigger, String draft) {
        session.pause();
        next.previousSearch = session.snapshot();
        searchTools.putString("draft", draft);
        searchTools.putString("trigger", trigger);
        searchTools.putInt("return-scroll", scroll.getScrollY());
        searchTools.putBoolean("expanded", false);
        searchTools.remove("lookup");
        searchTools.remove("lookup-scroll");
        Bundle parent = searchTools;
        searchTools = new Bundle();
        searchTools.putBundle("parent", parent);
    }

    private void broadenSearch(boolean menu) {
        String query = resultsDraft.trim();
        if (query.isEmpty()) {
            search("", (EditText) scroll.findViewWithTag("search-query"));
            return;
        }
        SearchSession next = NomadSearch.open(library, query, 0);
        rememberSearch(next, menu ? "menu" : "broaden", resultsDraft);
        displaySearch(next);
    }

    private void restoreScopedSearch() {
        SearchSession parent = SearchSession.restore(session.previousSearch);
        Bundle state = searchTools.getBundle("parent");
        if (parent == null || state == null) return;
        hideKeyboard();
        closeResults();
        searchTools = state;
        session = parent;
        NomadSearch.reconnect(library, session);
        results = true;
        resultsDraft = state.getString("draft", session.query());
        int position = state.getInt("return-scroll");
        resultsPosition = new ResultsPosition(position, null, null, 0);
        draw();
        String trigger = state.getString("trigger");
        if ("menu".equals(trigger)) {
            View more = findViewById(moreOptionsId);
            if (screenReaderActive()) focusForTalkBack(more);
            else more.requestFocusFromTouch();
            trigger = null;
        }
        restoreSavedFocus(trigger, position, false, false);
        startReading();
    }

    private void displaySearch(SearchSession next) {
        displaySearch(next, next.query());
    }

    private void displaySearch(SearchSession next, String draft) {
        hideKeyboard();
        closeResults();
        session = next;
        resultsDraft = draft;
        resultsPosition = new ResultsPosition(0, null, null, 0);
        results = true;
        draw();
        if (screenReaderActive()) focusForTalkBack(findViewById(resultsHeadingId));
        startReading();
    }

    private void openMedicines() {
        if (library == null || !permissionGranted()) return;
        cancelCatalogRetry();
        hideKeyboard();
        if (section == null) homeScroll = scroll.getScrollY();
        startActivityForResult(NativeMedicinesActivity.intent(this, library.server, theme)
            .putExtra("direct", section != null), OPEN_MEDICINES);
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) restoreHomeTile();
    }

    private void restoreHomeTile() {
        if ((!restoreMapsFocus && !restoreHealthFocus) || !home || results || !hasWindowFocus()) return;
        View tile = findViewById(restoreMapsFocus ? mapsTileId : healthTileId);
        if (tile == null) return;
        restoreMapsFocus = false;
        restoreHealthFocus = false;
        ScrollView viewport = scroll;
        viewport.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener() {
            @Override public boolean onPreDraw() {
                viewport.getViewTreeObserver().removeOnPreDrawListener(this);
                if (scroll != viewport || !tile.isAttachedToWindow()) return true;
                if (screenReaderActive()) focusForTalkBack(tile);
                else {
                    tile.setFocusableInTouchMode(true);
                    tile.requestFocus();
                }
                viewport.scrollTo(0, homeScroll);
                return true;
            }
        });
        viewport.invalidate();
    }

    private void later(View trigger, String destination) {
        FocusReturn origin = new FocusReturn(trigger);
        hideKeyboard();
        dialog().setTitle(destination).setMessage(tr("This screen is planned for a later native development build."))
            .setPositiveButton(tr("OK"), null).setOnDismissListener(d -> origin.restore(trigger.getId())).show();
    }

    private EditText field(String hint, String value, int variation) {
        EditText field = new EditText(this);
        field.setId(View.generateViewId());
        field.setSingleLine(true);
        field.setInputType(InputType.TYPE_CLASS_TEXT | variation | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        field.setTextSize(16);
        field.setTextColor(theme.ink);
        field.setHintTextColor(theme.muted);
        field.setHint(hint);
        field.setText(value);
        field.setMinHeight(dp(48));
        field.setPadding(dp(12), dp(8), dp(12), dp(8));
        field.setBackground(focusableBackground(theme.field, theme.edge, theme.focus, theme.ink, theme.controlRadius));
        return field;
    }

    private Button button(String label, boolean primary) {
        Button button = new Button(this);
        button.setAllCaps(false);
        button.setText(label);
        button.setTextSize(16);
        button.setTextColor(primary ? theme.onAction : theme.ink);
        button.setMinHeight(dp(48));
        button.setMinWidth(dp(48));
        button.setPadding(dp(12), dp(8), dp(12), dp(8));
        button.setStateListAnimator(null);
        int fill = primary ? theme.action : theme.field;
        button.setBackground(focusableBackground(fill, primary ? fill : theme.edge,
            primary ? theme.onAction : theme.focus, theme.ink, theme.controlRadius));
        return button;
    }

    private boolean standardResultsText() { return getResources().getConfiguration().fontScale < 1.5f; }

    private Button resultButton(String label, boolean primary) {
        Button button = button(label, primary);
        if (standardResultsText()) {
            button.setTypeface(Build.VERSION.SDK_INT >= 28 ? Typeface.create(Typeface.DEFAULT, 600, false) : Typeface.DEFAULT_BOLD);
        }
        return button;
    }

    private ShapeDrawable backChevron() {
        Path path = new Path();
        path.moveTo(9, 2.5f);
        path.lineTo(3.5f, 8);
        path.lineTo(9, 13.5f);
        int size = dp(16);
        ShapeDrawable chevron = new ShapeDrawable(new PathShape(path, 16, 16));
        chevron.setBounds(0, 0, size, size);
        Paint paint = chevron.getPaint();
        paint.setColor(theme.ink);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2);
        paint.setAntiAlias(true);
        chevron.setAutoMirrored(true);
        return chevron;
    }

    private ShapeDrawable disclosureMarker(boolean expanded) {
        Path path = new Path();
        if (expanded) {
            path.moveTo(2, 5);
            path.lineTo(8, 11);
            path.lineTo(14, 5);
        } else {
            path.moveTo(5, 2);
            path.lineTo(11, 8);
            path.lineTo(5, 14);
        }
        int size = dp(16);
        ShapeDrawable marker = new ShapeDrawable(new PathShape(path, 16, 16));
        marker.setBounds(0, 0, size, size);
        marker.getPaint().setColor(theme.ink);
        marker.getPaint().setAntiAlias(true);
        marker.getPaint().setStyle(Paint.Style.STROKE);
        marker.getPaint().setStrokeWidth(2);
        marker.setAutoMirrored(!expanded);
        return marker;
    }

    private Button textButton(String label) {
        Button button = button(label, false);
        button.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        button.setTextColor(theme.action);
        button.setPadding(dp(2), dp(6), dp(2), dp(6));
        button.setBackground(focusableBackground(theme.paper, theme.paper, theme.focus, theme.ink, 6));
        return button;
    }

    private TextView title(String label, int size) {
        TextView view = text(label, size, theme.ink);
        view.setTypeface(Typeface.create(theme.titleFont, Typeface.NORMAL));
        if (Build.VERSION.SDK_INT >= 28) view.setAccessibilityHeading(true);
        return view;
    }

    private TextView text(String label, int size, int color) {
        TextView view = new TextView(this);
        view.setText(label);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setIncludeFontPadding(false);
        view.setLineSpacing(dp(2), 1f);
        return view;
    }

    private RippleDrawable focusableBackground(int fill, int stroke, int focus, int ripple, int radius) {
        StateListDrawable rounded = new StateListDrawable();
        rounded.addState(new int[]{android.R.attr.state_focused}, rounded(fill, focus, radius, 3));
        rounded.addState(new int[]{}, rounded(fill, stroke, radius, 1));
        return new RippleDrawable(ColorStateList.valueOf((ripple & 0x00ffffff) | 0x24000000), rounded, null);
    }

    private GradientDrawable rounded(int fill, int stroke, int radius, int strokeWidth) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(fill);
        shape.setCornerRadius(dp(radius));
        shape.setStroke(dp(strokeWidth), stroke);
        return shape;
    }

    private void hideKeyboard() {
        View focus = getCurrentFocus();
        if (focus != null) getSystemService(InputMethodManager.class).hideSoftInputFromWindow(focus.getWindowToken(), 0);
    }

    private void watchText(EditText field, java.util.function.Consumer<String> update) {
        field.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence value, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence value, int start, int before, int count) {
                update.accept(value.toString());
            }
            @Override public void afterTextChanged(Editable value) {}
        });
    }

    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private void add(LinearLayout layout, View child, int top) {
        LinearLayout.LayoutParams position = new LinearLayout.LayoutParams(MATCH, WRAP);
        position.topMargin = dp(top);
        layout.addView(child, position);
    }

    private int dp(int size) {
        return Math.round(size * getResources().getDisplayMetrics().density);
    }

    private final class BoundedColumn extends LinearLayout {
        private final int maximum;

        BoundedColumn(int maximum) {
            super(NativeReaderActivity.this);
            this.maximum = dp(maximum);
        }

        @Override protected void onMeasure(int width, int height) {
            super.onMeasure(MeasureSpec.makeMeasureSpec(Math.min(MeasureSpec.getSize(width), maximum),
                MeasureSpec.EXACTLY), height);
        }
    }
}
