package io.github.zcat_app.nomadus;

import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;
import android.os.Build;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.LinearLayout;

/** Give framework controls the reader language, including after process death in a child screen. */
abstract class ReaderActivity extends Activity {
    @Override protected void attachBaseContext(Context base) {
        String language = base.getSharedPreferences("reader", MODE_PRIVATE).getString("language", "en");
        ReaderText.select(language);
        Configuration config = new Configuration(base.getResources().getConfiguration());
        config.setLocale(ReaderText.locale());
        config.setLayoutDirection(ReaderText.locale());
        super.attachBaseContext(base.createConfigurationContext(config));
    }

    final void readerBars(LinearLayout root, LinearLayout header, ReaderTheme theme) {
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            root.setOnApplyWindowInsetsListener((v,insets) -> {
                android.graphics.Insets edges = insets.getInsets(WindowInsets.Type.systemBars()
                    | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                root.setPadding(edges.left,0,edges.right,edges.bottom);
                header.setPadding(0,edges.top,0,0);
                return WindowInsets.CONSUMED;
            });
            int statusBar = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS;
            int navBar = WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            getWindow().getInsetsController().setSystemBarsAppearance(
                (theme == ReaderTheme.DAYLIGHT ? statusBar : 0) | (theme != ReaderTheme.NIGHT ? navBar : 0),
                statusBar | navBar);
        } else {
            getWindow().setStatusBarColor(theme.mast);
            getWindow().setNavigationBarColor(theme.paper);
            getWindow().getDecorView().setSystemUiVisibility(
                (theme == ReaderTheme.DAYLIGHT ? View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR : 0)
                    | (theme != ReaderTheme.NIGHT ? View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR : 0));
        }
    }
}
