package io.github.zcat_app.nomadus;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.view.View;

final class ShelfArt extends View {
    enum Motif {
        VOLUMES, SEARCH, SAVED, WIKIPEDIA, MAP, PIN, GUIDES, VIDEOS, HEALTH,
        HAMMER, SCREWDRIVER, HOUSE, SAW, WHEEL, COOKING, OUTDOORS, LEARNING, TECHNOLOGY, LIBRARY, CAMPUS, LESSON, MICROPHONE, PACK
    }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final ReaderTheme theme;
    private Motif motif;

    ShelfArt(Context context, ReaderTheme theme, Motif motif) {
        super(context);
        this.theme = theme;
        this.motif = motif;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    /** Shows another picture of the same theme, for a row that is filled in later. */
    void setMotif(Motif motif) {
        if (motif == this.motif) return;
        this.motif = motif;
        invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        canvas.save();
        if (motif == Motif.VOLUMES) {
            canvas.scale(getWidth() / 100f, getHeight() / 68f);
            canvas.translate(7, 0);
            volume(canvas, 4, 50, -12, theme.spine, false);
            volume(canvas, 30, 59, -4, theme.cover, true);
            volume(canvas, 58, 44, 12, theme.cloth, false);
        } else if (motif == Motif.SEARCH) {
            // The magnifier beside "Search results", drawn on the design's 64 by 53 grid.
            canvas.scale(getWidth() / 64f, getHeight() / 53f);
            canvas.save();
            canvas.rotate(44, 47, 36.5f);
            paint.setColor(theme.spine);
            canvas.drawRoundRect(38, 33, 56, 40, 4, 4, paint);
            canvas.restore();
            paint.setColor(theme.cover);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(5);
            canvas.drawCircle(27, 22, 16.5f, paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(theme.spine);
            canvas.drawCircle(27, 22, 14, paint);
            paint.setColor(theme.shelfOne);
            canvas.drawCircle(29, 24, 14, paint);
            paint.setColor(theme.cover);
            paint.setStyle(Paint.Style.STROKE);
            canvas.drawCircle(27, 22, 16.5f, paint);
            paint.setStyle(Paint.Style.FILL);
        } else {
            canvas.scale(getWidth() / 48f, getHeight() / 48f);
            paint.setColor(0x16000000);
            canvas.drawCircle(24, 25, 23, paint);
            paint.setColor(theme.field);
            canvas.drawCircle(24, 24, 23, paint);
            paint.setColor(theme.art);
            switch (motif) {
                case SAVED:
                    shape(canvas, 15, 10, 33, 10, 33, 39, 24, 32, 15, 39);
                    paint.setColor(theme.field);
                    canvas.drawRect(19, 14, 29, 17, paint);
                    break;
                case WIKIPEDIA:
                    text(canvas, "W", 24, 34, 29, theme.art);
                    break;
                case MAP:
                    shape(canvas, 9, 15, 18, 12, 29, 16, 39, 13, 39, 35, 29, 38, 18, 34, 9, 37);
                    paint.setColor(theme.field);
                    paint.setStrokeWidth(1.3f);
                    canvas.drawLine(18, 12, 18, 34, paint);
                    canvas.drawLine(29, 16, 29, 38, paint);
                    break;
                case PIN:
                    Path mapPin = new Path();
                    mapPin.moveTo(24, 39);
                    mapPin.cubicTo(20, 33, 13, 27, 13, 19);
                    mapPin.cubicTo(13, 5, 35, 5, 35, 19);
                    mapPin.cubicTo(35, 27, 28, 33, 24, 39);
                    mapPin.close();
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(3.2f);
                    paint.setStrokeJoin(Paint.Join.ROUND);
                    canvas.drawPath(mapPin, paint);
                    paint.setStyle(Paint.Style.FILL);
                    canvas.drawCircle(24, 19, 4, paint);
                    break;
                case GUIDES:
                    canvas.rotate(-9, 24, 24);
                    canvas.drawRoundRect(11, 21, 34, 36, 3, 3, paint);
                    paint.setColor(theme.field);
                    canvas.drawRoundRect(13, 23, 32, 34, 2, 2, paint);
                    paint.setColor(theme.art);
                    canvas.drawRoundRect(15, 13, 39, 28, 2, 2, paint);
                    paint.setColor(theme.artDetail);
                    canvas.drawRect(15, 14, 19, 27, paint);
                    break;
                case VIDEOS:
                    canvas.drawRoundRect(7, 12, 41, 36, 2, 2, paint);
                    paint.setColor(theme.artWash);
                    for (int x = 10; x < 40; x += 6) {
                        canvas.drawRect(x, 12, x + 3, 15, paint);
                        canvas.drawRect(x, 33, x + 3, 36, paint);
                    }
                    shape(canvas, 21, 18, 31, 24, 21, 30);
                    break;
                case HEALTH:
                    canvas.rotate(-39, 24, 24);
                    canvas.drawRoundRect(9, 17, 39, 32, 8, 8, paint);
                    paint.setColor(theme.field);
                    canvas.drawRoundRect(24, 19, 37, 30, 6, 6, paint);
                    break;
                case HAMMER:
                    canvas.rotate(-30, 24, 24);
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(1.7f);
                    canvas.drawRoundRect(21, 17, 27, 38, 1, 1, paint);
                    canvas.drawRoundRect(12, 10, 36, 17, 1.5f, 1.5f, paint);
                    paint.setStyle(Paint.Style.FILL);
                    break;
                case SCREWDRIVER:
                    canvas.rotate(42, 24, 24);
                    canvas.drawRoundRect(20, 24, 28, 40, 4, 4, paint);
                    paint.setColor(theme.spine);
                    canvas.drawRect(22, 10, 26, 24, paint);
                    shape(canvas, 22, 9, 26, 9, 27, 14, 21, 14);
                    break;
                case HOUSE:
                    shape(canvas, 8, 24, 24, 10, 40, 24, 35, 24, 35, 38, 13, 38, 13, 24);
                    paint.setColor(theme.field);
                    canvas.drawRect(21, 27, 27, 38, paint);
                    break;
                case SAW:
                    canvas.rotate(-38, 24, 24);
                    shape(canvas, 12, 20, 41, 20, 38, 25, 34, 30, 30, 25, 26, 31, 22, 25, 18, 30, 12, 25);
                    paint.setColor(theme.spine);
                    canvas.drawRoundRect(6, 18, 15, 27, 3, 3, paint);
                    break;
                case WHEEL:
                    canvas.drawCircle(24, 24, 15, paint);
                    paint.setColor(theme.field);
                    canvas.drawCircle(24, 24, 11, paint);
                    paint.setColor(theme.art);
                    shape(canvas, 13, 21, 35, 21, 28, 28, 27, 35, 21, 35, 20, 28);
                    break;
                case COOKING:
                    canvas.drawRoundRect(12, 23, 36, 36, 3, 3, paint);
                    canvas.drawRoundRect(8, 20, 40, 24, 2, 2, paint);
                    paint.setColor(theme.spine);
                    canvas.drawRoundRect(19, 16, 29, 21, 2, 2, paint);
                    break;
                case OUTDOORS:
                    Path drop = new Path();
                    drop.moveTo(24, 8);
                    drop.cubicTo(19, 16, 16, 20, 16, 24);
                    drop.cubicTo(16, 29, 20, 32, 24, 32);
                    drop.cubicTo(28, 32, 32, 29, 32, 24);
                    drop.cubicTo(32, 20, 28, 16, 24, 8);
                    drop.close();
                    canvas.drawPath(drop, paint);
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(1.7f);
                    canvas.drawOval(9, 31, 39, 39, paint);
                    paint.setStyle(Paint.Style.FILL);
                    break;
                case LEARNING:
                    shape(canvas, 9, 12, 21, 14, 24, 18, 27, 14, 39, 12,
                        39, 34, 27, 36, 24, 39, 21, 36, 9, 34);
                    paint.setColor(theme.spine);
                    canvas.drawRect(23, 18, 25, 36, paint);
                    break;
                case TECHNOLOGY:
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(2);
                    canvas.drawRoundRect(12, 12, 36, 36, 3, 3, paint);
                    for (int pin = 17; pin <= 31; pin += 7) {
                        canvas.drawLine(pin, 7, pin, 12, paint);
                        canvas.drawLine(pin, 36, pin, 41, paint);
                        canvas.drawLine(7, pin, 12, pin, paint);
                        canvas.drawLine(36, pin, 41, pin, paint);
                    }
                    paint.setStyle(Paint.Style.FILL);
                    canvas.drawRoundRect(18, 18, 30, 30, 2, 2, paint);
                    break;
                case LIBRARY:
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(2);
                    canvas.drawRoundRect(10, 12, 17, 37, 2, 2, paint);
                    canvas.drawRoundRect(19, 12, 26, 37, 2, 2, paint);
                    canvas.save();
                    canvas.rotate(-13, 30, 37);
                    canvas.drawRoundRect(29, 12, 36, 37, 2, 2, paint);
                    canvas.restore();
                    paint.setStyle(Paint.Style.FILL);
                    break;
                case CAMPUS:
                    shape(canvas, 8, 18, 24, 9, 40, 18);
                    canvas.drawRect(9, 35, 39, 39, paint);
                    for (int x = 12; x <= 32; x += 10) canvas.drawRect(x, 20, x + 4, 35, paint);
                    break;
                case LESSON:
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(2);
                    canvas.drawRoundRect(9, 11, 39, 34, 3, 3, paint);
                    canvas.drawLine(17, 38, 31, 38, paint);
                    paint.setStyle(Paint.Style.FILL);
                    shape(canvas, 21, 17, 21, 28, 29, 22.5f);
                    break;
                case MICROPHONE:
                    canvas.drawRoundRect(19, 8, 29, 27, 5, 5, paint);
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(2.5f);
                    canvas.drawArc(15, 13, 33, 32, 0, 180, false, paint);
                    canvas.drawLine(24, 32, 24, 39, paint);
                    canvas.drawLine(18, 39, 30, 39, paint);
                    paint.setStyle(Paint.Style.FILL);
                    break;
                case PACK:
                    canvas.drawRoundRect(12, 14, 36, 39, 6, 6, paint);
                    paint.setColor(theme.spine);
                    canvas.drawRoundRect(19, 10, 29, 17, 3, 3, paint);
                    paint.setColor(theme.field);
                    canvas.drawRoundRect(16, 28, 32, 35, 3, 3, paint);
                    break;
                default: break;
            }
        }
        canvas.restore();
    }

    private void volume(Canvas canvas, float x, float height, float tilt, int color, boolean star) {
        canvas.save();
        float bottom = 66;
        float top = bottom - height;
        canvas.rotate(tilt, x + 12.5f, bottom);
        paint.setColor(0x22000000);
        canvas.drawRoundRect(x + 2, top + 2, x + 27, bottom + 2, 3, 3, paint);
        paint.setColor(color);
        canvas.drawRoundRect(x, top, x + 25, bottom, 3, 3, paint);
        paint.setColor(0x22000000);
        canvas.drawRoundRect(x, top, x + 3, bottom, 2, 2, paint);
        canvas.drawRoundRect(x + 23, top, x + 25, bottom, 2, 2, paint);
        paint.setColor(theme.coverInk);
        paint.setStrokeWidth(1);
        for (float y : new float[]{top + 7, top + 9, bottom - 9, bottom - 7}) {
            canvas.drawLine(x + 3, y, x + 22, y, paint);
        }
        if (star) text(canvas, "✧", x + 12.5f, top + 31, 20, theme.coverInk);
        canvas.restore();
    }

    private void text(Canvas canvas, String label, float x, float y, float size, int color) {
        paint.setColor(color);
        paint.setTypeface(Typeface.SERIF);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(size);
        canvas.drawText(label, x, y, paint);
    }

    private void shape(Canvas canvas, float... xy) {
        Path path = new Path();
        path.moveTo(xy[0], xy[1]);
        for (int i = 2; i < xy.length; i += 2) path.lineTo(xy[i], xy[i + 1]);
        path.close();
        canvas.drawPath(path, paint);
    }
}
