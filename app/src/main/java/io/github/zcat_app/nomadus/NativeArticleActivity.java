package io.github.zcat_app.nomadus;

import static io.github.zcat_app.nomadus.ReaderText.tr;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.os.Bundle;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.ImageButton;
import android.widget.FrameLayout;
import android.widget.Button;
import android.widget.ProgressBar;
import android.graphics.drawable.GradientDrawable;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;
import android.window.OnBackInvokedDispatcher;

import java.io.ByteArrayInputStream;
import java.net.URI;
import java.util.ArrayList;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Reads the installed document in its own WebView. The results Activity owns the return to Search. */
public final class NativeArticleActivity extends ReaderActivity {
    private static final String BASE = "base";
    private static final String PATH = "path";
    private static final String THEME = "theme";
    private static final String SOURCE = "source";
    private static final String SERVER = "server";
    private static final String TITLE = "title";
    private static final String HISTORY = "history";
    private static final String PAGE = "page";

    private final ArrayList<Bundle> history = new ArrayList<>();
    private Bundle page;
    private URI base;
    private volatile String archivePrefix;
    private WikiArchive downloads;
    private volatile WikiArchive.Copy local;
    private WikiArchive.Copy copy;
    private final ExecutorService work = Executors.newSingleThreadExecutor();
    private Future<?> job;
    private WikiArchive.Transfer transfer;
    private LinearLayout notice;
    private TextView status;
    private String candidate, noticeKey;
    private boolean connected, newer;
    private String server, initialPath, initialTitle, source;
    private ArticleBookmarks bookmarks;
    private ReaderTheme theme;
    private WebView document;
    private TextView unavailable;
    private ImageButton back, bookmark, options;
    private String loading;
    private boolean ready, failed, followingLink;
    private int navigation;
    static final String LIBRARY = "reading-library";
    static final String RESUME = "continue-reading";
    static final String EXACT_EDITION = "linked-edition";
    static final String BEGINNING = "start-reading";
    static final int CHANGED = RESULT_FIRST_USER, MISSING = RESULT_FIRST_USER + 1, OFFLINE = RESULT_FIRST_USER + 2;
    private String readingLibrary, passageScript;
    private int captureSerial;
    private final Runnable checkpoint = this::savePassage;

    static Intent intent(Context context, String server, URI base, String path, ReaderTheme theme,
                         String source, String title) {
        return new Intent(context, NativeArticleActivity.class)
            .putExtra(SERVER, server)
            .putExtra(BASE, base == null ? null : base.toString())
            .putExtra(PATH, path)
            .putExtra(THEME, theme.label)
            .putExtra(SOURCE, source)
            .putExtra(TITLE, title);
    }

