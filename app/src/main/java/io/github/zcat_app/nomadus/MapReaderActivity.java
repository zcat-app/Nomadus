package io.github.zcat_app.nomadus;

import static io.github.zcat_app.nomadus.ReaderText.tr;

import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.ShapeDrawable;
import android.graphics.drawable.StateListDrawable;
import android.graphics.drawable.shapes.PathShape;
import android.location.Location;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.TextWatcher;
import android.text.method.LinkMovementMethod;
import android.text.style.ClickableSpan;
import android.text.style.ForegroundColorSpan;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.accessibility.AccessibilityManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import android.window.OnBackInvokedDispatcher;
import java.io.IOException;
import java.net.URI;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Maps hub, installed regions and the viewer for the active NOMAD connection. */
public final class MapReaderActivity extends ReaderActivity {
    private static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    private static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;
    private static final String SERVER = "map-server", REGIONS = "map-regions", THEME = "map-theme";
    private static final String OPENSTREETMAP = "OpenStreetMap contributors", PROTOMAPS = "Protomaps";
    private enum Failure { CONNECTION, VIEWER }
    private enum ListPage { MAPS, REGIONS, SAVED }
    private enum Panel { NONE, PLACES, DROP, PIN, NAME, SAVED, LOCATION, FIX }
    private static final int REQUEST_LOCATION = 31;
    private static final String SEARCH_OPENER = "search-area";
    private static final String OPTIONS_OPENER = "map-options";
    private static final String LOCATION_PROMPT = "Use your phone’s location to center this map once.";
    private static final String LOCATION_STOPPED = "Location lookup stopped.";
    private static final String LOCATION_EXPLORE = "location-explore";

    private URI server;
    private ReaderTheme theme;
    private List<Region> regions;
    private SavedMapPlaces addressBook;
    private ListPage listPage = ListPage.MAPS;
    private boolean regionsFromSaved;
    private final ArrayDeque<Bundle> listViewerParents = new ArrayDeque<>();
    private Region region;
    private SavedMapPlaces.Place openedPlace, confirmedPlace;
    private MapPosition camera, pin;
    private Panel panel = Panel.NONE, optionsParent = Panel.NONE;
    private Panel locationOrigin = Panel.PLACES, nameOrigin = Panel.PIN;
    private MapLocationLookup location;
    private final ArrayDeque<Bundle> fixParents = new ArrayDeque<>();
    private final ArrayDeque<Bundle> pinParents = new ArrayDeque<>();
    private double pinAccuracy = Double.NaN;
    private String locationMessage = tr(LOCATION_PROMPT);
    private boolean locationOutside, permissionPending, locateWhenReady, resumed;
    private String draft = "", pendingName;
    private String panelFocusOnReady;
    private ScrollView scroll;
    private int listPosition, savedPosition;
    private FrameLayout stage;
    private MapWebView web;
    private LinearLayout mapRail, dock;
    private ScrollView compactViewer;
    private View dockHost;
    private TextView status, mapAccuracy, credit, viewerTitle, recoveryMessage, recoveryCoordinates, panelMessage;
    private ScrollView recovery;
    private Button retry, placesButton, saveButton;
    private Failure failure;
    private boolean repeatedFailure, retryHadFocus, retryHadAccessibilityFocus, ready;
    private final ExecutorService coverageWorker = Executors.newSingleThreadExecutor();
    private Future<?> regionCheck;
    private int viewerGeneration;
    private Bundle searchViewerParent;
    private String searchQuery = "", searchPinName;
    private Button viewerBack;
    private ScrollView mapOptionsPopup;
    private LinearLayout mapOptionsContent;
    private LinearLayout mapSearchBar;
    private ImageButton searchExpand, searchSubmit;
    private ScrollView searchOverlay;
    private EditText searchField;
    private Button coordinatesReadout;
    private TextView searchNotice;
    private LinearLayout searchResults;
    private List<SavedMapPlaces.Place> searchSavedPlaces;
    private List<MapSearch.Result> searchLabels;
    private int searchRequest;
    private MapPosition searchResultCamera;
    private boolean searchExpanded = true, searchRequested, searchAreaChanged, searchAfterRetry, partialMap;
    private String readoutBackdrop;
    private final Runnable syncReadoutBackdrop = this::updateReadoutBackdrop;
    private final Runnable timeout = () -> showMapError(Failure.CONNECTION);

    private static final String FROM_SAVED = "home-saved-place";

    static Intent savedPlaceIntent(Activity activity, NomadLibrary library, ReaderTheme theme, String id) {
        return intent(activity, library, theme).putExtra(FROM_SAVED, id);
    }

    static Intent intent(Activity activity, NomadLibrary library, ReaderTheme theme) {
        return new Intent(activity, MapReaderActivity.class)
            .putExtra(SERVER, library.server.toString())
            .putExtra(REGIONS, new ArrayList<>(library.regions))
            .putExtra(THEME, theme.label);
    }

