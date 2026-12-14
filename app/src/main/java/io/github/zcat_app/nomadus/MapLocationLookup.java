package io.github.zcat_app.nomadus;

import static io.github.zcat_app.nomadus.ReaderText.tr;

import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/** One foreground request. Callers cancel it when the map or request panel goes away. */
final class MapLocationLookup {
    static final String UNAVAILABLE = "Location is unavailable. Check that location is on and try again.";
    private static final long TIMEOUT_MS = 20_000;
    private static final long CURRENT_ESTIMATE_NS = TimeUnit.SECONDS.toNanos(30);

    private final LocationManager manager;
    private final Handler main = new Handler(Looper.getMainLooper());
    private LocationListener listener;
    private Runnable timeout;

    MapLocationLookup(LocationManager manager) {
        this.manager = manager;
    }

    void start(boolean precise, Consumer<Location> found, Consumer<String> failed) {
        stop();
        if (manager == null) {
            failed.accept(tr(UNAVAILABLE));
            return;
        }
        List<String> enabled = manager.getProviders(true);
        String[] preferred = precise
            ? new String[]{ LocationManager.FUSED_PROVIDER, LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER }
            : new String[]{ LocationManager.FUSED_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER };
        long requestedAt = SystemClock.elapsedRealtimeNanos();
        for (String provider : preferred) {
            if (!enabled.contains(provider)) continue;
            LocationListener request = new LocationListener() {
                @Override public void onLocationChanged(Location location) {
                    // Android may return a recent approximate estimate and throttle further updates.
                    long oldest = precise ? requestedAt : SystemClock.elapsedRealtimeNanos() - CURRENT_ESTIMATE_NS;
                    if (listener != this || location.getElapsedRealtimeNanos() < oldest) return;
                    stop();
                    found.accept(location);
                }

                @Override public void onProviderDisabled(String provider) {
                    if (listener != this) return;
                    stop();
                    failed.accept(tr(UNAVAILABLE));
                }

                @Override public void onProviderEnabled(String provider) {}
                @Override public void onStatusChanged(String provider, int status, Bundle extras) {}
            };
            listener = request;
            try {
                manager.requestLocationUpdates(provider, 0, 0, request, Looper.getMainLooper());
            } catch (IllegalArgumentException | SecurityException unavailable) {
                listener = null;
                continue;
            }
            timeout = () -> {
                if (listener != request) return;
                stop();
                failed.accept(tr("The phone could not find your location in time. Try again with a clearer view of the sky."));
            };
            main.postDelayed(timeout, TIMEOUT_MS);
            return;
        }
        failed.accept(tr(UNAVAILABLE));
    }

    boolean running() {
        return listener != null;
    }

    void stop() {
        if (timeout != null) {
            main.removeCallbacks(timeout);
            timeout = null;
        }
        if (listener != null) {
            LocationListener old = listener;
            listener = null;
            manager.removeUpdates(old);
        }
    }
}