    /** The archive key in the row is authoritative, even if an edition has since disappeared. */
    static String archivePath(String path) {
        if (path == null || !path.startsWith("/content/")) return null;
        int end = path.indexOf('/', "/content/".length());
        return end > "/content/".length() && end + 1 < path.length() ? path.substring(0, end) : null;
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        String address = getIntent().getStringExtra(BASE);
        base = address == null ? null : URI.create(address);
        server = getIntent().getStringExtra(SERVER);
        readingLibrary = getIntent().getStringExtra(LIBRARY);
        if (readingLibrary == null) readingLibrary = server;
        try (java.util.Scanner script = new java.util.Scanner(getAssets().open("reading-position.js"), "UTF-8")) {
            passageScript = script.useDelimiter("\\A").next();
        } catch (IOException missing) {
            android.util.Log.w("Nomadus", "Reading checkpoint unavailable", missing);
        }
        initialPath = getIntent().getStringExtra(PATH);
        initialTitle = getIntent().getStringExtra(TITLE);
        source = getIntent().getStringExtra(SOURCE);
        if (source == null) source = "Wikipedia";
        if (server != null) bookmarks = new ArticleBookmarks(this);
        boolean canResumeCopy = false;
        if (server != null && initialPath != null && initialPath.startsWith("/content/wikipedia_")) {
            downloads = new WikiArchive(getNoBackupFilesDir(), server);
            WikiArchive.Copy saved = ReadingPosition.displayCopy(initialPath, downloads.find(initialPath), exactEdition(), false);
            canResumeCopy = saved != null;
            if (base == null && saved != null) base = saved.base;
        }
        String archive = archivePath(initialPath);
        if (base != null && archive != null) archivePrefix = base.getRawPath() + archive + "/";
        theme = ReaderTheme.fromLabel(getIntent().getStringExtra(THEME));
        draw();
        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::goBack);
        }

        page = state == null ? null : state.getBundle(PAGE);
        if (page == null) {
            page = location(archivePrefix == null ? null : base + initialPath);
            if (getIntent().hasExtra(RESUME)) {
                page.putString(RESUME, getIntent().getStringExtra(RESUME));
            } else if (getIntent().hasExtra(BEGINNING)) {
                page.putString(RESUME, "{\"start\":true}");
            } else if (canResumeCopy) {
                int offset = downloads.resumeAt(initialPath);
                if (offset > 0) page.putInt("scroll", offset);
            }
        }
        if (state != null) {
            ArrayList<Bundle> saved = state.getParcelableArrayList(HISTORY);
            if (saved != null) history.addAll(saved);
        }
        loadPage();
    }

    private void draw() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(theme.paper);
        LinearLayout toolbar = new LinearLayout(this);
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        toolbar.setPadding(dp(6), dp(6), dp(6), dp(6));
        toolbar.setBackgroundColor(theme.field);
        back = toolbarButton(R.drawable.article_back, tr("Back"));
        back.setOnClickListener(v -> goBack());
        toolbar.addView(back, dp(48), dp(48));
        TextView sourceLabel = new TextView(this);
        sourceLabel.setText(source);
        sourceLabel.setTextSize(16);
        sourceLabel.setTextColor(theme.ink);
        sourceLabel.setPaddingRelative(dp(4), 0, 0, 0);
        LinearLayout labels = new LinearLayout(this);
        labels.setOrientation(LinearLayout.VERTICAL);
        labels.addView(sourceLabel);
        status = new TextView(this);
        status.setTextSize(14);
        status.setTextColor(theme.action);
        status.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        status.setPaddingRelative(dp(4), 0, 0, 0);
        status.setVisibility(View.GONE);
        labels.addView(status);
        toolbar.addView(labels, new LinearLayout.LayoutParams(0, -2, 1));
        if (bookmarks != null) {
            bookmark = toolbarButton(R.drawable.bookmark_outline, tr("Bookmark article"));
            bookmark.setOnClickListener(this::toggleBookmark);
            toolbar.addView(bookmark, dp(48), dp(48));
            options = toolbarButton(R.drawable.article_overflow, tr("Article options"));
            options.setOnClickListener(v -> showArticleOptions());
            toolbar.addView(options, dp(48), dp(48));
        }
        root.addView(toolbar, -1, -2);
        View divider = new View(this);
        divider.setBackgroundColor(theme.edge);
        root.addView(divider, -1, dp(1));

        unavailable = new TextView(this);
        unavailable.setText(tr("This page is unavailable."));
        unavailable.setTextColor(theme.ink);
        unavailable.setTextSize(16);
        unavailable.setPadding(dp(24), dp(24), dp(24), dp(24));
        unavailable.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        unavailable.setVisibility(View.GONE);
        root.addView(unavailable, -1, -2);

        document = new WebView(this);
        document.setBackgroundColor(theme.paper);
        document.getSettings().setAllowFileAccess(false);
        document.getSettings().setAllowContentAccess(false);
        document.getSettings().setJavaScriptEnabled(true);
        document.getSettings().setTextZoom(Math.round(100 * getResources().getConfiguration().fontScale));
        document.getSettings().setBuiltInZoomControls(true);
        document.getSettings().setDisplayZoomControls(false);
        document.setWebViewClient(new ArchiveClient());
        document.setOnScrollChangeListener((v, x, y, oldX, oldY) -> {
            document.removeCallbacks(checkpoint);
            if (ready && !followingLink) document.postDelayed(checkpoint, 160);
        });
        FrameLayout viewport = new FrameLayout(this);
        viewport.addView(document, -1, -1);
        notice = new LinearLayout(this);
        notice.setGravity(Gravity.CENTER_VERTICAL);
        notice.setPadding(dp(16), dp(8), dp(4), dp(8));
        notice.setElevation(dp(4));
        GradientDrawable surface = new GradientDrawable();
        surface.setCornerRadius(dp(13));
        surface.setColor((theme.shelfOne & 0x00ffffff) | 0xf5000000);
        surface.setStroke(dp(1), theme.edge);
        notice.setBackground(surface);
        notice.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        notice.setVisibility(View.GONE);
        FrameLayout.LayoutParams bottom = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        bottom.setMargins(dp(10), 0, dp(10), dp(18));
        viewport.addView(notice, bottom);
        root.addView(viewport, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
        installInsets(root);
    }

    private ImageButton toolbarButton(int icon, String label) {
        ImageButton button = new ImageButton(this);
        button.setContentDescription(label);
        button.setImageResource(icon);
        button.setImageTintList(ColorStateList.valueOf(theme.ink));
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(theme.ink & 0x33ffffff),
            null, new ColorDrawable(Color.WHITE)));
        return button;
    }

    private String bookmarkPath() {
        if (followingLink || (!ready && !failed)) return null;
        String url = ready ? document.getUrl() : page.getString("url");
        URI uri = parse(url);
        if (uri != null && insideArchive(uri)) {
            String path = uri.getRawPath().substring(base.getRawPath().length());
            if (downloads != null) {
                for (ArticleBookmarks.Entry entry : bookmarks.list(server))
                    if (WikiArchive.key(entry.path).equals(WikiArchive.key(path))) return entry.path;
            }
            return path;
        }
        return failed && url == null ? initialPath : null;
    }

    private boolean bookmarked(String path) {
        return server != null && path != null && ArticleBookmarks.indexOf(bookmarks.list(server), path) >= 0;
    }

    private void updateBookmarkControls() {
        if (bookmarks == null) return;
        String path = bookmarkPath();
        boolean saved = bookmarked(path);
        boolean enabled = server != null && path != null && (ready || saved);
        bookmark.setEnabled(enabled);
        options.setEnabled(enabled || copy != null);
        bookmark.setImageResource(saved ? R.drawable.bookmark_filled : R.drawable.bookmark_outline);
        bookmark.setContentDescription(saved ? tr("Remove bookmark") : tr("Bookmark article"));
        if (Build.VERSION.SDK_INT >= 30) bookmark.setStateDescription(saved ? tr("Bookmarked") : null);
    }

    private void showArticleOptions() {
        String path = bookmarkPath();
        if (path == null) return;
        int style = theme == ReaderTheme.NIGHT ? android.R.style.Theme_Material : android.R.style.Theme_Material_Light;
        PopupMenu menu = new PopupMenu(new ContextThemeWrapper(this, style), options);
        if (ready || bookmarked(path))
            menu.getMenu().add(0, 1, 0, bookmarked(path) ? tr("Remove bookmark") : tr("Save article"));
        if (downloads != null) {
            if (copy == null && ready) menu.getMenu().add(0, 2, 1, tr("Download for offline reading"));
            if (copy != null) {
                if (connected || local == null)
                    menu.getMenu().add(0, 3, 1, local == null ? tr("Read downloaded copy") : tr("Read server version"));
                if (newer) menu.getMenu().add(0, 2, 2, tr("Update download"));
                menu.getMenu().add(0, 4, 3, tr("Remove download"));
            }
        }
        menu.setOnMenuItemClickListener(item -> {
            if (!path.equals(bookmarkPath())) return true;
            switch (item.getItemId()) {
                case 1: toggleBookmark(options); break;
                case 2:
                    if (copy == null) DownloadViews.article(this, theme, options, document.getTitle(), () -> {
                        if (path.equals(bookmarkPath()) && ready) download();
                    });
                    else download();
                    break;
                case 3: switchCopy(local != null); break;
                case 4: removeDownload(); break;
            }
            return true;
        });
        menu.setOnDismissListener(ignored -> {
            if (options.isEnabled()) {
                options.setFocusableInTouchMode(true);
                options.requestFocus();
            }
        });
        menu.show();
    }

    private void toggleBookmark(View opener) {
        String path = bookmarkPath();
        if (server == null || path == null) return;
        java.util.List<ArticleBookmarks.Entry> saved = bookmarks.list(server);
        int index = ArticleBookmarks.indexOf(saved, path);
        if (index >= 0) {
            ArticleBookmarks.Entry original = saved.get(index);
            boolean copyKept = downloads != null && downloads.find(path) != null;
            BookmarkRemoval.confirm(this, theme, opener, original.title + " · " + original.source, copyKept, () -> {
                if (!bookmarks.change(server, original, index, false)) {
                    Toast.makeText(this, tr("Couldn’t update Saved articles."), Toast.LENGTH_SHORT).show();
                    return;
                }
                updateBookmarkControls();
                BookmarkRemoval.undo(this, theme, copyKept, () -> {
                    if (!bookmarks.change(server, original, index, true)) throw new IOException("Restore failed");
                    updateBookmarkControls();
                });
            });
            return;
        }
        if (!ready) return;
        String title = ready ? document.getTitle() : null;
        if ((title == null || title.trim().isEmpty()) && path.equals(initialPath)) title = initialTitle;
        if (title == null || title.trim().isEmpty()) {
            title = android.net.Uri.decode(path.substring(path.lastIndexOf('/') + 1)).replace('_', ' ');
        }
        ArticleBookmarks.Entry entry = new ArticleBookmarks.Entry(path, title, source);
        if (!bookmarks.change(server, entry, Integer.MAX_VALUE, true)) {
            Toast.makeText(this, tr("Couldn’t update Saved articles."), Toast.LENGTH_SHORT).show();
            return;
        }
        updateBookmarkControls();
        BookmarkRemoval.clear(this);
        Toast.makeText(this, tr("Added to Saved articles"), Toast.LENGTH_SHORT).show();
    }

    private void installInsets(LinearLayout root) {
        boolean light = theme != ReaderTheme.NIGHT;
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            root.setOnApplyWindowInsetsListener((v, insets) -> {
                android.graphics.Insets edges = insets.getInsets(WindowInsets.Type.systemBars()
                    | WindowInsets.Type.displayCutout());
                root.setPadding(edges.left, edges.top, edges.right, edges.bottom);
                return WindowInsets.CONSUMED;
            });
            getWindow().setStatusBarColor(Color.TRANSPARENT);
            getWindow().setNavigationBarColor(Color.TRANSPARENT);
            getWindow().setNavigationBarContrastEnforced(false);
            WindowInsetsController controller = getWindow().getInsetsController();
            int flags = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            if (controller != null) controller.setSystemBarsAppearance(light ? flags : 0, flags);
        } else {
            getWindow().setStatusBarColor(theme.field);
            getWindow().setNavigationBarColor(theme.paper);
            getWindow().getDecorView().setSystemUiVisibility(light
                ? View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR : 0);
        }
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private boolean insideArchive(URI uri) {
        if (archivePrefix == null || !NomadAddress.sameOrigin(base, uri)) return false;
        String rawPath = uri.getRawPath(), decoded = uri.getPath();
        if (!rawPath.startsWith(archivePrefix) || rawPath.length() == archivePrefix.length()
            || decoded.indexOf('\\') >= 0) return false;
        for (String segment : decoded.split("/")) {
            if (".".equals(segment) || "..".equals(segment)) return false;
        }
        return true;
    }

    private static URI parse(String url) {
        if (url == null) return null;
        try {
            return URI.create(url);
        } catch (IllegalArgumentException invalid) {
            return null;
        }
    }

    private boolean insideArchive(String url) {
        URI uri = parse(url);
        return uri != null && insideArchive(uri);
    }

    private static String withoutFragment(String url) {
        int fragment = url.indexOf('#');
        return fragment >= 0 ? url.substring(0, fragment) : url;
    }

    private static Bundle location(String url) {
        Bundle location = new Bundle();
        location.putString("url", url);
        return location;
    }

    // The intent survives rotation and history navigation. The passage in the page
    // bundle is consumed once and must never decide which edition to display.
    private boolean exactEdition() {
        return getIntent().hasExtra(EXACT_EDITION) || getIntent().hasExtra(RESUME) || getIntent().hasExtra(BEGINNING);
    }

    private void loadPage() {
        navigation++;
        ready = false;
        failed = false;
        followingLink = false;
        updateBookmarkControls();
        cancelWork();
        loading = page.getString("url");
        document.stopLoading();
        copy = local = null;
        connected = newer = false;
        candidate = noticeKey = null;
        status.setVisibility(View.GONE);
        if (downloads != null && loading != null) {
            URI uri = parse(loading);
            if (uri != null && NomadAddress.sameOrigin(base, uri) && uri.getRawPath().startsWith(base.getRawPath() + "/content/wikipedia_")) {
                String path = uri.getRawPath().substring(base.getRawPath().length());
                String archive = archivePath(path);
                if (archive != null) {
                    archivePrefix = base.getRawPath() + archive + "/";
                    copy = downloads.find(path);
                    if (copy != null) {
                        // Keep the installed version for Read downloaded copy and verified updates.
                        local = ReadingPosition.displayCopy(path, copy, exactEdition(), page.getBoolean("server"));
                        status.setText(local == null ? tr("Server version") : tr("On this phone"));
                        status.setVisibility(View.VISIBLE);
                    }
                }
            }
        }
        if (downloads != null) document.getSettings().setCacheMode(android.webkit.WebSettings.LOAD_NO_CACHE);
        document.setVisibility(View.INVISIBLE);
        unavailable.setVisibility(View.GONE);
        if (insideArchive(loading)) document.loadUrl(loading);
        else showUnavailable();
    }

    private void resumeFailed(int reason) {
        failed = true;
        setResult(reason);
        finish();
    }

    private void showUnavailable() {
        if (page.containsKey(RESUME)) {
            resumeFailed(MISSING);
            return;
        }
        ready = false;
        failed = true;
        unavailable.setVisibility(View.VISIBLE);
        document.setVisibility(View.INVISIBLE);
        updateBookmarkControls();
        back.requestFocus();
    }

    private Bundle currentPosition() {
        Bundle position = new Bundle(page);
        if (ready && !followingLink && insideArchive(document.getUrl())) {
            position.putString("url", document.getUrl());
            position.putInt("scroll", document.getScrollY());
            position.putInt("width", document.getWidth());
            position.putInt("height", document.getHeight());
            position.putInt("zoom", document.getSettings().getTextZoom());
            position.remove("link");
        }
        return position;
    }

    private void rememberDownload() {
        WikiArchive.Copy saved = local;
        if (saved != null && ready && !followingLink && insideArchive(document.getUrl()))
            downloads.remember(saved, document.getScrollY());
    }

    private void savePassage() {
        document.removeCallbacks(checkpoint);
        if (!ready || followingLink || readingLibrary == null || passageScript == null
                || !insideArchive(document.getUrl())) return;
        int visit = navigation, serial = ++captureSerial;
        String path = URI.create(document.getUrl()).getRawPath().substring(base.getRawPath().length());
        // A normal download lookup may resolve to another dated archive. Save the actual copy.
        String identity = local == null ? path : local.path;
        String edition = local == null ? source : local.source;
        document.evaluateJavascript(passageScript + "(null)", value -> {
            if (serial != captureSerial || visit != navigation || isDestroyed() || value == null) return;
            try {
                JSONArray result = new JSONArray(value);
                String title = result.getString(0);
                if (title.isEmpty() && path.equals(initialPath)) title = initialTitle;
                if (title == null || title.isEmpty())
                    title = android.net.Uri.decode(identity.substring(identity.lastIndexOf('/') + 1)).replace('_', ' ');
                new ReadingPosition(identity, title, edition, result.getString(1),
                    result.getJSONObject(2).toString(), server != null).save(getNoBackupFilesDir(), readingLibrary);
            } catch (JSONException | IOException error) {
                android.util.Log.w("Nomadus", "Could not save reading position", error);
            }
        });
    }

    @Override protected void onPause() {
        savePassage();
        rememberDownload();
        super.onPause();
    }

    private void openLink(String url) {
        rememberDownload();
        Bundle previous = currentPosition();
        history.add(previous);
        page = location(url);
        followingLink = true;
        updateBookmarkControls();
        // Keep the tap position on the same display and a link anchor if the page reflows.
        int visit = ++navigation;
        String target = JSONObject.quote(url);
        document.evaluateJavascript(String.format(Locale.ROOT,
            "(() => {\n" +
            "    const matches = Array.from(document.links).filter(link => link.href === %s);\n" +
            "    const clicked = window.nomadusArticleLink;\n" +
            "    let index = matches.indexOf(clicked);\n" +
            "    if (index < 0) index = matches.findIndex(link => {\n" +
            "        const box = link.getBoundingClientRect();\n" +
            "        return box.bottom > 0 && box.top < innerHeight;\n" +
            "    });\n" +
            "    return index < 0 ? null : [index, matches[index].getBoundingClientRect().top];\n" +
            "})()\n",
            target), value -> {
                if (visit != navigation || isFinishing() || isDestroyed()) return;
                if (value != null && !"null".equals(value)) {
                    try {
                        JSONArray anchor = new JSONArray(value);
                        previous.putString("link", url);
                        previous.putInt("link-index", anchor.getInt(0));
                        previous.putDouble("link-top", anchor.getDouble(1));
                    } catch (JSONException ignored) {
                        // The recorded pixel position is still usable.
                    }
                }
                loadPage();
            });
    }

    private void finishPage(WebView view, String url) {
        int visit = navigation;
        String css = String.format(Locale.ROOT,
            ":root, html, body, .mw-page-container {\n" +
            "    color-scheme: %s !important;\n" +
            "    --background-color-base: %s;\n" +
            "    --background-color-neutral-subtle: %s;\n" +
            "    --color-base: %s;\n" +
            "    --color-emphasized: %s;\n" +
            "    --color-subtle: %s;\n" +
            "    --color-progressive: %s;\n" +
            "    --color-visited: %s;\n" +
            "    --border-color-base: %s;\n" +
            "    background-color: %s !important;\n" +
            "    color: %s !important;\n" +
            "}\n" +
            ".mw-body { background-color: transparent; color: var(--color-base); }\n" +
            "a { color: var(--color-progressive); }\n" +
            "a:visited { color: var(--color-visited); }\n" +
            ".mw-parser-output :is(figure[typeof], figcaption, .thumbinner, .infobox, .wikitable,\n" +
            "  .wikitable > tbody > tr > th, .navbox, .navbox th, .navbox td) {\n" +
            "    background-color: var(--background-color-neutral-subtle) !important;\n" +
            "    border-color: var(--border-color-base) !important;\n" +
            "    color: var(--color-base) !important;\n" +
            "}\n",
            theme == ReaderTheme.NIGHT ? "dark" : "light", css(theme.paper),
                css(theme.field), css(theme.ink), css(theme.ink), css(theme.muted), css(theme.action),
                css(theme.focus), css(theme.edge), css(theme.paper), css(theme.ink));
        if (downloads != null) css += articleStyle();
        if (downloads != null && theme == ReaderTheme.NIGHT) {
            // Inline pale section headers and transparent line drawings assume a light page.
            css += ".mw-parser-output table.infobox th[colspan]{background-color:" + css(theme.mast)
                + "!important;color:" + css(theme.brand) + "!important}"
                + ".mw-parser-output table.infobox img[data-file-type=drawing]{background-color:"
                + css(theme.ink) + "!important}";
        }
        view.evaluateJavascript(String.format(Locale.ROOT,
            "(() => {\n" +
            "    let style = document.getElementById('nomadus-article-palette');\n" +
            "    if (!style) {\n" +
            "        style = document.createElement('style');\n" +
            "        style.id = 'nomadus-article-palette';\n" +
            "        document.head.append(style);\n" +
            "        document.addEventListener('click', event => {\n" +
            "            window.nomadusArticleLink = event.target.closest('a[href]');\n" +
            "        }, true);\n" +
            "    }\n" +
            "    style.textContent = %s;\n" +
            // Keep the actual infobox, identifiers and links. Move only an immediately following lead.
            "    if (%s && matchMedia('(max-width: 640px)').matches) {\n" +
            "        const box = document.querySelector('.mw-parser-output section[data-mw-section-id=\"0\"] > table.infobox:first-child');\n" +
            "        const lead = box && box.nextElementSibling;\n" +
            "        if (lead && lead.matches('p')) box.before(lead);\n" +
            "    }\n" +
            "})()\n",
            JSONObject.quote(css), downloads != null), ignored -> {
                if (visit != navigation || failed || !url.equals(view.getUrl())) return;
                restorePosition(view, visit);
            });
    }

    private void restorePosition(WebView view, int visit) {
        String link = page.getString("link");
        boolean reflowed = page.getInt("width") != view.getWidth()
            || page.getInt("height") != view.getHeight() || page.getInt("zoom") != view.getSettings().getTextZoom();
        String anchorScript = String.format(Locale.ROOT,
            "(() => {\n" +
            "    const link = Array.from(document.links).filter(a => a.href === %s)[%d];\n" +
            "    if (!link) return false;\n" +
            "    if (%s) {\n" +
            "        const box = link.getBoundingClientRect();\n" +
            "        const top = Math.max(8, Math.min(%s, innerHeight - box.height - 8));\n" +
            "        scrollTo({top: scrollY + box.top - top, behavior: 'instant'});\n" +
            "    }\n" +
            "    link.focus({preventScroll:true});\n" +
            "    return true;\n" +
            "})()\n",
            JSONObject.quote(link == null ? "" : link), page.getInt("link-index"),
                reflowed, Double.toString(page.getDouble("link-top")));
        view.postVisualStateCallback(visit, new WebView.VisualStateCallback() {
            @Override public void onComplete(long requestId) {
                if (visit != navigation || failed || isDestroyed()) return;
                if (page.containsKey(RESUME)) {
                    if (!insideArchive(view.getUrl())) { resumeFailed(MISSING); return; }
                    String path = URI.create(view.getUrl()).getRawPath().substring(base.getRawPath().length());
                    if (!URI.create(initialPath).equals(URI.create(path))) {
                        resumeFailed(MISSING);
                        return;
                    }
                    if (passageScript == null) { resumeFailed(CHANGED); return; }
                    view.evaluateJavascript(passageScript + "(" + page.getString(RESUME) + ")", found -> {
                        if (visit != navigation || failed || isDestroyed() || isFinishing()) return;
                        if (!"true".equals(found)) { resumeFailed(CHANGED); return; }
                        page.remove(RESUME);
                        reveal(visit);
                    });
                    return;
                }
                // During reflow the document anchor chooses the offset. Applying a pixel scroll
                // as well can race the WebView compositor and displace the restored link.
                if (link == null || !reflowed) restorePixelScroll(view);
                if (link != null) {
                    view.evaluateJavascript(anchorScript, found -> {
                        if (visit != navigation || failed || isDestroyed()) return;
                        if (reflowed && !"true".equals(found)) restorePixelScroll(view);
                        reveal(visit);
                    });
                } else reveal(visit);
            }
        });
    }

    private void restorePixelScroll(WebView view) {
        if (page.containsKey("scroll")) view.scrollTo(0, page.getInt("scroll"));
    }

    private void reveal(int visit) {
        if (visit != navigation || failed || isDestroyed()) return;
        ready = true;
        document.setVisibility(View.VISIBLE);
        document.removeCallbacks(checkpoint);
        document.post(checkpoint);
        updateBookmarkControls();
        if (page.getBoolean("downloading") && transfer == null) download();
        else if (copy != null) checkForUpdate();
    }

    private static String css(int color) {
        return String.format(Locale.ROOT, "#%06x", color & 0xffffff);
    }

    private final class ArchiveClient extends WebViewClient {
        @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
            String url = request.getUrl().toString();
            if (!"GET".equals(request.getMethod())) return true;
            if (!request.isForMainFrame()) return !insideArchive(url);
            if (followingLink) return true;
            if (insideArchive(url)) {
                if (!ready || withoutFragment(url).equals(withoutFragment(view.getUrl()))) return false;
                openLink(url);
                return true;
            }
            URI destination = parse(url);
            if (request.hasGesture() && destination != null && NomadAddress.isHttp(destination)
                && base != null && !NomadAddress.sameOrigin(base, destination)) {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, request.getUrl()));
                } catch (ActivityNotFoundException ignored) {
                    // There is no browser on the device.
                }
            } else if (!ready && request.isRedirect()) {
                showUnavailable();
            }
            return true;
        }

        @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
            String url = request.getUrl().toString();
            if ("GET".equals(request.getMethod()) && insideArchive(url)) {
                WikiArchive.Copy saved = local;
                if (saved == null) return null;
                try {
                    WikiArchive.Resource resource = saved.open(URI.create(url), archivePrefix);
                    return new WebResourceResponse(resource.mime, resource.mime.startsWith("text/") ? "UTF-8" : null,
                        resource.stream);
                } catch (IOException | IllegalArgumentException absent) {
                    return new WebResourceResponse("text/plain", "UTF-8", 404, "Not downloaded",
                        null, new ByteArrayInputStream(new byte[0]));
                }
            }
            return new WebResourceResponse("text/plain", "UTF-8", new ByteArrayInputStream(new byte[0]));
        }

        @Override public void onPageStarted(WebView view, String url, android.graphics.Bitmap icon) {
            if (!insideArchive(url)) {
                view.stopLoading();
                showUnavailable();
            } else {
                loading = url;
            }
        }

        @Override public void onPageFinished(WebView view, String url) {
            if (!failed && url.equals(loading) && url.equals(view.getUrl()) && insideArchive(url)) {
                finishPage(view, url);
            }
        }

        @Override public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
            if (request.isForMainFrame() && !ready && request.getUrl().toString().equals(loading)) {
                if (page.containsKey(RESUME)) resumeFailed(OFFLINE);
                else showUnavailable();
            }
        }

        @Override public void onReceivedHttpError(WebView view, WebResourceRequest request, WebResourceResponse response) {
            if (request.isForMainFrame() && !ready && request.getUrl().toString().equals(loading)) showUnavailable();
        }
    }

    private String articleStyle() {
        return "html,body,.mw-body,.vector-body,.mw-parser-output{font:16px/1.55 " + theme.titleFont + "!important}"
            + ".mw-page-container{padding:0 24px 96px!important}.mw-body,.mw-content-container,.mw-page-container-inner,"
            + ".mw-body-header,.vector-body{padding:0!important;margin:0!important}"
            + ".mw-body-header{border-bottom:1px solid " + css(theme.edge) + "!important;margin-bottom:12px!important}"
            + "#firstHeading{font:normal 30px/1.5 " + theme.titleFont + "!important;padding:0!important;"
            + "margin:0!important;border:none!important;color:" + css(theme.ink) + "!important}"
            + ".mw-parser-output .hatnote{font:italic 16px/1.65 sans-serif!important;text-align:center;"
            + "padding:0!important;margin:8px 0!important}"
            + "@media(max-width:640px){.mw-parser-output table.infobox{float:none!important;clear:both!important;"
            + "display:block!important;box-sizing:border-box!important;max-width:100%!important;"
            + "margin:12px auto!important;overflow-x:auto!important}}"
            + ".mw-parser-output figure[typeof]{float:none!important;display:block!important;box-sizing:border-box;"
            + "width:fit-content!important;max-width:100%!important;padding:4px!important;margin:0 auto!important;"
            + "border:1px solid " + css(theme.edge) + "!important;background:" + css(theme.field) + "!important}"
            + ".mw-parser-output figure img{display:block;max-width:100%!important;height:auto!important;margin:auto}"
            // Kiwix uses a table caption outside the image border. Make the image set the
            // intrinsic width, then wrap the caption inside the same padded, outlined block.
            + ".mw-parser-output figure[typeof] figcaption{display:block!important;width:0!important;"
            + "min-width:100%!important;text-align:start!important;overflow-wrap:anywhere!important;"
            + "font:14px/1.5 sans-serif!important;padding:3px 0!important;border:none!important;"
            + "color:" + css(theme.ink) + "!important;background:" + css(theme.field) + "!important}"
            + ".mw-parser-output figure[typeof] img{max-width:calc(100vw - 58px)!important;"
            + "border:none!important;padding:0!important}"
            + "a,a:visited{color:" + css(theme.action) + "!important}";
    }

    private void cancelWork() {
        if (job != null) job.cancel(true);
        if (transfer != null) transfer.cancel();
        transfer = null;
        job = null;
        notice.setVisibility(View.GONE);
        if (options != null) options.setVisibility(View.VISIBLE);
    }

    private void switchCopy(boolean fromServer) {
        rememberDownload();
        Bundle position = currentPosition();
        String path = fromServer ? candidate : copy.path;
        if (path == null) return;
        position.remove("transferPath");
        position.remove("downloading");
        position.putString("url", base + path);
        position.putBoolean("server", fromServer);
        page = position;
        loadPage();
    }

    private void removeDownload() {
        if (!downloads.remove(copy.path)) {
            Toast.makeText(this, tr("Couldn’t remove download."), Toast.LENGTH_SHORT).show();
            return;
        }
        page.remove("transferPath");
        if (local != null && !connected) { goBack(); return; }
        if (local != null) switchCopy(true);
        else {
            cancelWork();
            copy = null;
            page.remove("server");
            status.setVisibility(View.GONE);
        }
    }

    private String dismissalKey() { return WikiArchive.dismissalKey(server, copy.path, noticeKey); }

    private void checkForUpdate() {
        if (transfer != null) return;
        WikiArchive.Copy saved = copy;
        String displayed = exactEdition() && local == null
            ? URI.create(document.getUrl()).getRawPath().substring(base.getRawPath().length()) : null;
        WikiArchive.Transfer check = transfer = new WikiArchive.Transfer();
        job = work.submit(() -> {
            String path = saved.path;
            try {
                if (displayed != null) path = displayed;
                else {
                    try { path = NomadLibrary.latestArticlePath(base, path); }
                    catch (IOException ignored) { /* Check the same article even without a catalog. */ }
                }
                WikiArchive.Page current = check.read(base, path);
                runOnUiThread(() -> {
                    if (check != transfer || isFinishing() || isDestroyed()) return;
                    transfer = null;
                    connected = true;
                    candidate = current.path;
                    noticeKey = current.notice(saved);
                    newer = current.newerThan(saved);
                    showUpdate();
                });
            } catch (IOException | RuntimeException unavailable) {
                // A failed freshness check never displaces the offline document.
            }
        });
    }

    private void showUpdate() {
        if (local == null || noticeKey == null || noticeKey.isEmpty()
                || getSharedPreferences("wiki-dismissals", MODE_PRIVATE).getBoolean(dismissalKey(), false)) return;
        message(newer ? tr("Update available") : tr("New edition on server"), true);
        action(newer ? tr("Update") : tr("View"), () -> {
            if (newer) download();
            else switchCopy(true);
        });
        action("×", () -> {
            getSharedPreferences("wiki-dismissals", MODE_PRIVATE).edit().putBoolean(dismissalKey(), true).apply();
            notice.setVisibility(View.GONE);
            options.requestFocus();
        }).setContentDescription(tr("Dismiss"));
    }

    private LinearLayout message(String text, boolean bold) {
        notice.removeAllViews();
        boolean narrow = getResources().getConfiguration().screenWidthDp < 325 * getResources().getConfiguration().fontScale;
        notice.setOrientation(narrow ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        LinearLayout caption = new LinearLayout(this);
        caption.setOrientation(LinearLayout.VERTICAL);
        TextView label = new TextView(this);
        label.setTextSize(16);
        label.setTextColor(theme.ink);
        label.setText(text);
        if (bold) label.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        caption.addView(label, -1, -2);
        notice.addView(caption, narrow ? new LinearLayout.LayoutParams(-1, -2) : new LinearLayout.LayoutParams(0, -2, 1));
        notice.setVisibility(View.VISIBLE);
        return caption;
    }

    private Button action(String title, Runnable run) {
        Button button = new Button(this, null, android.R.attr.borderlessButtonStyle);
        button.setText(title);
        button.setAllCaps(false);
        button.setTextSize(16);
        button.setTextColor(theme.action);
        button.setMinWidth(dp(48));
        button.setMinimumWidth(dp(48));
        button.setMinimumHeight(dp(48));
        button.setPadding(dp(6), 0, dp(6), 0);
        button.setOnClickListener(v -> run.run());
        notice.addView(button, -2, -2);
        return button;
    }

    private void download() {
        cancelWork();
        String path = page.getString("transferPath");
        if (path == null) path = copy == null ? parse(document.getUrl()).getRawPath().substring(base.getRawPath().length()) : candidate;
        if (path == null) return;
        page.putBoolean("downloading", true);
        page.putString("transferPath", path);
        String requested = path;
        String title = document.getTitle() == null ? initialTitle : document.getTitle();
        WikiArchive.Copy previous = copy;
        if (previous != null) {
            candidate = requested;
            newer = true;
        }
        options.setVisibility(View.GONE);
        LinearLayout caption = message(copy == null ? tr("Downloading article") : tr("Updating download"), false);
        ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setProgressTintList(ColorStateList.valueOf(theme.action));
        caption.addView(bar, -1, -2);
        action(tr("Cancel"), () -> {
            cancelWork();
            page.remove("downloading");
            page.remove("transferPath");
            if (copy != null) showUpdate();
            options.requestFocus();
        });
        WikiArchive.Transfer operation = transfer = new WikiArchive.Transfer() {
            @Override void progress(int count, int total) {
                runOnUiThread(() -> { if (this == transfer) bar.setProgress(100 * count / total); });
            }
        };
        job = work.submit(() -> {
            try {
                WikiArchive.Page article = operation.read(base, requested);
                downloads.save(operation, base, article, title, source, previous);
                runOnUiThread(() -> {
                    if (operation != transfer || isFinishing() || isDestroyed()) return;
                    page.remove("downloading");
                    page.remove("transferPath");
                    copy = downloads.find(requested);
                    if (copy != null) switchCopy(false);
                });
            } catch (IOException | RuntimeException failure) {
                runOnUiThread(() -> {
                    if (operation != transfer || isFinishing() || isDestroyed()) return;
                    transfer = null;
                    page.remove("downloading");
                    options.setVisibility(View.VISIBLE);
                    LinearLayout error = message(previous == null ? tr("Download failed") : tr("Update failed"), false);
                    if (previous != null) {
                        TextView retained = new TextView(this);
                        retained.setText(tr("Your copy is still available."));
                        retained.setTextSize(14);
                        retained.setTextColor(theme.ink);
                        error.addView(retained);
                    }
                    action(tr("Retry"), this::download);
                });
            }
        });
    }

    private void goBack() {
        if (history.isEmpty()) {
            finish();
        } else {
            rememberDownload();
            page = history.remove(history.size() - 1);
            loadPage();
        }
    }

    @Override public void onBackPressed() {
        goBack();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putBundle(PAGE, currentPosition());
        state.putParcelableArrayList(HISTORY, new ArrayList<>(history));
    }

    @Override protected void onDestroy() {
        navigation++;
        document.stopLoading();
        cancelWork();
        work.shutdownNow();
        ((FrameLayout) document.getParent()).removeView(document);
        document.destroy();
        super.onDestroy();
    }
}
