package io.github.zcat_app.nomadus;

import android.content.Context;
import android.net.Uri;
import android.util.Log;
import android.webkit.ConsoleMessage;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebChromeClient;
import android.webkit.WebMessage;
import android.webkit.WebMessagePort;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import java.io.ByteArrayInputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import org.json.JSONException;

final class MapWebView extends WebView {
    private static final String TAG = "NomadusMaps";
    private static final String ORIGIN = "https://maps.nomadus.invalid";
    private static final String VIEWER = ORIGIN + "/maps/viewer.html";
    private static final String POLICY = "default-src 'none'; script-src 'self'; connect-src 'self';"
        + " worker-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data: blob:;"
        + " base-uri 'none'; frame-ancestors 'none'";
    private WebMessagePort port;
    private boolean closed;

    interface Listener {
        void message(String value);
        void rendererStopped();
    }

    MapWebView(Context context, URI server, Region region, String config, Listener listener) {
        super(context);
        MapData data = new MapData(server, region, ORIGIN);
        getSettings().setJavaScriptEnabled(true);
        getSettings().setAllowFileAccess(false);
        getSettings().setAllowContentAccess(false);
        getSettings().setGeolocationEnabled(false);
        getSettings().setTextZoom(100);
        setWebChromeClient(new WebChromeClient() {
            @Override public boolean onConsoleMessage(ConsoleMessage message) {
                if (Log.isLoggable(TAG, Log.DEBUG)) Log.d(TAG, message.message());
                return true;
            }
        });
        setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return true;
            }

            @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                String url = request.getUrl().toString();
                if (!"GET".equals(request.getMethod()) || !url.startsWith(ORIGIN + "/maps/")
                        || request.getUrl().getEncodedQuery() != null || request.getUrl().getEncodedFragment() != null)
                    return reply(403, "Forbidden");
                String path = request.getUrl().getPath();
                if (Log.isLoggable(TAG, Log.DEBUG)) Log.d(TAG, "WebView GET " + path);
                try {
                    switch (path) {
                        case "/maps/viewer.html": return asset("maps/viewer.html", "text/html");
                        case "/maps/viewer.css": return asset("maps/viewer.css", "text/css");
                        case "/maps/viewer.js": return asset("maps/viewer.js", "application/javascript");
                        case "/maps/vendor/maplibre.css": return asset("maplibre.css", "text/css");
                        case "/maps/vendor/maplibre.js": return asset("maplibre.js", "application/javascript");
                        case "/maps/vendor/map-worker.js": return asset("map-worker.js", "application/javascript");
                        case "/maps/vendor/pmtiles.js": return asset("pmtiles.js", "application/javascript");
                        default:
                            if (request.isForMainFrame()) return reply(403, "Forbidden");
                            MapData.Resource loaded = data.resource(URI.create(url));
                            if (Log.isLoggable(TAG, Log.DEBUG)) Log.d(TAG, path + " read "
                                + loaded.bytes.length + " bytes; upstream range " + loaded.contentRange);
                            return resource(loaded);
                    }
                } catch (FileNotFoundException missing) {
                    if (Log.isLoggable(TAG, Log.DEBUG)) Log.d(TAG, path, missing);
                    return reply(404, "Not Found");
                } catch (IOException | JSONException | IllegalArgumentException unavailable) {
                    if (Log.isLoggable(TAG, Log.DEBUG)) Log.d(TAG, path, unavailable);
                    return reply(502, "Unavailable");
                }
            }

            @Override public void onPageFinished(WebView view, String url) {
                if (closed || port != null || !VIEWER.equals(url)) return;
                if (Log.isLoggable(TAG, Log.DEBUG)) Log.d(TAG, "Map viewer document ready");
                WebMessagePort[] channel = createWebMessageChannel();
                port = channel[0];
                port.setWebMessageCallback(new WebMessagePort.WebMessageCallback() {
                    @Override public void onMessage(WebMessagePort endpoint, WebMessage message) {
                        if (!closed) listener.message(message.getData());
                    }
                });
                postWebMessage(new WebMessage(config, new WebMessagePort[]{channel[1]}), Uri.parse(ORIGIN));
            }

            @Override public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (!closed && request.isForMainFrame()) {
                    Log.w(TAG, "Could not load map viewer document: " + error.getErrorCode());
                    listener.rendererStopped();
                }
            }

            @Override public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
                if (!closed) {
                    Log.w(TAG, "Map WebView renderer exited, crash=" + detail.didCrash());
                    listener.rendererStopped();
                }
                return true;
            }
        });
    }

    void open() {
        loadUrl(VIEWER);
    }

    void zoom(boolean closer) {
        send(closer ? "zoom-in" : "zoom-out");
    }

    void send(String action) {
        if (!closed && port != null) port.postMessage(new WebMessage(action));
    }

    void send(String action, MapPosition point) {
        send(action + ":" + point.state());
    }

    void close() {
        closed = true;
        try {
            if (port != null) port.close();
        } finally {
            destroy();
        }
    }

    private WebResourceResponse asset(String file, String mime) throws IOException {
        InputStream stream = getContext().getAssets().open(file);
        return new WebResourceResponse(mime, "utf-8", 200, "OK",
            Collections.singletonMap("Content-Security-Policy", POLICY), stream);
    }

    private static WebResourceResponse resource(MapData.Resource data) {
        Map<String, String> headers = new HashMap<>();
        headers.put("Content-Length", Integer.toString(data.bytes.length));
        headers.put("Cache-Control", "no-store");
        if (data.etag != null) headers.put("ETag", data.etag);
        // Each virtual URL is already a bounded resource. WebView rejected valid high-offset
        // Content-Range responses returned directly through request interception.
        return new WebResourceResponse(data.mime, null, 200, "OK", headers, new ByteArrayInputStream(data.bytes));
    }

    private static WebResourceResponse reply(int status, String reason) {
        return new WebResourceResponse("text/plain", "utf-8", status, reason,
            Collections.emptyMap(), new ByteArrayInputStream(new byte[0]));
    }
}
