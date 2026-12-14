package io.github.zcat_app.nomadus;

import android.graphics.Color;

enum ReaderTheme {
    ORIGINAL("Original", "serif", "serif",
        "#f7f5ee", "#192f2a", "#173e37", "#f7f5ee", "#eacb87", "#235549", "#ffffff",
        "#fffefa", "#84958b", "#aa681b", "#913322", "#42564b", 8,
        "#254c40", "#a4834e", "#e9dfc6", "#f3e6ba",
        "#31594a", "#a68448", "#e9ede2", "#e9eddf", "#eee6d8", "#e2ece7", "#acb3a5"),
    DAYLIGHT("Daylight", "sans-serif", "sans-serif",
        "#ffffff", "#142e4a", "#ffffff", "#132e4a", "#1263a8", "#145a9a", "#ffffff",
        "#f9fbfe", "#768ca2", "#74429c", "#a02536", "#405469", 7,
        "#27577e", "#ba845c", "#d2e6ef", "#e7f0f3",
        "#285a85", "#8d6743", "#eef4fa", "#edf4fa", "#f8eee5", "#e6f2f0", "#b3c3cf"),
    NIGHT("Night", "sans-serif", "monospace",
        "#191c20", "#f2eee4", "#101315", "#f2eee4", "#f1bf70", "#f1bf70", "#272016",
        "#23272b", "#939693", "#aadaff", "#ffb4a1", "#c2c7c4", 6,
        "#314644", "#c29556", "#818d94", "#ecce99",
        "#c6a575", "#a6bcc2", "#272b2c", "#252d2b", "#312c28", "#252d32", "#505854");

    final String label, titleFont, brandFont;
    final int paper, ink, mast, brand, mark, action, onAction, field, edge, focus, error, muted;
    final int controlRadius, cover, spine, cloth, coverInk, art, artDetail, artWash;
    final int shelfOne, shelfTwo, shelfThree, seam;

    ReaderTheme(String label, String titleFont, String brandFont, String paper, String ink,
                String mast, String brand, String mark, String action, String onAction, String field,
                String edge, String focus, String error, String muted, int controlRadius,
                String cover, String spine, String cloth, String coverInk, String art, String artDetail,
                String artWash, String shelfOne, String shelfTwo, String shelfThree, String seam) {
        this.label = label;
        this.titleFont = titleFont;
        this.brandFont = brandFont;
        this.paper = Color.parseColor(paper);
        this.ink = Color.parseColor(ink);
        this.mast = Color.parseColor(mast);
        this.brand = Color.parseColor(brand);
        this.mark = Color.parseColor(mark);
        this.action = Color.parseColor(action);
        this.onAction = Color.parseColor(onAction);
        this.field = Color.parseColor(field);
        this.edge = Color.parseColor(edge);
        this.focus = Color.parseColor(focus);
        this.error = Color.parseColor(error);
        this.muted = Color.parseColor(muted);
        this.controlRadius = controlRadius;
        this.cover = Color.parseColor(cover);
        this.spine = Color.parseColor(spine);
        this.cloth = Color.parseColor(cloth);
        this.coverInk = Color.parseColor(coverInk);
        this.art = Color.parseColor(art);
        this.artDetail = Color.parseColor(artDetail);
        this.artWash = Color.parseColor(artWash);
        this.shelfOne = Color.parseColor(shelfOne);
        this.shelfTwo = Color.parseColor(shelfTwo);
        this.shelfThree = Color.parseColor(shelfThree);
        this.seam = Color.parseColor(seam);
    }

    static ReaderTheme fromLabel(String label) {
        for (ReaderTheme theme : values()) if (theme.label.equals(label)) return theme;
        return ORIGINAL;
    }
}