    @SuppressWarnings("unchecked")
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        String address = getIntent().getStringExtra(SERVER);
        regions = (ArrayList<Region>) getIntent().getSerializableExtra(REGIONS);
        if (address == null || regions == null) { finish(); return; }
        server = URI.create(address);
        theme = ReaderTheme.fromLabel(getIntent().getStringExtra(THEME));
        addressBook = new SavedMapPlaces(this, server);
        location = new MapLocationLookup(getSystemService(LocationManager.class));
        if (state != null) {
            listPage = ListPage.valueOf(state.getString("map-list", ListPage.MAPS.name()));
            regionsFromSaved = state.getBoolean("regions-from-saved");
            listPosition = state.getInt("list-position");
            savedPosition = state.getInt("saved-position");
            ArrayList<Bundle> parents = state.getParcelableArrayList("saved-list-parents");
            if (parents != null) listViewerParents.addAll(parents);
            restoreViewer(state.getBundle("viewer"));
        }
        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::goBack);
        }
        if (state == null && getIntent().hasExtra(FROM_SAVED)) {
            SavedMapPlaces.Place place = findPlace(getIntent().getStringExtra(FROM_SAVED));
            if (place == null) finish();
            else showSavedPlace(place);
            return;
        }
        draw(state == null ? null : state.getString("viewer-panel-focus"));
        if (state != null && failure != null && state.getBoolean("retrying-map")) startMap();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        rememberListPosition();
        state.putString("map-list", listPage.name());
        state.putBoolean("regions-from-saved", regionsFromSaved);
        state.putInt("list-position", listPosition);
        state.putInt("saved-position", savedPosition);
        state.putParcelableArrayList("saved-list-parents", new ArrayList<>(listViewerParents));
        state.putString("viewer-panel-focus", panelFocusOnReady);
        if (viewingMap()) state.putBundle("viewer", viewerState());
        state.putBoolean("retrying-map", failure != null && (web != null || regionCheck != null));
        super.onSaveInstanceState(state);
    }

    private Bundle viewerState() {
        Bundle state = new Bundle();
        if (region != null) state.putString("region", region.id);
        if (openedPlace != null) state.putString("opened-place", openedPlace.id);
        if (confirmedPlace != null) state.putString("confirmed-place", confirmedPlace.id);
        if (camera != null) state.putString("camera", camera.state());
        if (pin != null) state.putString("pin", pin.state());
        state.putParcelableArrayList("pin-parents", new ArrayList<>(pinParents));
        state.putParcelableArrayList("fix-parents", new ArrayList<>(fixParents));
        state.putDouble("pin-accuracy", pinAccuracy);
        state.putString("location-origin", locationOrigin.name());
        state.putString("name-origin", nameOrigin.name());
        state.putString("location-message", location.running() ? tr(LOCATION_STOPPED) : locationMessage);
        state.putBoolean("location-outside", locationOutside);
        state.putBoolean("location-permission-pending", permissionPending);
        state.putBoolean("locate-when-ready", locateWhenReady);
        state.putString("panel", panel.name());
        state.putString("options-parent", optionsParent.name());
        state.putString("draft", draft);
        state.putString("search-query", searchQuery);
        state.putBoolean("search-expanded", searchExpanded);
        state.putBoolean("search-requested", searchRequested);
        state.putBoolean("search-area-changed", searchAreaChanged);
        state.putString("search-pin-name", searchPinName);
        state.putBundle("search-viewer-parent", searchViewerParent);
        state.putBoolean("search-after-retry", searchAfterRetry);
        if (failure != null) {
            state.putString("map-failure", failure.name());
            state.putBoolean("repeated-map-failure", repeatedFailure);
            state.putBoolean("retry-keyboard-focus", web == null && regionCheck == null ? retry.isFocused() : retryHadFocus);
            state.putBoolean("retry-accessibility-focus", web == null && regionCheck == null
                ? retry.isAccessibilityFocused() : retryHadAccessibilityFocus);
        }
        return state;
    }

    private void restoreViewer(Bundle state) {
        if (state == null) return;
        openedPlace = findPlace(state.getString("opened-place"));
        confirmedPlace = findPlace(state.getString("confirmed-place"));
        region = findRegion(state.getString("region"));
        camera = MapPosition.read(state.getString("camera"));
        pin = MapPosition.read(state.getString("pin"));
        pinParents.clear();
        ArrayList<Bundle> priorPins = state.getParcelableArrayList("pin-parents");
        if (priorPins != null) pinParents.addAll(priorPins);
        fixParents.clear();
        ArrayList<Bundle> priorFixes = state.getParcelableArrayList("fix-parents");
        if (priorFixes != null) fixParents.addAll(priorFixes);
        pinAccuracy = state.getDouble("pin-accuracy", Double.NaN);
        locationOrigin = restoredPanel(state.getString("location-origin", Panel.PLACES.name()));
        nameOrigin = restoredPanel(state.getString("name-origin", Panel.PIN.name()));
        locationMessage = state.getString("location-message", tr(LOCATION_PROMPT));
        locationOutside = state.getBoolean("location-outside");
        permissionPending = state.getBoolean("location-permission-pending");
        locateWhenReady = state.getBoolean("locate-when-ready");
        panel = restoredPanel(state.getString("panel", Panel.NONE.name()));
        optionsParent = restoredPanel(state.getString("options-parent", Panel.NONE.name()));
        draft = state.getString("draft", "");
        searchQuery = state.getString("search-query", "");
        searchExpanded = state.getBoolean("search-expanded", true);
        searchRequested = state.getBoolean("search-requested");
        searchAreaChanged = state.getBoolean("search-area-changed");
        searchPinName = state.getString("search-pin-name");
        searchViewerParent = state.getBundle("search-viewer-parent");
        searchAfterRetry = state.getBoolean("search-after-retry");
        String error = state.getString("map-failure");
        failure = error == null ? null : Failure.valueOf(error);
        repeatedFailure = state.getBoolean("repeated-map-failure");
        retryHadFocus = state.getBoolean("retry-keyboard-focus");
        retryHadAccessibilityFocus = state.getBoolean("retry-accessibility-focus");
    }

    private static Panel restoredPanel(String name) {
        switch (name) {
            case "SEARCH":
            case "COORDINATES": return Panel.PLACES;
            case "FIX_DETAILS": return Panel.FIX;
            default: return Panel.valueOf(name);
        }
    }

    private SavedMapPlaces.Place findPlace(String id) {
        try {
            return addressBook.find(id);
        } catch (JSONException unreadable) {
            return null;
        }
    }

    private Region findRegion(String id) {
        for (Region item : regions) if (item.id.equals(id)) return item;
        return null;
    }

    private boolean viewingMap() {
        return region != null || openedPlace != null;
    }

    @Override protected void onResume() {
        super.onResume();
        resumed = true;
        if (web != null) web.onResume();
        if ((web != null || regionCheck != null) && !lanAllowed()) showMapError(Failure.CONNECTION);
        beginLocationWhenReady();
    }

    @Override protected void onPause() {
        resumed = false;
        if (location != null && location.running()) {
            location.stop();
            locationMessage = tr(LOCATION_STOPPED);
            renderPanel(null);
        }
        if (web != null) web.onPause();
        super.onPause();
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grants) {
        super.onRequestPermissionsResult(requestCode, permissions, grants);
        if (requestCode != REQUEST_LOCATION || !permissionPending) return;
        permissionPending = false;
        if (panel != Panel.LOCATION) return;
        if (hasLocationPermission()) {
            locateWhenReady = true;
            beginLocationWhenReady();
        } else {
            locationFailed(tr("Location access is off. You can allow it in Android Settings under Apps → Nomadus → Permissions."));
        }
    }

    @Override public void onBackPressed() {
        goBack();
    }

    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        if (ready && event.getKeyCode() == KeyEvent.KEYCODE_ESCAPE && event.getAction() == KeyEvent.ACTION_UP
                && !event.isCanceled()) {
            if (dismissMapSearchResults()) return true;
            if (searchExpanded && (searchField.hasFocus() || searchSubmit.hasFocus())) {
                collapseMapSearch();
                return true;
            }
        }
        return super.dispatchKeyEvent(event);
    }

    @Override protected void onDestroy() {
        closeMap();
        coverageWorker.shutdownNow();
        super.onDestroy();
    }

    private void goBack() {
        if (viewingMap()) {
            if (ready && searchField.hasFocus() && mapSearchKeyboardVisible()) hideKeyboard();
            else if (ready && dismissMapSearchResults()) return;
            else if (ready && panel != Panel.NONE) dismissPanel();
            else leaveViewer();
        } else if (hasListViewerParent()) {
            Bundle parent = listViewerParents.removeLast();
            listPage = ListPage.valueOf(parent.getString("list-page"));
            regionsFromSaved = parent.getBoolean("regions-from-saved");
            listPosition = parent.getInt("list-position");
            savedPosition = parent.getInt("saved-position");
            restoreViewer(parent);
            draw(parent.getString("opener", "saved-places"));
        } else if (listPage == ListPage.REGIONS && regionsFromSaved) {
            regionsFromSaved = false;
            listPage = ListPage.SAVED;
            draw("empty-explore");
        } else if (listPage != ListPage.MAPS) {
            String selected = listPage == ListPage.REGIONS ? "explore" : "saved-places";
            listPage = ListPage.MAPS;
            draw(selected);
        } else finish();
    }

    private boolean hasListViewerParent() {
        Bundle parent = listViewerParents.peekLast();
        return parent != null && listPage.name().equals(parent.getString("destination", ListPage.SAVED.name()))
            && !(listPage == ListPage.REGIONS && regionsFromSaved);
    }

    private void leaveViewer() {
        if (searchViewerParent != null) {
            restoreViewer(searchViewerParent);
            draw(SEARCH_OPENER);
            return;
        }
        if (directSavedPlace()) {
            finish();
            return;
        }
        String selected = openedPlace == null ? region.id : openedPlace.id;
        if (panel == Panel.NAME) hideKeyboard();
        clearViewer();
        draw(selected);
    }

    private void clearViewer() {
        searchViewerParent = null;
        searchQuery = "";
        searchExpanded = true;
        searchRequested = searchAreaChanged = false;
        searchResultCamera = null;
        searchPinName = null;
        searchAfterRetry = false;
        region = null;
        openedPlace = confirmedPlace = null;
        camera = pin = null;
        pinAccuracy = Double.NaN;
        pinParents.clear();
        fixParents.clear();
        locationOrigin = Panel.PLACES;
        nameOrigin = Panel.PIN;
        locationMessage = tr(LOCATION_PROMPT);
        locationOutside = permissionPending = locateWhenReady = false;
        panel = optionsParent = Panel.NONE;
        draft = "";
        failure = null;
        repeatedFailure = retryHadFocus = retryHadAccessibilityFocus = false;
        pendingName = null;
    }

    private void showSavedPlaces() {
        showViewerList(ListPage.SAVED, "saved-places");
    }

    private void showViewerList(ListPage destination, String opener) {
        Bundle parent = viewerState();
        parent.putString("viewer-title", viewerName());
        parent.putString("list-page", listPage.name());
        parent.putBoolean("regions-from-saved", regionsFromSaved);
        parent.putInt("list-position", listPosition);
        parent.putInt("saved-position", savedPosition);
        parent.putString("destination", destination.name());
        parent.putString("opener", opener);
        listViewerParents.addLast(parent);
        clearViewer();
        listPage = destination;
        if (destination == ListPage.REGIONS) {
            listPosition = 0;
            regionsFromSaved = false;
        } else {
            savedPosition = 0;
        }
        draw(null);
    }

    private void rememberListPosition() {
        if (scroll != null && listPage == ListPage.REGIONS) listPosition = scroll.getScrollY();
        if (scroll != null && listPage == ListPage.SAVED) savedPosition = scroll.getScrollY();
    }

    private void draw(String returningTo) {
        closeMap();
        scroll = null;
        LinearLayout root = column();
        root.setBackgroundColor(theme.paper);
        LinearLayout mast = column();
        root.addView(mast, MATCH, WRAP);
        boolean viewer = viewingMap();
        View focus = viewer ? drawViewer(root, mast) : drawList(root, mast, returningTo);
        panelFocusOnReady = viewer ? returningTo : null;
        setContentView(root);
        installInsets(root, mast, viewer ? theme.field : theme.mast);
        focus.post(() -> {
            if (!focus.isAttachedToWindow()) return;
            if (touchExploration())
                focus.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null);
            if (!viewer && returningTo != null && listPage == ListPage.SAVED) {
                focus.setFocusableInTouchMode(true);
                focus.requestFocus();
            } else if (returningTo != null && !focus.isInTouchMode()) focus.requestFocus();
        });
        if (viewer) {
            if (failure == null) startMap();
            else showRecovery();
        }
    }

    private View drawList(LinearLayout root, LinearLayout mast, String returningTo) {
        mast.setBackgroundColor(theme.mast);
        SpannableString wordmark = new SpannableString("◧ Nomadus");
        wordmark.setSpan(new ForegroundColorSpan(theme.mark), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        TextView brand = text(wordmark, 22, theme.brand);
        brand.setTypeface(Typeface.create(theme.brandFont, Typeface.NORMAL));
        brand.setContentDescription("Nomadus");
        brand.setMinHeight(dp(64));
        brand.setGravity(Gravity.CENTER_VERTICAL);
        brand.setPadding(dp(16), dp(8), dp(16), dp(8));
        mast.addView(brand, MATCH, WRAP);
        if (theme == ReaderTheme.DAYLIGHT) rule(mast, 0xffadbed0);
        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        root.addView(scroll, new LinearLayout.LayoutParams(MATCH, 0, 1));
        FrameLayout centered = new FrameLayout(this);
        scroll.addView(centered, MATCH, WRAP);
        LinearLayout body = column();
        body.setPadding(dp(16), dp(11), dp(16), dp(24));
        int width = Math.min(608, getResources().getConfiguration().screenWidthDp);
        centered.addView(body, new FrameLayout.LayoutParams(dp(width), WRAP, Gravity.TOP | Gravity.CENTER_HORIZONTAL));

        String titleText;
        String backText;
        switch (listPage) {
            case REGIONS:
                titleText = tr("Explore maps");
                backText = hasListViewerParent() ? ReaderText.format("Back to %1$s", listViewerParents.getLast().getString("viewer-title"))
                    : regionsFromSaved ? tr("Back to Saved places") : tr("Back to Maps");
                break;
            case SAVED:
                titleText = tr("Saved places");
                backText = hasListViewerParent() ? ReaderText.format("Back to %1$s", listViewerParents.getLast().getString("viewer-title"))
                    : tr("Back to Maps");
                break;
            default:
                titleText = tr("Maps");
                backText = tr("Back to Home");
        }
        body.addView(backButton(backText, theme.paper), WRAP, WRAP);
        TextView title = title(titleText, 28);
        add(body, title, 2);
        View focus = title;
        if (listPage == ListPage.REGIONS) {
            int order = 0;
            for (Region item : regions) {
                View row = row(item.displayName(), item.global ? tr("See the whole world") : tr("Regional map"), order++, ShelfArt.Motif.MAP, () -> {
                    rememberListPosition();
                    region = item;
                    draw(null);
                });
                add(body, row, 8);
                if (item.id.equals(returningTo)) focus = row;
            }
            if (regions.isEmpty()) add(body, text(tr("No maps are available from this library."), 16, theme.muted), 10);
            restoreListPosition(listPosition);
        } else if (listPage == ListPage.SAVED) {
            focus = drawSavedList(body, title, returningTo);
            restoreListPosition(savedPosition);
        } else {
            View exploreMaps = row(tr("Explore maps"), tr("World overview and regional maps"), 0, ShelfArt.Motif.MAP, () -> {
                listPage = ListPage.REGIONS;
                listPosition = 0;
                draw(null);
            });
            View saved = row(tr("Saved places"), tr("Your personal address book"), 1, ShelfArt.Motif.PIN, () -> {
                listPage = ListPage.SAVED;
                savedPosition = 0;
                draw(null);
            });
            add(body, exploreMaps, 8);
            add(body, saved, 8);
            if ("explore".equals(returningTo)) focus = exploreMaps;
            if ("saved-places".equals(returningTo)) focus = saved;
        }
        return focus;
    }

    private View drawSavedList(LinearLayout body, View title, String returningTo) {
        List<SavedMapPlaces.Place> entries;
        try {
            entries = addressBook.read();
        } catch (JSONException unreadable) {
            add(body, text(tr("Saved places could not be read on this device."), 16, theme.error), 10);
            return title;
        }
        if (entries.isEmpty()) {
            add(body, text(tr("No saved places. Save a spot from a map to find it here."), 16, theme.ink), 10);
            Button exploreMaps = placeButton(tr("Explore maps"), true, () -> {
                listPage = ListPage.REGIONS;
                regionsFromSaved = true;
                listPosition = 0;
                draw(null);
            });
            add(body, exploreMaps, 8);
            return "empty-explore".equals(returningTo) ? exploreMaps : title;
        }
        int order = 0;
        View focus = title;
        for (SavedMapPlaces.Place entry : entries) {
            String details = entry.regionLabel(regions) + " · " + entry.position.coordinates();
            if (MapLocation.validAccuracy(entry.accuracy)) details += " · " + MapLocation.accuracyLabel(entry.accuracy);
            View item = row(entry.name, details, order++, ShelfArt.Motif.PIN, () -> {
                    rememberListPosition();
                    showSavedPlace(entry);
                });
            add(body, item, 8);
            if (entry.id.equals(returningTo)) focus = item;
        }
        return focus;
    }

    private void showSavedPlace(SavedMapPlaces.Place place) {
        openedPlace = place;
        region = findRegion(place.regionId);
        pin = camera = place.position;
        pinAccuracy = place.accuracy;
        draw(null);
    }

    private void restoreListPosition(int position) {
        if (position == 0) return;
        ScrollView list = scroll;
        list.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override public void onLayoutChange(View view, int left, int top, int right, int bottom,
                                                 int oldLeft, int oldTop, int oldRight, int oldBottom) {
                list.removeOnLayoutChangeListener(this);
                list.scrollTo(0, position);
            }
        });
    }

    private View row(String name, String description, int order, ShelfArt.Motif motif, Runnable action) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(76));
        row.setPaddingRelative(dp(16), dp(12), dp(14), dp(12));
        row.setBackground(shelf(order));
        row.setElevation(dp(1));
        row.setFocusable(true);
        row.setContentDescription(ReaderText.format("%1$s, %2$s", name, description));
        row.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View view, AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(view, info);
                info.setClassName(Button.class.getName());
            }
        });
        row.setOnClickListener(v -> action.run());
        boolean illustrated = getResources().getConfiguration().screenWidthDp > 350
            && getResources().getConfiguration().fontScale < 1.5f;
        if (illustrated) row.addView(new ShelfArt(this, theme, motif), dp(48), dp(48));
        LinearLayout labels = column();
        labels.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        TextView heading = text(name, 18, theme.ink);
        heading.setTypeface(Typeface.create(theme.titleFont, Typeface.NORMAL));
        labels.addView(heading, MATCH, WRAP);
        labels.addView(text(description, 14, theme.ink), MATCH, WRAP);
        LinearLayout.LayoutParams labelSize = new LinearLayout.LayoutParams(0, WRAP, 1);
        labelSize.setMarginStart(illustrated ? dp(12) : 0);
        labelSize.setMarginEnd(dp(10));
        row.addView(labels, labelSize);
        TextView arrow = text("›", 22, theme.action);
        arrow.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        row.addView(arrow, WRAP, WRAP);
        return row;
    }

    private String viewerName() {
        return openedPlace == null ? region.displayName() : reopenedOrConfirmed().name;
    }

    private View drawViewer(LinearLayout root, LinearLayout mast) {
        mast.setBackgroundColor(theme.field);
        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(16), dp(4), dp(16), dp(4));
        String destination = viewerParentTitle();
        Button back = backButton(destination, theme.field);
        viewerBack = back;
        back.setContentDescription(ReaderText.format("Back to %1$s", destination));
        back.setOnClickListener(v -> {
            if (ready && dismissMapSearchResults()) return;
            if (ready && panel == Panel.PLACES) dismissPanel();
            else leaveViewer();
        });
        TextView title = title(viewerName(), 20);
        viewerTitle = title;
        title.setTypeface(Typeface.create(theme.titleFont, Typeface.BOLD));
        boolean stack = getResources().getConfiguration().fontScale >= 1.5f;
        if (stack) {
            header.setOrientation(LinearLayout.VERTICAL);
            header.setGravity(Gravity.START);
            header.addView(back, WRAP, WRAP);
            header.addView(title, MATCH, WRAP);
        } else {
            header.addView(back, new LinearLayout.LayoutParams(0, WRAP, 1));
            LinearLayout.LayoutParams titleSize = new LinearLayout.LayoutParams(0, WRAP, 1.2f);
            titleSize.setMarginStart(dp(12));
            header.addView(title, titleSize);
        }
        mast.addView(header, MATCH, WRAP);
        rule(mast, theme.edge);

        LinearLayout body = root;
        compactViewer = null;
        if (stack) {
            compactViewer = new ScrollView(this);
            compactViewer.setFillViewport(true);
            body = column();
            compactViewer.addView(body, MATCH, WRAP);
            root.addView(compactViewer, new LinearLayout.LayoutParams(MATCH, 0, 1));
        }
        stage = new FrameLayout(this);
        body.addView(stage, new LinearLayout.LayoutParams(MATCH, viewerStageMinimumHeight(), 1));
        status = text(tr("Opening map…"), 16, theme.ink);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        status.setBackgroundColor(theme.paper);
        status.setPadding(dp(16), dp(16), dp(16), dp(16));
        stage.addView(status, new FrameLayout.LayoutParams(MATCH, WRAP, Gravity.TOP));

        drawMapRail();
        drawMapOptions();
        drawMapSearch();

        drawPlaceDock(body);
        mapAccuracy = text("", 12, theme.muted);
        mapAccuracy.setPaddingRelative(dp(12), dp(3), dp(12), dp(3));
        mapAccuracy.setVisibility(View.GONE);
        body.addView(mapAccuracy, MATCH, WRAP);
        credit = mapCredit();
        credit.setVisibility(View.GONE);
        body.addView(credit, MATCH, WRAP);
        drawRecovery(stack);
        return title;
    }

    private void drawMapRail() {
        mapRail = column();
        mapRail.setGravity(Gravity.END);
        mapRail.setVisibility(View.GONE);
        coordinatesReadout = button("", narrowLargeText() ? 11 : 13);
        coordinatesReadout.setTypeface(Typeface.DEFAULT);
        coordinatesReadout.setLetterSpacing(0);
        coordinatesReadout.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        coordinatesReadout.setPaddingRelative(dp(8), dp(4), dp(8), dp(4));
        // The text halo is the fallback when the map renderer cannot blur its backdrop.
        coordinatesReadout.setShadowLayer(dp(1), 0, 0, theme.field);
        int fill = (theme.field & 0x00ffffff) | 0x40000000;
        StateListDrawable outline = new StateListDrawable();
        outline.addState(new int[]{android.R.attr.state_focused}, rounded(fill, theme.focus, 6, 2));
        outline.addState(new int[]{}, rounded(fill, Color.TRANSPARENT, 6, 0));
        coordinatesReadout.setBackground(new RippleDrawable(ColorStateList.valueOf(0x22000000), outline, null));
        coordinatesReadout.setOnClickListener(v -> copyCoordinates());
        coordinatesReadout.setVisibility(View.GONE);
        mapRail.addView(coordinatesReadout, WRAP, WRAP);
        View.OnLayoutChangeListener backdropLayout = (view, l, t, r, b, oldL, oldT, oldR, oldB) -> {
            mapRail.removeCallbacks(syncReadoutBackdrop);
            mapRail.post(syncReadoutBackdrop);
        };
        mapRail.addOnLayoutChangeListener(backdropLayout);
        coordinatesReadout.addOnLayoutChangeListener(backdropLayout);

        LinearLayout zoom = column();
        Button closer = zoomButton("+", tr("Zoom in"), true), farther = zoomButton("−", tr("Zoom out"), false);
        zoom.addView(closer, dp(48), WRAP);
        LinearLayout.LayoutParams lower = new LinearLayout.LayoutParams(dp(48), WRAP);
        lower.topMargin = dp(3);
        zoom.addView(farther, lower);
        LinearLayout.LayoutParams zoomRow = new LinearLayout.LayoutParams(dp(48), WRAP);
        zoomRow.topMargin = dp(5);
        mapRail.addView(zoom, zoomRow);
        FrameLayout.LayoutParams position = new FrameLayout.LayoutParams(WRAP, WRAP, Gravity.BOTTOM | Gravity.END);
        position.setMarginEnd(dp(12));
        position.bottomMargin = dp(12);
        stage.addView(mapRail, position);
    }

    private boolean directSavedPlace() {
        return getIntent().hasExtra(FROM_SAVED) && listViewerParents.isEmpty();
    }

    private String viewerParentTitle() {
        if (searchViewerParent != null) return searchViewerParent.getString("viewer-title", tr("Map"));
        if (directSavedPlace()) return tr("Saved");
        return openedPlace == null ? tr("Explore maps") : tr("Saved places");
    }

    private void drawMapOptions() {
        boolean compact = narrowLargeText();
        placesButton = floatingMapButton(tr("Map options"), false, this::toggleMapOptions);
        placesButton.setContentDescription(tr("Map options"));
        placesButton.setVisibility(View.GONE);
        FrameLayout.LayoutParams opener = new FrameLayout.LayoutParams(WRAP, WRAP, Gravity.BOTTOM | Gravity.START);
        opener.setMarginStart(dp(12));
        opener.setMarginEnd(dp(75));
        opener.bottomMargin = dp(12);
        stage.addView(placesButton, opener);

        FrameLayout.LayoutParams popup = new FrameLayout.LayoutParams(WRAP, WRAP, Gravity.BOTTOM | Gravity.START);
        popup.setMarginStart(dp(9));
        popup.setMarginEnd(dp(72));
        popup.topMargin = mapSearchInset() + dp(56);
        popup.bottomMargin = dp(compact ? 61 : 63);
        mapOptionsPopup = new ScrollView(this) {
            @Override public boolean dispatchTouchEvent(MotionEvent event) {
                if (compactViewer != null && event.getActionMasked() == MotionEvent.ACTION_DOWN
                        && (canScrollVertically(-1) || canScrollVertically(1))) {
                    // The surrounding viewer can scroll as well. A drag inside the popup belongs to this menu.
                    getParent().requestDisallowInterceptTouchEvent(true);
                }
                return super.dispatchTouchEvent(event);
            }

            @Override protected void onMeasure(int width, int height) {
                // The enlarged-text map may live inside the viewer scroll view. Keep this
                // nested menu within the actual map even when that parent measures freely.
                int available = stage.getHeight() - popup.topMargin - popup.bottomMargin;
                if (available > 0) {
                    int limit = MeasureSpec.getMode(height) == MeasureSpec.UNSPECIFIED
                        ? available : Math.min(available, MeasureSpec.getSize(height));
                    height = MeasureSpec.makeMeasureSpec(limit, MeasureSpec.AT_MOST);
                }
                super.onMeasure(width, height);
            }
        };
        mapOptionsPopup.setVisibility(View.GONE);
        mapOptionsPopup.setClipToPadding(false);
        int verticalInset = dp(compact ? 1 : 3);
        mapOptionsPopup.setPadding(dp(3), verticalInset, dp(3), verticalInset);
        stage.addView(mapOptionsPopup, popup);
        mapOptionsContent = column();
        mapOptionsContent.setClipChildren(false);
        mapOptionsPopup.addView(mapOptionsContent, WRAP, WRAP);
        placesButton.addOnLayoutChangeListener((button, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            int margin = bottom - top + dp(compact ? 13 : 15);
            if (popup.bottomMargin == margin) return;
            popup.bottomMargin = margin;
            mapOptionsPopup.setLayoutParams(popup);
        });
        if (compact) mapRail.addOnLayoutChangeListener((view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            int margin = right - left + dp(20);
            if (popup.getMarginEnd() != margin) {
                popup.setMarginEnd(margin);
                mapOptionsPopup.setLayoutParams(popup);
            }
        });
        stage.addOnLayoutChangeListener((view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            if (bottom - top != oldBottom - oldTop && mapOptionsPopup.isShown()) mapOptionsPopup.requestLayout();
        });
    }

    private Button floatingMapButton(String label, boolean primary, Runnable action) {
        Button button = placeButton(label, primary, action);
        if (narrowLargeText()) {
            button.setTextSize(15);
            button.setPaddingRelative(dp(12), dp(2), dp(12), dp(2));
        }
        button.setMinimumWidth(dp(48));
        button.setBackground(control(primary ? theme.action : theme.field, primary ? theme.action : theme.edge, 24));
        button.setElevation(dp(2));
        return button;
    }

    private void toggleMapOptions() {
        if (panel == Panel.PLACES) {
            openPanel(optionsParent, OPTIONS_OPENER);
        } else {
            optionsParent = panel;
            openPanel(Panel.PLACES, OPTIONS_OPENER);
        }
    }

    private void drawMapSearch() {
        boolean narrow = narrowLargeText();
        int inset = mapSearchInset();
        mapSearchBar = new LinearLayout(this);
        mapSearchBar.setGravity(Gravity.CENTER_VERTICAL);
        mapSearchBar.setElevation(dp(4));
        StateListDrawable outline = new StateListDrawable();
        outline.addState(new int[]{android.R.attr.state_activated}, rounded(theme.field, theme.focus, 26, 2));
        outline.addState(new int[]{}, rounded(theme.field, theme.edge, 26, 1));
        mapSearchBar.setBackground(outline);
        FrameLayout.LayoutParams bar = new FrameLayout.LayoutParams(MATCH, dp(50), Gravity.TOP);
        bar.setMargins(inset, inset, inset, 0);
        stage.addView(mapSearchBar, bar);

        ImageButton collapse = mapSearchButton(R.drawable.article_back, tr("Collapse map search"), Color.TRANSPARENT,
            this::collapseMapSearch);
        mapSearchBar.addView(collapse, dp(48), MATCH);
        searchField = new EditText(this);
        searchField.setSingleLine(true);
        searchField.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        searchField.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        searchField.setFilters(new InputFilter[]{new InputFilter.LengthFilter(120)});
        searchField.setTextColor(theme.ink);
        searchField.setHintTextColor(theme.muted);
        searchField.setHint(narrow ? tr("Place or lat, lon") : tr("Place or coordinates"));
        searchField.setContentDescription(tr("Place or coordinates"));
        searchField.setPaddingRelative(dp(3), 0, dp(3), 0);
        searchField.setBackground(null);
        searchField.setOnFocusChangeListener((view, focused) -> mapSearchBar.setActivated(focused));
        mapSearchBar.addView(searchField, new LinearLayout.LayoutParams(0, MATCH, 1));
        searchSubmit = mapSearchButton(R.drawable.map_search, tr("Search this map"), Color.TRANSPARENT, this::submitMapSearch);
        mapSearchBar.addView(searchSubmit, dp(48), MATCH);

        searchExpand = mapSearchButton(R.drawable.map_search, tr("Expand map search"), theme.field, () -> focusMapSearch(true));
        searchExpand.setElevation(dp(4));
        FrameLayout.LayoutParams icon = new FrameLayout.LayoutParams(dp(48), dp(48), Gravity.TOP | Gravity.START);
        icon.setMarginStart(inset);
        icon.topMargin = inset;
        stage.addView(searchExpand, icon);

        int resultTop = inset + dp(55);
        searchOverlay = new ScrollView(this) {
            @Override protected void onMeasure(int width, int height) {
                int heightLimit = dp(350);
                if (MeasureSpec.getMode(height) != MeasureSpec.UNSPECIFIED)
                    heightLimit = Math.min(heightLimit, MeasureSpec.getSize(height));
                int mapHeight = stage.getHeight();
                if (mapHeight > 0) {
                    int bottomInset = 0;
                    if (placesButton.getVisibility() == View.VISIBLE) {
                        // Keep the floating opener reachable when results fill a short map.
                        FrameLayout.LayoutParams opener = (FrameLayout.LayoutParams) placesButton.getLayoutParams();
                        bottomInset = opener.bottomMargin + placesButton.getMeasuredHeight() + dp(4);
                    }
                    heightLimit = Math.min(heightLimit, Math.max(0, mapHeight - resultTop - bottomInset));
                }
                super.onMeasure(width, MeasureSpec.makeMeasureSpec(heightLimit, MeasureSpec.AT_MOST));
            }
        };
        searchOverlay.setVisibility(View.GONE);
        searchOverlay.setElevation(dp(4));
        searchOverlay.setBackground(rounded(theme.field, theme.edge, 9, 1));
        FrameLayout.LayoutParams results = new FrameLayout.LayoutParams(MATCH, WRAP, Gravity.TOP);
        results.setMargins(inset, resultTop, inset, 0);
        stage.addView(searchOverlay, results);
        stage.addOnLayoutChangeListener((v, l, t, r, b, oldL, oldT, oldR, oldB) -> {
            if (b - t != oldB - oldT && searchOverlay.isShown()) searchOverlay.requestLayout();
        });
        LinearLayout resultBody = column();
        resultBody.setPadding(dp(9), dp(6), dp(9), dp(6));
        searchOverlay.addView(resultBody, MATCH, WRAP);
        searchNotice = text("", 14, theme.muted);
        searchNotice.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        resultBody.addView(searchNotice, MATCH, WRAP);
        searchResults = column();
        resultBody.addView(searchResults, MATCH, WRAP);

        searchField.setText(searchQuery);
        styleSearchField();
        searchField.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence value, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence value, int start, int before, int count) {
                searchQuery = value.toString();
                styleSearchField();
                clearMapSearchResults();
            }
            @Override public void afterTextChanged(Editable value) {}
        });
        searchField.setOnEditorActionListener((view, action, event) -> {
            if (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER) {
                if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) submitMapSearch();
                return true;
            }
            if (action != EditorInfo.IME_ACTION_SEARCH) return false;
            submitMapSearch();
            return true;
        });
        showMapSearchControls();
    }

    private int mapSearchInset() {
        return dp(narrowLargeText() ? 9 : 12);
    }

    private ImageButton mapSearchButton(int icon, String label, int fill, Runnable action) {
        ImageButton button = new ImageButton(this);
        button.setImageResource(icon);
        button.setImageTintList(ColorStateList.valueOf(theme.ink));
        button.setScaleType(ImageButton.ScaleType.CENTER);
        button.setContentDescription(label);
        button.setBackground(control(fill, fill == Color.TRANSPARENT ? fill : theme.edge, 25));
        button.setPadding(0, 0, 0, 0);
        button.setOnClickListener(v -> action.run());
        return button;
    }

    private void styleSearchField() {
        searchField.setTextSize(narrowLargeText() && searchQuery.contains(",") ? 14 : 16);
    }

    private void showMapSearchControls() {
        mapSearchBar.setVisibility(ready && searchExpanded ? View.VISIBLE : View.GONE);
        searchExpand.setVisibility(ready && !searchExpanded ? View.VISIBLE : View.GONE);
        if (!ready || !searchExpanded) searchOverlay.setVisibility(View.GONE);
    }

    private void focusMapSearch(boolean keyboard) {
        searchExpanded = true;
        showMapSearchControls();
        searchField.setSelection(searchField.length());
        focusPlaceControl(searchField, true);
        if (keyboard) searchField.post(() -> {
            if (ready && searchExpanded && searchField.hasFocus())
                getSystemService(InputMethodManager.class).showSoftInput(searchField, InputMethodManager.SHOW_IMPLICIT);
        });
    }

    private void collapseMapSearch() {
        hideKeyboard();
        searchExpanded = false;
        clearMapSearchResults();
        showMapSearchControls();
        focusPlaceControl(searchExpand, true);
    }

    private void submitMapSearch() {
        if (!ready || !searchExpanded) return;
        hideKeyboard();
        if (panel == Panel.PLACES) openPanel(optionsParent, null);
        requestMapSearch();
        focusPlaceControl(searchSubmit, true);
    }

    private void requestMapSearch() {
        try {
            searchSavedPlaces = addressBook.read();
        } catch (JSONException unreadable) {
            searchSavedPlaces = null;
        }
        searchRequested = true;
        searchAreaChanged = false;
        searchLabels = null;
        searchResultCamera = null;
        searchOverlay.scrollTo(0, 0);
        drawSearchResults();
        web.send("visible-places:" + (++searchRequest));
    }

    private void clearMapSearchResults() {
        searchRequested = searchAreaChanged = false;
        searchLabels = null;
        searchResultCamera = null;
        searchOverlay.setVisibility(View.GONE);
    }

    private boolean dismissMapSearchResults() {
        if (!searchRequested && !searchAreaChanged) return false;
        hideKeyboard();
        clearMapSearchResults();
        focusPlaceControl(searchSubmit, true);
        return true;
    }

    private boolean mapSearchKeyboardVisible() {
        WindowInsets insets = getWindow().getDecorView().getRootWindowInsets();
        if (insets == null) return false;
        if (Build.VERSION.SDK_INT >= 30) return insets.isVisible(WindowInsets.Type.ime());
        return insets.getSystemWindowInsetBottom() > insets.getStableInsetBottom() + dp(48);
    }

    private void drawSearchResults() {
        if (!ready || !searchExpanded || (!searchRequested && !searchAreaChanged) || region == null) return;
        MapSearch.Matches matches = searchAreaChanged
            ? new MapSearch.Matches(Collections.emptyList(), tr("Map moved. Search again to find places in this view."), false)
            : MapSearch.match(searchQuery, region, searchLabels, searchSavedPlaces, regions, partialMap);
        searchNotice.setTextColor(matches.warning ? theme.error : theme.muted);
        searchNotice.setText(matches.notice);
        searchNotice.setVisibility(matches.notice.isEmpty() ? View.GONE : View.VISIBLE);
        searchOverlay.setVisibility(View.VISIBLE);
        searchResults.removeAllViews();
        if (!matches.results.isEmpty()) rule(searchResults, theme.edge);
        for (MapSearch.Result result : matches.results) {
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPaddingRelative(dp(6), dp(8), dp(4), dp(8));
            row.setMinimumHeight(dp(48));
            row.setBackground(control(theme.paper, theme.paper, 4));
            row.setFocusable(true);
            row.setContentDescription(ReaderText.format("%1$s, %2$s", result.name, result.description));
            row.setAccessibilityDelegate(new View.AccessibilityDelegate() {
                @Override public void onInitializeAccessibilityNodeInfo(View view, AccessibilityNodeInfo info) {
                    super.onInitializeAccessibilityNodeInfo(view, info);
                    info.setClassName(Button.class.getName());
                }
            });
            row.setOnClickListener(v -> openMapSearchResult(result));
            LinearLayout copy = column();
            TextView title = text(result.name, 16, theme.ink);
            title.setTypeface(Typeface.DEFAULT_BOLD);
            copy.addView(title, MATCH, WRAP);
            copy.addView(text(result.description, 14, theme.muted), MATCH, WRAP);
            row.addView(copy, new LinearLayout.LayoutParams(0, WRAP, 1));
            row.addView(text("›", 21, theme.action), WRAP, WRAP);
            searchResults.addView(row, MATCH, WRAP);
            rule(searchResults, theme.edge);
        }
    }

    private void openMapSearchResult(MapSearch.Result result) {
        if (!ready || !searchRequested) return;
        hideKeyboard();
        clearMapSearchResults();
        if (panel == Panel.DROP) panel = restorePreviousPin();
        else if (panel == Panel.LOCATION) {
            location.stop();
            permissionPending = locateWhenReady = false;
            panel = locationOrigin;
        } else if (panel == Panel.NAME) {
            pendingName = null;
            panel = nameOrigin;
        }
        if (panel == Panel.PLACES) panel = optionsParent;
        if (result.saved != null) {
            Bundle parent = viewerState();
            parent.putString("viewer-title", viewerName());
            clearViewer();
            searchViewerParent = parent;
            showSavedPlace(result.saved);
            return;
        }
        rememberPinParent(panel);
        double zoom = Math.max(15, camera == null ? 0 : camera.zoom);
        pin = camera = result.position.atZoom(Math.min(zoom, region.maxZoom + 1));
        pinAccuracy = Double.NaN;
        searchPinName = result.pinTitle;
        draft = "";
        showViewerPin();
        web.send("camera", camera);
        openPanel(Panel.PIN, SEARCH_OPENER);
    }

    private void drawPlaceDock(LinearLayout body) {
        dock = column();
        dock.setPadding(dp(16), 0, dp(16), dp(16));
        dockHost = dock;
        if (compactViewer == null) {
            ScrollView dockScroll = new ScrollView(this) {
                @Override protected void onMeasure(int width, int height) {
                    if (MeasureSpec.getMode(height) != MeasureSpec.UNSPECIFIED) {
                        int available = MeasureSpec.getSize(height);
                        int limit = Math.max(1, available * 2 / 3);
                        height = MeasureSpec.makeMeasureSpec(limit, MeasureSpec.AT_MOST);
                    }
                    super.onMeasure(width, height);
                }
            };
            dockScroll.addView(dock, MATCH, WRAP);
            dockHost = dockScroll;
        }
        dockHost.setVisibility(View.GONE);
        dockHost.setBackgroundColor(theme.paper);
        body.addView(dockHost, MATCH, WRAP);
    }

    private boolean touchExploration() {
        return getSystemService(AccessibilityManager.class).isTouchExplorationEnabled();
    }

    private void focusPlaceControl(View view, boolean restoreInTouchMode) {
        if (view == null) return;
        view.post(() -> {
            if (!view.isAttachedToWindow() || !view.isShown()) return;
            if (touchExploration())
                view.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null);
            if (restoreInTouchMode && (view instanceof Button || view instanceof ImageButton)) view.requestFocusFromTouch();
            else {
                if (restoreInTouchMode) view.setFocusableInTouchMode(true);
                if (restoreInTouchMode || !view.isInTouchMode() || view instanceof EditText) view.requestFocus();
            }
        });
    }

    private Button placeButton(String title, boolean primary, Runnable action) {
        Button control = button(title, 16);
        control.setTextColor(primary ? theme.onAction : theme.ink);
        control.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        control.setPaddingRelative(dp(14), dp(6), dp(14), dp(6));
        control.setBackground(primary ? primaryBackground() : control(theme.field, theme.edge, 8));
        control.setOnClickListener(v -> action.run());
        return control;
    }

    private RippleDrawable primaryBackground() {
        StateListDrawable shape = new StateListDrawable();
        shape.addState(new int[]{android.R.attr.state_focused}, rounded(theme.action, theme.onAction, 8, 3));
        shape.addState(new int[]{}, rounded(theme.action, theme.action, 8, 1));
        return new RippleDrawable(ColorStateList.valueOf(0x22000000), shape, null);
    }

    private void panelHeader(String label, boolean cancel) {
        rule(dock, theme.edge);
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        if (panel == Panel.NAME && narrowLargeText()) {
            row.setOrientation(LinearLayout.VERTICAL);
            row.setGravity(Gravity.START);
            row.addView(title(label, 21), MATCH, WRAP);
        } else {
            row.addView(title(label, 21), new LinearLayout.LayoutParams(0, WRAP, 1));
        }
        Button close = placeButton(cancel ? tr("Cancel") : tr("Close"), false, this::dismissPanel);
        close.setBackground(control(theme.paper, theme.paper, 6));
        row.addView(close, WRAP, WRAP);
        add(dock, row, 4);
    }

    private void openPanel(Panel next, String focus) {
        panel = next;
        renderPanel(focus);
    }

    private void renderPanel(String focus) {
        if (!ready) return;
        dock.removeAllViews();
        panelMessage = null;
        saveButton = null;
        boolean expanded = panel == Panel.PLACES;
        if (expanded) {
            hideKeyboard();
            clearMapSearchResults();
        }
        boolean floating = panel == Panel.NONE || panel == Panel.PIN || panel == Panel.FIX || expanded;
        boolean gpsPin = panel == Panel.FIX || (expanded && optionsParent == Panel.FIX);
        boolean showAccuracy = floating && (gpsPin || pinNamesSavedPlace()) && MapLocation.validAccuracy(pinAccuracy);
        setDockVisible(!floating);
        placesButton.setVisibility(floating ? View.VISIBLE : View.GONE);
        setMapOptionsButton(expanded);
        mapOptionsContent.removeAllViews();
        mapOptionsPopup.setVisibility(expanded ? View.VISIBLE : View.GONE);
        if (showAccuracy) mapAccuracy.setText(MapLocation.accuracyLabel(pinAccuracy));
        mapAccuracy.setVisibility(showAccuracy ? View.VISIBLE : View.GONE);
        showMapSearchControls();
        updateCoordinateReadout();
        String parentTitle = viewerParentTitle();
        viewerBack.setText(parentTitle);
        viewerBack.setContentDescription(ReaderText.format("Back to %1$s", parentTitle));
        View target = null;
        switch (panel) {
            case NONE:
            case PIN:
            case FIX:
                target = placesButton;
                break;
            case PLACES:
                target = renderMapOptions(focus);
                break;
            case DROP:
                panelHeader(tr("Drop a pin"), true);
                panelMessage = text(tr("Tap a spot, or move the map and use its center."), 16, theme.ink);
                panelMessage.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
                add(dock, panelMessage, 4);
                addPanelAction(placeButton(tr("Use map center"), true, () -> web.send("use-center")), 8);
                break;
            case LOCATION:
                target = drawLocationPanel(focus);
                break;
            case NAME:
                target = drawNamePanel();
                break;
            case SAVED:
                SavedMapPlaces.Place selected = reopenedOrConfirmed();
                panelHeader(selected.name, false);
                TextView saved = text(tr("Place saved"), 14, theme.action);
                saved.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
                add(dock, saved, 4);
                add(dock, text(selected.position.coordinates(), 14, theme.muted), 4);
                addAccuracy(dock);
                Button savedPlaces = placeButton(tr("Saved places"), false, this::showSavedPlaces);
                add(dock, savedPlaces, 8);
                target = savedPlaces;
                if (MapLocation.validAccuracy(pinAccuracy)) {
                    Button fromSaved = placeButton(tr("My location"), false, this::openLocation);
                    addPanelAction(fromSaved, 6);
                    if ("location".equals(focus)) target = fromSaved;
                }
                break;
        }
        if (SEARCH_OPENER.equals(focus)) target = searchExpanded ? searchSubmit : searchExpand;
        if (focus != null) focusPlaceControl(target, expanded || OPTIONS_OPENER.equals(focus)
            || "saved-places".equals(focus) || SEARCH_OPENER.equals(focus) || "location".equals(focus)
            || "location-request".equals(focus) || LOCATION_EXPLORE.equals(focus));
    }

    private void setMapOptionsButton(boolean expanded) {
        placesButton.setText(expanded ? tr("Map options ⌄") : tr("Map options ⌃"));
        if (Build.VERSION.SDK_INT >= 30) placesButton.setStateDescription(expanded ? tr("Expanded") : tr("Collapsed"));
    }

    private boolean pinNamesSavedPlace() {
        SavedMapPlaces.Place saved = reopenedOrConfirmed();
        return pin != null && saved != null && pin.longitude == saved.position.longitude
            && pin.latitude == saved.position.latitude;
    }

    private void setDockVisible(boolean visible) {
        dockHost.setVisibility(visible ? View.VISIBLE : View.GONE);
        if (compactViewer == null) return;
        int height = visible ? dp(240) : 0;
        stage.setLayoutParams(new LinearLayout.LayoutParams(MATCH, Math.max(height, viewerStageMinimumHeight()), 1));
    }

    private int viewerStageMinimumHeight() {
        // A saved name may wrap in both headings. Let the outer viewer scroll while the map keeps room for its popup.
        return narrowLargeText() && openedPlace != null ? dp(288) : 0;
    }

    private boolean narrowLargeText() {
        return compactViewer != null && getResources().getConfiguration().screenWidthDp <= 350;
    }

    private View renderMapOptions(String focus) {
        int buttonWidth = narrowLargeText() ? WRAP : MATCH;
        LinearLayout actions = column();
        actions.setClipChildren(false);
        mapOptionsContent.addView(actions, WRAP, WRAP);
        Button save = null;
        if (pin != null && (optionsParent == Panel.PIN || optionsParent == Panel.FIX)) {
            save = addMapOption(actions, tr("Save"), true, buttonWidth, this::beginName);
        }
        Button drop = addMapOption(actions, tr("Drop a pin"), false, WRAP, this::beginDrop);
        SavedMapPlaces.Place saved = reopenedOrConfirmed();
        if (saved != null) addMapOption(actions, tr("Center pin"), false, WRAP, () -> {
            pin = saved.position;
            pinAccuracy = saved.accuracy;
            searchPinName = null;
            pinParents.clear();
            showViewerPin();
            web.send("center-pin", pin);
            openPanel(Panel.NONE, OPTIONS_OPENER);
        });
        Button locate = addMapOption(actions, tr("My location"), false, buttonWidth, this::openLocation);
        Button savedList = addMapOption(actions, tr("Saved places"), false, WRAP, this::showSavedPlaces);
        mapOptionsPopup.scrollTo(0, 0);
        if (focus == null) return null;
        switch (focus) {
            case "save": return save;
            case "location": return locate;
            case "drop": return drop;
            case "saved-places": return savedList;
            default: return placesButton;
        }
    }

    private Button addMapOption(LinearLayout list, String title, boolean primary, int width, Runnable action) {
        Button option = floatingMapButton(title, primary, action);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(width, WRAP);
        params.topMargin = list.getChildCount() == 0 ? 0 : dp(narrowLargeText() ? 2 : 8);
        list.addView(option, params);
        return option;
    }

    private MapPosition readoutPosition() {
        return panel == Panel.DROP || pin == null ? camera : pin;
    }

    private void updateCoordinateReadout() {
        MapPosition position = readoutPosition();
        coordinatesReadout.setVisibility(position == null ? View.GONE : View.VISIBLE);
        if (position == null) return;
        String latitude = String.format(Locale.US, "%.5f", position.latitude);
        String longitude = String.format(Locale.US, "%.5f", position.longitude);
        coordinatesReadout.setText(ReaderText.format("Lat  %1$s\nLon  %2$s", latitude, longitude));
        boolean selectedPin = panel != Panel.DROP && pin != null;
        String source = selectedPin ? tr("pin") : tr("map center");
        String name = selectedPin ? (pinNamesSavedPlace() ? reopenedOrConfirmed().name : searchPinName) : null;
        coordinatesReadout.setContentDescription(name == null
            ? ReaderText.format("Copy %1$s coordinates, latitude %2$s, longitude %3$s", source, latitude, longitude)
            : ReaderText.format("Copy %1$s coordinates, %2$s, latitude %3$s, longitude %4$s", source, name, latitude, longitude));
    }

    private void updateReadoutBackdrop() {
        if (!ready || web == null) return;
        String bounds = "";
        if (coordinatesReadout.isShown() && coordinatesReadout.getWidth() > 0) {
            float density = getResources().getDisplayMetrics().density;
            float left = (mapRail.getLeft() + coordinatesReadout.getLeft()) / density;
            float top = (mapRail.getTop() + coordinatesReadout.getTop()) / density;
            bounds = left + "," + top + "," + coordinatesReadout.getWidth() / density
                + "," + coordinatesReadout.getHeight() / density;
        }
        if (!bounds.equals(readoutBackdrop)) {
            readoutBackdrop = bounds;
            web.send("readout-backdrop:" + bounds);
        }
    }

    private void copyCoordinates() {
        MapPosition position = readoutPosition();
        if (!ready || position == null) return;
        ClipboardManager clipboard = getSystemService(ClipboardManager.class);
        clipboard.setPrimaryClip(ClipData.newPlainText(tr("Map coordinates"), position.coordinatesForSearch()));
        if (Build.VERSION.SDK_INT < 33) Toast.makeText(this, tr("Coordinates copied"), Toast.LENGTH_SHORT).show();
    }

    private void showViewerPin() {
        if (pin == null) web.send("clear-pin");
        else web.send(MapLocation.validAccuracy(pinAccuracy) ? "location-pin" : "pin", pin);
    }

    private void openLocation() {
        locationOrigin = panel;
        locationMessage = tr(LOCATION_PROMPT);
        locationOutside = false;
        openPanel(Panel.LOCATION, "location-request");
    }

    private LinearLayout locationCard() {
        LinearLayout card = column();
        card.setBackground(rounded(theme.field, theme.edge, 8, 1));
        card.setPadding(dp(10), dp(10), dp(10), dp(10));
        dock.addView(card, MATCH, WRAP);
        return card;
    }

    private LinearLayout locationActions() {
        LinearLayout actions = new LinearLayout(this);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        if (getResources().getConfiguration().fontScale >= 1.5f) actions.setOrientation(LinearLayout.VERTICAL);
        return actions;
    }

    private void addLocationAction(LinearLayout actions, Button action, boolean first) {
        boolean stacked = actions.getOrientation() == LinearLayout.VERTICAL;
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(stacked ? MATCH : WRAP, WRAP);
        if (!first) {
            if (stacked) size.topMargin = dp(8);
            else size.setMarginStart(dp(8));
        }
        actions.addView(action, size);
    }

    private View drawLocationPanel(String focus) {
        LinearLayout card = locationCard();
        TextView heading = text(tr("My location"), 16, theme.ink);
        heading.setTypeface(Typeface.DEFAULT_BOLD);
        if (Build.VERSION.SDK_INT >= 28) heading.setAccessibilityHeading(true);
        card.addView(heading, MATCH, WRAP);
        boolean waiting = location.running() || locateWhenReady || permissionPending;
        TextView notice = text(waiting ? tr("Finding your location…") : locationMessage, 16, theme.ink);
        notice.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        add(card, notice, 4);
        LinearLayout actions = locationActions();
        Button cancel = placeButton(tr("Cancel"), false, this::dismissPanel);
        Button find = null;
        if (!waiting) {
            find = placeButton(tr(LOCATION_PROMPT).equals(locationMessage) ? tr("Show my location") : tr("Try again"),
                true, this::requestLocation);
            addLocationAction(actions, find, true);
        }
        addLocationAction(actions, cancel, waiting);
        add(card, actions, 8);
        if (locationOutside) {
            Button explore = placeButton(tr("Explore maps"), false, () -> showViewerList(ListPage.REGIONS, LOCATION_EXPLORE));
            add(card, explore, 8);
            if (LOCATION_EXPLORE.equals(focus)) return explore;
        }
        return waiting ? cancel : find;
    }

    private void addAccuracy(LinearLayout parent) {
        if (MapLocation.validAccuracy(pinAccuracy))
            add(parent, text(MapLocation.accuracyLabel(pinAccuracy), 16, theme.ink), 4);
    }

    private boolean hasLocationPermission() {
        return checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
            || preciseLocation();
    }

    private boolean preciseLocation() {
        return checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    private void requestLocation() {
        if (panel != Panel.LOCATION || location.running() || permissionPending) return;
        locationOutside = false;
        if (!hasLocationPermission()) {
            permissionPending = true;
            renderPanel("location-request");
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION},
                REQUEST_LOCATION);
            return;
        }
        locateWhenReady = true;
        beginLocationWhenReady();
    }

    private void beginLocationWhenReady() {
        if (!locateWhenReady || !resumed || !ready || panel != Panel.LOCATION) return;
        locateWhenReady = false;
        location.start(preciseLocation(), this::locationFound, this::locationFailed);
        if (location.running()) renderPanel("location-request");
    }

    private void locationFailed(String message) {
        locationMessage = message;
        renderPanel("location-request");
    }

    private void locationFound(Location fix) {
        if (!resumed || !ready || panel != Panel.LOCATION) return;
        if (!fix.hasAccuracy() || !MapLocation.validAccuracy(fix.getAccuracy())) {
            locationFailed(tr(MapLocationLookup.UNAVAILABLE));
            return;
        }
        if (!MapLocation.inside(region, fix.getLongitude(), fix.getLatitude())) {
            locationOutside = true;
            locationFailed(tr("Your location is outside the area shown by this map."));
            return;
        }
        Bundle parent = new Bundle();
        if (camera != null) parent.putString("camera", camera.state());
        if (pin != null) parent.putString("pin", pin.state());
        parent.putDouble("accuracy", pinAccuracy);
        parent.putString("pin-name", searchPinName);
        parent.putString("draft", draft);
        parent.putString("search-query", searchQuery);
        parent.putBoolean("search-expanded", searchExpanded);
        parent.putString("panel", locationOrigin.name());
        fixParents.addLast(parent);
        double side = Math.min(stage.getWidth(), stage.getHeight()) / getResources().getDisplayMetrics().density;
        pin = camera = MapLocation.fitted(region, fix.getLongitude(), fix.getLatitude(), fix.getAccuracy(), side);
        pinAccuracy = fix.getAccuracy();
        searchPinName = tr("My location");
        draft = tr("My location");
        showViewerPin();
        web.send("camera", camera);
        clearMapSearchResults();
        searchField.setText(pin.coordinatesForSearch());
        openPanel(Panel.FIX, null);
        focusMapSearch(false);
    }

    private void restoreBeforeFix() {
        Bundle parent = fixParents.pollLast();
        if (parent == null) {
            openPanel(Panel.PLACES, "location");
            return;
        }
        pin = MapPosition.read(parent.getString("pin"));
        pinAccuracy = parent.getDouble("accuracy", Double.NaN);
        searchPinName = parent.getString("pin-name");
        showViewerPin();
        camera = MapPosition.read(parent.getString("camera"));
        if (camera != null) web.send("camera", camera);
        draft = parent.getString("draft", "");
        searchExpanded = parent.getBoolean("search-expanded", true);
        searchField.setText(parent.getString("search-query", ""));
        openPanel(restoredPanel(parent.getString("panel")), "location");
    }

    private SavedMapPlaces.Place reopenedOrConfirmed() {
        return confirmedPlace == null ? openedPlace : confirmedPlace;
    }

    private View drawNamePanel() {
        panelHeader(tr("Save place"), true);
        TextView label = text(tr("Place name"), 16, theme.ink);
        label.setTypeface(Typeface.DEFAULT_BOLD);
        EditText name = new EditText(this);
        name.setId(View.generateViewId());
        label.setLabelFor(name.getId());
        name.setSingleLine(true);
        name.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        name.setImeOptions(EditorInfo.IME_ACTION_DONE);
        name.setFilters(new InputFilter[]{new InputFilter.LengthFilter(60)});
        name.setTextSize(16);
        name.setTextColor(theme.ink);
        name.setText(draft);
        name.setMinHeight(dp(48));
        name.setBackground(control(theme.field, theme.edge, 8));
        name.setPaddingRelative(dp(10), dp(7), dp(10), dp(7));
        name.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence value, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence value, int start, int before, int count) {
                draft = value.toString();
                if (panelMessage != null) panelMessage.setVisibility(View.GONE);
            }
            @Override public void afterTextChanged(Editable value) {}
        });
        name.setOnEditorActionListener((view, action, event) -> {
            if (action != EditorInfo.IME_ACTION_DONE) return false;
            requestSave();
            return true;
        });
        add(dock, label, 4);
        add(dock, name, 5);
        String coordinates = pin.coordinates();
        if (narrowLargeText()) coordinates = coordinates.replace(", ", ",\n");
        add(dock, text(coordinates, 14, theme.muted), 6);
        addAccuracy(dock);
        panelMessage = text("", 14, theme.error);
        panelMessage.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        panelMessage.setVisibility(View.GONE);
        add(dock, panelMessage, 4);
        saveButton = placeButton(tr("Save place"), true, this::requestSave);
        addPanelAction(saveButton, 8);
        return name;
    }

    private void addPanelAction(Button action, int margin) {
        int width = getResources().getConfiguration().fontScale >= 1.5f ? MATCH : WRAP;
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(width, WRAP);
        size.topMargin = dp(margin);
        dock.addView(action, size);
    }

    private void beginName() {
        nameOrigin = panel;
        openPanel(Panel.NAME, "name");
    }

    private void beginDrop() {
        rememberPinParent(optionsParent);
        searchPinName = null;
        openPanel(Panel.DROP, null);
        web.requestFocus();
        web.send("drop");
    }

    private void dismissPanel() {
        switch (panel) {
            case DROP:
                optionsParent = restorePreviousPin();
                openPanel(Panel.PLACES, "drop");
                break;
            case PIN:
                openPanel(restorePreviousPin(), OPTIONS_OPENER);
                break;
            case PLACES:
                openPanel(optionsParent, OPTIONS_OPENER);
                break;
            case NAME:
                hideKeyboard();
                pendingName = null;
                openPanel(nameOrigin, "save");
                break;
            case LOCATION:
                location.stop();
                permissionPending = locateWhenReady = false;
                openPanel(locationOrigin, "location");
                break;
            case FIX:
                restoreBeforeFix();
                break;
            default:
                openPanel(Panel.NONE, "places");
        }
    }

    private void rememberPinParent(Panel returnTo) {
        Bundle parent = new Bundle();
        if (camera != null) parent.putString("camera", camera.state());
        if (pin != null) parent.putString("pin", pin.state());
        parent.putDouble("accuracy", pinAccuracy);
        parent.putString("pin-name", searchPinName);
        parent.putString("draft", draft);
        parent.putString("panel", returnTo.name());
        pinParents.addLast(parent);
    }

    private Panel restorePreviousPin() {
        web.send("stop-drop");
        Bundle parent = pinParents.pollLast();
        pin = parent == null ? null : MapPosition.read(parent.getString("pin"));
        pinAccuracy = parent == null ? Double.NaN : parent.getDouble("accuracy", Double.NaN);
        searchPinName = parent == null ? null : parent.getString("pin-name");
        draft = parent == null ? "" : parent.getString("draft", "");
        showViewerPin();
        MapPosition previous = parent == null ? null : MapPosition.read(parent.getString("camera"));
        if (previous != null) {
            camera = previous;
            web.send("camera", previous);
        }
        return parent == null ? Panel.NONE : restoredPanel(parent.getString("panel", Panel.NONE.name()));
    }

    private void requestSave() {
        if (pendingName != null || !ready || pin == null) return;
        String name = SavedMapPlaces.normalizeName(draft);
        if (name.isEmpty()) {
            showPanelMessage(tr("Enter a place name."));
            return;
        }
        pendingName = name;
        saveButton.setEnabled(false);
        web.send("save-position");
    }

    private void savePin(MapPosition visible) {
        if (pendingName == null || panel != Panel.NAME) return;
        String name = pendingName;
        pendingName = null;
        try {
            confirmedPlace = addressBook.save(region, name, pin.atZoom(visible.zoom), pinAccuracy);
        } catch (IOException | JSONException unavailable) {
            showPanelMessage(tr("Could not save this place on this device. Try again."));
            saveButton.setEnabled(true);
            return;
        }
        MapPosition position = confirmedPlace.position;
        pin = camera = position;
        pinAccuracy = confirmedPlace.accuracy;
        pinParents.clear();
        fixParents.clear();
        if (openedPlace != null) {
            viewerTitle.setText(viewerName());
            web.send("name:" + viewerName());
        }
        showViewerPin();
        web.send("camera", position);
        hideKeyboard();
        draft = "";
        openPanel(Panel.SAVED, "saved-places");
    }

    private void showPanelMessage(String message) {
        panelMessage.setText(message);
        panelMessage.setVisibility(View.VISIBLE);
    }

    private void hideKeyboard() {
        View focus = getCurrentFocus();
        if (focus != null) getSystemService(InputMethodManager.class).hideSoftInputFromWindow(focus.getWindowToken(), 0);
    }

    private void drawRecovery(boolean largeText) {
        recovery = new ScrollView(this);
        recovery.setVisibility(View.GONE);
        recovery.setPadding(dp(16), dp(16), dp(16), dp(16));
        stage.addView(recovery, MATCH, MATCH);
        recovery.setBackgroundColor(theme.paper);
        LinearLayout panel = column();
        panel.setPaddingRelative(dp(19), dp(18), dp(16), dp(18));
        GradientDrawable border = rounded(theme.field, theme.edge, 7, 1);
        GradientDrawable accent = new GradientDrawable();
        accent.setColor(theme.error);
        accent.setCornerRadii(new float[]{dp(7), dp(7), 0, 0, 0, 0, dp(7), dp(7)});
        LayerDrawable background = new LayerDrawable(new android.graphics.drawable.Drawable[]{border, accent});
        background.setLayerGravity(1, Gravity.START | Gravity.FILL_VERTICAL);
        background.setLayerWidth(1, dp(3));
        panel.setBackground(background);
        recovery.addView(panel, MATCH, WRAP);

        panel.addView(title(tr("Map unavailable"), 22), MATCH, WRAP);
        recoveryMessage = text("", 16, theme.ink);
        recoveryMessage.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        add(panel, recoveryMessage, 8);
        recoveryCoordinates = text("", 14, theme.muted);
        recoveryCoordinates.setVisibility(View.GONE);
        add(panel, recoveryCoordinates, 8);
        retry = button(tr("Try again"), 16);
        retry.setTextColor(theme.onAction);
        retry.setPadding(dp(16), dp(6), dp(16), dp(6));
        retry.setBackground(control(theme.action, theme.action, 8));
        retry.setOnClickListener(v -> {
            retryHadFocus = retry.isFocused();
            retryHadAccessibilityFocus = retry.isAccessibilityFocused();
            startMap();
        });
        LinearLayout.LayoutParams action = new LinearLayout.LayoutParams(largeText ? MATCH : WRAP, WRAP);
        action.topMargin = dp(16);
        panel.addView(retry, action);
    }

    private void startMap() {
        if (web != null || regionCheck != null) return;
        if (!lanAllowed()) {
            showMapError(Failure.CONNECTION);
            return;
        }
        if (failure != null) {
            retry.setText(tr("Opening map…"));
            retry.setEnabled(false);
            retry.setAlpha(0.7f);
        }
        if (region == null) {
            resolveSavedRegion();
            return;
        }
        web = new MapWebView(this, server, region, config(), new MapWebView.Listener() {
            @Override public void message(String value) { mapMessage(value); }
            @Override public void rendererStopped() { showMapError(Failure.VIEWER); }
        });
        if (compactViewer != null) {
            web.setOnTouchListener((view, event) -> {
                if (event.getActionMasked() == MotionEvent.ACTION_DOWN)
                    view.getParent().requestDisallowInterceptTouchEvent(true);
                return false;
            });
        }
        stage.addView(web, 0, new FrameLayout.LayoutParams(MATCH, MATCH));
        stage.postDelayed(timeout, 30000);
        web.open();
    }

    private void resolveSavedRegion() {
        int request = viewerGeneration;
        regionCheck = coverageWorker.submit(() -> {
            List<Region> available;
            try {
                available = NomadLibrary.mapRegions(server);
            } catch (IOException | JSONException unavailable) {
                available = null;
            }
            List<Region> found = available;
            runOnUiThread(() -> {
                if (request != viewerGeneration || openedPlace == null) return;
                regionCheck = null;
                if (found != null) {
                    regions = found;
                    region = findRegion(openedPlace.regionId);
                }
                if (region == null) showMapError(Failure.CONNECTION);
                else startMap();
            });
        });
    }

    private boolean lanAllowed() {
        return Build.VERSION.SDK_INT < 37
            || checkSelfPermission(android.Manifest.permission.ACCESS_LOCAL_NETWORK) == PackageManager.PERMISSION_GRANTED;
    }

    private static String cssColor(int color) {
        return String.format(Locale.ROOT, "#%06x", color & 0xffffff);
    }

    private String config() {
        try {
            double[] bounds = region.bounds;
            JSONObject config = new JSONObject().put("name", viewerName())
                .put("language", ReaderText.language())
                .put("mapTitle", tr("Offline map"))
                .put("panHint", tr("%1$s map. Use the arrow keys to pan."))
                .put("placeHint", tr("Press Enter to use the map center."))
                .put("night", theme == ReaderTheme.NIGHT)
                .put("world", region.global)
                .put("maxZoom", region.maxZoom + 1)
                .put("bounds", new JSONArray().put(new JSONArray().put(bounds[0]).put(bounds[1]))
                    .put(new JSONArray().put(bounds[2]).put(bounds[3])))
                .put("pinColor", cssColor(theme.action))
                .put("locationPinColor", cssColor(theme == ReaderTheme.ORIGINAL ? 0xff295c85 : theme.focus))
                .put("pinInk", cssColor(theme.onAction))
                .put("pinSurface", cssColor(theme.field))
                .put("crosshairInk", cssColor(theme.ink))
                .put("placing", panel == Panel.DROP)
                .put("compactPinViewport", narrowLargeText());
            if (camera != null) config.put("camera", camera.atZoom(Math.min(camera.zoom, region.maxZoom + 1)).json());
            if (pin != null) config.put("pin", pin.json().getJSONArray("center"))
                .put("locationPin", MapLocation.validAccuracy(pinAccuracy));
            return config.toString();
        } catch (JSONException invalidBounds) {
            throw new IllegalStateException("Invalid discovered map bounds", invalidBounds);
        }
    }

    private void mapMessage(String value) {
        if (web == null || value == null) return;
        String labelPrefix = "visible-places:" + searchRequest + ":";
        if (searchRequested && value.startsWith(labelPrefix)) {
            try {
                JSONObject snapshot = new JSONObject(value.substring(labelPrefix.length()));
                MapPosition captured = MapPosition.read(snapshot.getJSONObject("camera").toString());
                if (captured != null) {
                    camera = searchResultCamera = captured;
                    updateCoordinateReadout();
                }
                searchLabels = MapSearch.readLabels(snapshot.getJSONArray("labels"), region);
            } catch (JSONException unreadable) {
                partialMap = true;
            }
            drawSearchResults();
            return;
        }
        switch (value) {
            case "ready":
                ready = true;
                stage.removeCallbacks(timeout);
                status.setVisibility(View.GONE);
                recovery.setVisibility(View.GONE);
                mapRail.setVisibility(View.VISIBLE);
                credit.setVisibility(View.VISIBLE);
                renderPanel(searchAfterRetry ? SEARCH_OPENER : panelFocusOnReady);
                if (searchExpanded && searchRequested) requestMapSearch();
                else if (searchAreaChanged) drawSearchResults();
                panelFocusOnReady = null;
                beginLocationWhenReady();
                if (!searchAfterRetry && retryHadFocus) {
                    viewerTitle.setFocusableInTouchMode(true);
                    viewerTitle.requestFocus();
                }
                if (!searchAfterRetry && retryHadAccessibilityFocus) {
                    viewerTitle.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null);
                }
                failure = null;
                repeatedFailure = retryHadFocus = retryHadAccessibilityFocus = false;
                searchAfterRetry = false;
                break;
            case "failed":
                showMapError(Failure.CONNECTION);
                break;
            case "readout-blur":
                coordinatesReadout.setShadowLayer(0, 0, 0, Color.TRANSPARENT);
                break;
            case "graphics":
                showMapError(Failure.VIEWER);
                break;
            case "partial":
                if (ready) {
                    partialMap = true;
                    drawSearchResults();
                    FrameLayout.LayoutParams placement = (FrameLayout.LayoutParams) status.getLayoutParams();
                    placement.topMargin = dp(67);
                    status.setLayoutParams(placement);
                    status.setText(tr("Some map data could not be loaded."));
                    status.setVisibility(View.VISIBLE);
                }
                break;
            case "pin-outside":
                if (panel == Panel.DROP) showPanelMessage(tr("Choose a spot within this map."));
                break;
            default:
                mapPositionMessage(value);
        }
    }

    private void mapPositionMessage(String value) {
        int split = value.indexOf(':');
        String type = value.startsWith("{") ? "" : value.substring(0, split < 0 ? 0 : split);
        String payload = type.isEmpty() ? value : value.substring(split + 1);
        MapPosition position = MapPosition.read(payload);
        if (position == null || position.zoom < (region.global ? -1 : 0) || position.zoom > region.maxZoom + 1) return;
        switch (type) {
            case "pin":
                if (panel == Panel.DROP) {
                    pin = camera = position;
                    pinAccuracy = Double.NaN;
                    draft = "";
                    openPanel(Panel.PIN, OPTIONS_OPENER);
                }
                break;
            case "drop-start":
                Bundle parent = pinParents.peekLast();
                if (panel == Panel.DROP && parent != null) {
                    parent.putString("camera", position.state());
                    camera = position;
                    updateCoordinateReadout();
                }
                break;
            case "save-position":
                savePin(position);
                break;
            case "":
                camera = position;
                updateCoordinateReadout();
                if (searchRequested && searchResultCamera != null
                        && (Math.abs(position.latitude - searchResultCamera.latitude) > 1e-8
                            || Math.abs(position.longitude - searchResultCamera.longitude) > 1e-8
                            || Math.abs(position.zoom - searchResultCamera.zoom) > 1e-8)) {
                    searchRequested = false;
                    searchAreaChanged = true;
                    drawSearchResults();
                }
                break;
        }
    }

    private void showMapError(Failure reason) {
        if (searchRequested || searchAreaChanged || searchField.hasFocus() || searchSubmit.hasFocus() || searchExpand.hasFocus()) {
            hideKeyboard();
            clearMapSearchResults();
            searchAfterRetry = true;
        }
        repeatedFailure = failure != null;
        failure = reason;
        closeMap();
        showRecovery();
    }

    private void showRecovery() {
        status.setVisibility(View.GONE);
        mapRail.setVisibility(View.GONE);
        showMapSearchControls();
        placesButton.setVisibility(View.GONE);
        mapOptionsPopup.setVisibility(View.GONE);
        setDockVisible(false);
        mapAccuracy.setVisibility(View.GONE);
        credit.setVisibility(View.GONE);
        recoveryCoordinates.setVisibility(openedPlace == null ? View.GONE : View.VISIBLE);
        if (openedPlace != null) recoveryCoordinates.setText(reopenedOrConfirmed().position.coordinates());
        recoveryMessage.setText(failure == Failure.VIEWER
            ? tr("The map viewer could not display this map. Try opening it again.")
            : repeatedFailure
                ? tr("The map is still unavailable. Check your NOMAD connection and try again.")
                : tr("Check your connection to the NOMAD server, then try again."));
        retry.setText(tr("Try again"));
        retry.setEnabled(true);
        retry.setAlpha(1f);
        recovery.setVisibility(View.VISIBLE);
        if (searchAfterRetry) focusPlaceControl(retry, true);
        if (retryHadFocus) retry.requestFocus();
        if (retryHadAccessibilityFocus) {
            retry.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null);
        }
    }

    private void closeMap() {
        if (location != null) location.stop();
        viewerGeneration++;
        if (regionCheck != null) {
            regionCheck.cancel(true);
            regionCheck = null;
        }
        pendingName = null;
        partialMap = false;
        readoutBackdrop = null;
        if (mapRail != null) mapRail.removeCallbacks(syncReadoutBackdrop);
        if (stage != null) stage.removeCallbacks(timeout);
        if (web != null) {
            MapWebView old = web;
            web = null;
            stage.removeView(old);
            old.close();
        }
        ready = false;
    }

    private void installInsets(LinearLayout root, LinearLayout mast, int statusColor) {
        boolean lightStatus = theme == ReaderTheme.DAYLIGHT || (viewingMap() && theme != ReaderTheme.NIGHT);
        boolean lightNav = theme != ReaderTheme.NIGHT;
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            root.setOnApplyWindowInsetsListener((view, insets) -> {
                android.graphics.Insets edges = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                root.setPadding(edges.left, 0, edges.right, edges.bottom);
                mast.setPadding(0, edges.top, 0, 0);
                return WindowInsets.CONSUMED;
            });
            getWindow().setStatusBarColor(Color.TRANSPARENT);
            getWindow().setNavigationBarColor(Color.TRANSPARENT);
            getWindow().setNavigationBarContrastEnforced(false);
            WindowInsetsController controller = getWindow().getInsetsController();
            if (controller != null) {
                int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                    | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                controller.setSystemBarsAppearance(
                    (lightStatus ? WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS : 0)
                    | (lightNav ? WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS : 0), mask);
            }
            root.requestApplyInsets();
        } else {
            getWindow().setStatusBarColor(statusColor);
            getWindow().setNavigationBarColor(theme.paper);
            getWindow().getDecorView().setSystemUiVisibility(
                (lightStatus ? View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR : 0)
                | (lightNav ? View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR : 0));
        }
    }

    private TextView mapCredit() {
        SpannableString attribution = new SpannableString("© " + OPENSTREETMAP + " · " + PROTOMAPS);
        addCredit(attribution, OPENSTREETMAP, "https://www.openstreetmap.org/copyright");
        addCredit(attribution, PROTOMAPS, "https://protomaps.com");
        TextView view = text(attribution, 12, theme.ink);
        view.setLinkTextColor(theme.ink);
        view.setMovementMethod(LinkMovementMethod.getInstance());
        view.setGravity(Gravity.END);
        view.setPadding(dp(12), dp(5), dp(12), dp(5));
        view.setBackgroundColor(theme.field);
        return view;
    }

    private void addCredit(SpannableString text, String name, String address) {
        int start = text.toString().indexOf(name);
        text.setSpan(new ClickableSpan() {
            @Override public void onClick(View widget) {
                try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(address))); }
                catch (ActivityNotFoundException missing) {
                    Toast.makeText(MapReaderActivity.this, tr("A browser is needed to open the map credits."), Toast.LENGTH_SHORT).show();
                }
            }

            @Override public void updateDrawState(TextPaint paint) {
                paint.setColor(theme.ink);
                paint.setUnderlineText(true);
            }
        }, start, start + name.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }

    private Button zoomButton(String label, String accessibleName, boolean closer) {
        Button button = button(label, 24);
        button.setContentDescription(accessibleName);
        button.setGravity(Gravity.CENTER);
        button.setBackground(control(theme.field, theme.edge, 7));
        button.setElevation(dp(2));
        button.setOnClickListener(v -> { if (web != null && ready) web.zoom(closer); });
        return button;
    }

    private Button backButton(String label, int fill) {
        Button view = button(label, 16);
        view.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        view.setPaddingRelative(dp(3), dp(4), dp(3), dp(4));
        Path path = new Path();
        path.moveTo(10, 2);
        path.lineTo(4, 8);
        path.lineTo(10, 14);
        ShapeDrawable chevron = new ShapeDrawable(new PathShape(path, 16, 16));
        chevron.setBounds(0, 0, dp(16), dp(16));
        Paint paint = chevron.getPaint();
        paint.setColor(theme.ink);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.7f);
        paint.setAntiAlias(true);
        chevron.setAutoMirrored(true);
        view.setCompoundDrawablesRelative(chevron, null, null, null);
        view.setCompoundDrawablePadding(dp(6));
        view.setBackground(control(fill, fill, 6));
        view.setOnClickListener(v -> goBack());
        return view;
    }

    private Button button(String label, int size) {
        Button view = new Button(this);
        view.setAllCaps(false);
        view.setText(label);
        view.setTextSize(size);
        view.setTextColor(theme.ink);
        view.setMinHeight(dp(48));
        view.setMinWidth(dp(48));
        view.setIncludeFontPadding(false);
        view.setPadding(0, 0, 0, 0);
        view.setStateListAnimator(null);
        return view;
    }

    private RippleDrawable control(int fill, int edge, int radius) {
        StateListDrawable shape = new StateListDrawable();
        shape.addState(new int[]{android.R.attr.state_focused}, rounded(fill, theme.focus, radius, 3));
        shape.addState(new int[]{}, rounded(fill, edge, radius, 1));
        return new RippleDrawable(ColorStateList.valueOf(0x22000000), shape, null);
    }

    private RippleDrawable shelf(int order) {
        int fill = order % 3 == 2 ? theme.shelfThree : order % 3 == 1 ? theme.shelfTwo : theme.shelfOne;
        float[] corners = {dp(4), dp(4), dp(13), dp(13), dp(13), dp(13), dp(4), dp(4)};
        GradientDrawable cover = rounded(fill, theme.seam, 0, 1);
        cover.setCornerRadii(corners);
        GradientDrawable spine = new GradientDrawable();
        spine.setColor(order % 3 == 1 ? theme.spine : theme.art);
        spine.setCornerRadii(new float[]{dp(4), dp(4), 0, 0, 0, 0, dp(4), dp(4)});
        LayerDrawable layers = new LayerDrawable(new android.graphics.drawable.Drawable[]{cover, spine});
        layers.setLayerGravity(1, Gravity.START | Gravity.FILL_VERTICAL);
        layers.setLayerWidth(1, dp(4));
        GradientDrawable focus = rounded(fill, theme.focus, 0, 3);
        focus.setCornerRadii(corners);
        StateListDrawable shape = new StateListDrawable();
        shape.addState(new int[]{android.R.attr.state_focused}, focus);
        shape.addState(new int[]{}, layers);
        return new RippleDrawable(ColorStateList.valueOf(0x22000000), shape, null);
    }

    private GradientDrawable rounded(int fill, int edge, int radius, int stroke) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(fill);
        shape.setCornerRadius(dp(radius));
        shape.setStroke(dp(stroke), edge);
        return shape;
    }

    private TextView text(CharSequence label, int size, int color) {
        TextView view = new TextView(this);
        view.setText(label);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setIncludeFontPadding(false);
        view.setLineSpacing(dp(2), 1f);
        return view;
    }

    private TextView title(String label, int size) {
        TextView title = text(label, size, theme.ink);
        title.setTypeface(Typeface.create(theme.titleFont, Typeface.NORMAL));
        if (Build.VERSION.SDK_INT >= 28) title.setAccessibilityHeading(true);
        return title;
    }

    private LinearLayout column() {
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        return column;
    }

    private void rule(LinearLayout container, int color) {
        View line = new View(this);
        line.setBackgroundColor(color);
        container.addView(line, MATCH, dp(1));
    }

    private void add(LinearLayout layout, View child, int margin) {
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(MATCH, WRAP);
        size.topMargin = dp(margin);
        layout.addView(child, size);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
