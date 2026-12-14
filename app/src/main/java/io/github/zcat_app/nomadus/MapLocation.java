package io.github.zcat_app.nomadus;

import static io.github.zcat_app.nomadus.ReaderText.tr;

import java.text.NumberFormat;

/** Position fitting and presentation shared by the live fix and the address book. */
final class MapLocation {
    private static final double MERCATOR_LATITUDE = 85.051129;

    private MapLocation() {}

    static boolean validAccuracy(double accuracy) {
        return Double.isFinite(accuracy) && accuracy >= 0;
    }

    static boolean inside(Region region, double longitude, double latitude) {
        double[] bounds = region.bounds;
        return Math.abs(latitude) <= MERCATOR_LATITUDE && latitude >= bounds[1] && latitude <= bounds[3]
            && longitude >= bounds[0] && longitude <= bounds[2];
    }

    static MapPosition fitted(Region region, double longitude, double latitude, double accuracy, double sideDp) {
        // MapLibre uses a 512-pixel world at zoom zero. Fit the uncertainty into the shorter side.
        double metresPerPixel = 78_271.51696 * Math.cos(Math.toRadians(latitude));
        double radiusPixels = Math.max(1, sideDp / 3);
        double zoom = Math.log(metresPerPixel * radiusPixels / Math.max(1, accuracy)) / Math.log(2);
        return new MapPosition(longitude, latitude, Math.max(0, Math.min(Math.min(15, region.maxZoom + 1), zoom)));
    }

    static String accuracyLabel(double metres) {
        if (metres < 1000)
            return ReaderText.format("Estimated accuracy: %1$d m", Math.max(1, Math.round(metres)));
        NumberFormat number = NumberFormat.getNumberInstance(ReaderText.locale());
        number.setMaximumFractionDigits(1);
        return ReaderText.format("Estimated accuracy: %1$s km", number.format(Math.round(metres / 100) / 10.0));
    }
}
